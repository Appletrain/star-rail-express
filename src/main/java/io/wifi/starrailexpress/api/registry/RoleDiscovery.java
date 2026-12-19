package io.wifi.starrailexpress.api.registry;

import io.wifi.starrailexpress.api.*;
import io.wifi.starrailexpress.api.registry.RoleBootstrap.*;
import io.wifi.starrailexpress.contract.role.RoleCatalogBridgeSpi.NativeRole;
import net.fabricmc.loader.api.*;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import java.util.*;
import java.util.function.Predicate;
import static io.wifi.starrailexpress.api.registry.SreRoleRegistries.*;

/** One provider-scoped transaction. No registry writes are allowed after returning to the loader. */
final class RoleDiscovery implements RoleBootstrap.Context {
    private final String source;
    private final Map<ResourceLocation, SRERole> bindings = new LinkedHashMap<>();
    private final List<Runnable> writes = new ArrayList<>();
    private final List<Runnable> registryWrites = new ArrayList<>();
    private final List<Runnable> quarantine = new ArrayList<>();
    private final Map<ResourceLocation, DataComponentType<?>> components = new HashMap<>();
    private final Map<Registry<?>, Set<Object>> values = new IdentityHashMap<>();
    private final Set<Object> keys = new HashSet<>();
    private final RolePacks.Session session;
    private boolean closed;

    private RoleDiscovery(String source, RolePacks.Session session) {
        this.source = source;
        this.session = session;
    }

    static void discover(boolean builtins, RolePacks.Host host) {
        var entries = new ArrayList<>(FabricLoader.getInstance().getEntrypointContainers(RoleBootstrap.KEY, RoleBootstrap.class));
        var order = RoleHostOrder.installed();
        entries.sort(Comparator.comparingInt((EntrypointContainer<RoleBootstrap> c) ->
                order.phase(c.getProvider().getMetadata().getId()))
                .thenComparing(c -> c.getProvider().getMetadata().getId())
                .thenComparing(c -> String.valueOf(c.getDefinition())));
        for (var entry : entries) {
            var provider = entry.getProvider();
            var meta = provider.getMetadata();
            if (builtins != meta.getId().equals("starrailexpress")) continue;
            String src = meta.getId() + "@" + meta.getVersion() + " " + entry.getDefinition();
            register(provider, meta.getId(), src, entry::getEntrypoint, host);
        }
    }

    static void register(ModContainer provider, String mod, String source,
                         java.util.function.Supplier<RoleBootstrap> factory, RolePacks.Host host) {
        // A provider can construct a role (and touch its caches) before register() is entered.
        var caches = new TMMRoles.CACHE.Registration();
        var interactions = RoleInteractions.checkpoint();
        var equipment = RoleEquipment.checkpoint();
        RoleDiscovery ctx = null;
        RoleBootstrap bootstrap;
        String phase = "open";
        try {
            ctx = new RoleDiscovery(source, host == null ? null : host.open(mod));
            phase = "register";
            bootstrap = factory.get();
            bootstrap.register(ctx);
            phase = "preflight";
            if (ctx.session != null) ctx.session.prepare(bootstrap.requiresClient(), ctx);
            ctx.closed = true;
            var batch = ctx.prepare(provider);
            var rejected = new LinkedHashSet<ResourceLocation>();
            for (var binding : batch) if (!binding.available()) rejected.add(binding.id());
            caches.reject(batch.stream().filter(b -> !b.available()).map(RolePacks.Binding::role).toList(),
                    batch.stream().filter(RolePacks.Binding::available).map(RolePacks.Binding::role).toList());

            phase = "publish";
            if (ctx.session != null) ctx.session.publish(Set.copyOf(rejected));
            ctx.writes.forEach(Runnable::run);
            // These registries cannot safely be unregistered. Execute only after all reversible work.
            phase = "registry";
            ctx.registryWrites.forEach(Runnable::run);
            RolePacks.publishProvider(source, batch);
        } catch (RuntimeException | LinkageError | AssertionError failure) {
            if (ctx != null) {
                ctx.closed = true;
                for (var quarantine : ctx.quarantine) undo(failure, quarantine);
                if (ctx.session != null) undo(failure, ctx.session::rollback);
            }
            undo(failure, interactions);
            undo(failure, equipment);
            undo(failure, caches::restore);
            RolePacks.failedProvider(mod, source, ctx == null ? Set.of() : ctx.bindings.keySet(),
                    new IllegalStateException(phase + ": " + failure, failure));
            return;
        }

        // An observer cannot veto an already published provider or trigger reconstruction.
        if (ctx.session != null) notify(source, "complete", ctx.session::complete);
        notify(source, "onCommitted", bootstrap::onCommitted);
    }

    private List<RolePacks.Binding> prepare(ModContainer provider) {
        if (bindings.isEmpty()) return List.of();
        var codec = components.isEmpty() ? RoleFileDefinition.CODEC : RoleFileDefinition.codec(id ->
                components.containsKey(id) ? components.get(id) : resolve(ROLE_COMPONENT_TYPE, id));
        return bindings.values().stream().map(role -> RolePacks.prepare(provider, role, codec)).toList();
    }

    private static void undo(Throwable primary, Runnable operation) {
        try {
            operation.run();
        } catch (RuntimeException | LinkageError | AssertionError secondary) {
            if (secondary != primary) primary.addSuppressed(secondary);
        }
    }

    static void notify(String source, String phase, Runnable observer) {
        try {
            observer.run();
        } catch (RuntimeException | LinkageError | AssertionError failure) {
            org.slf4j.LoggerFactory.getLogger("sre/roles").error(
                    "Role provider {} committed, {} notification failed", source, phase, failure);
        }
    }

    private void check() {
        if (closed) throw new IllegalStateException("Role bootstrap scope closed");
    }

    @Override public <T> T service(Class<T> type) {
        check();
        return type.cast(Objects.requireNonNull(session, "Missing role service " + type).service());
    }

    @Override public void bindBehavior(NativeRole behavior) {
        check();
        var id = Objects.requireNonNull(behavior.identifier(), "behavior id");
        if (!(behavior instanceof SRERole role) || bindings.putIfAbsent(id, role) != null || RolePacks.hasBinding(id))
            throw new IllegalArgumentException("Invalid or duplicate role behavior " + id);
    }

    private <T> T stage(Registry<T> registry, ResourceLocation id, T value) {
        check();
        if (!keys.add(net.minecraft.resources.ResourceKey.create(registry.key(), id)) || registry.containsKey(id))
            throw new IllegalArgumentException("Duplicate capability " + id);
        Objects.requireNonNull(value);
        if (registry.getKey(value) != null || !values.computeIfAbsent(registry,
                ignored -> Collections.newSetFromMap(new IdentityHashMap<>())).add(value))
            throw new IllegalArgumentException("Duplicate capability value " + id);
        registryWrites.add(() -> {
            quarantine.add(() -> {
                if (registry.get(id) == value) quarantine(net.minecraft.resources.ResourceKey.create(registry.key(), id), source);
            });
            add(registry, id, value, source);
        });
        return value;
    }

    @Override public <T> DataComponentType<T> registerComponentType(ResourceLocation id, DataComponentType<T> type) {
        stage(ROLE_COMPONENT_TYPE, id, type);
        components.put(id, type);
        return type;
    }

    @Override public void registerInventoryRules(ResourceLocation id, InventoryRules rules) {
        check();
        Objects.requireNonNull(id);
        Objects.requireNonNull(rules);
        if (!keys.add("inventory:" + id) || RoleEquipment.hasRules(id))
            throw new IllegalArgumentException("Duplicate inventory rules " + id);
        writes.add(() -> RoleEquipment.register(id, rules));
    }

    @Override public void registerAcceptedUse(ResourceLocation id, Predicate<ServerPlayer> recording,
                                               RoleInteractions.AcceptedUse accepted) {
        check();
        Objects.requireNonNull(id);
        Objects.requireNonNull(recording);
        Objects.requireNonNull(accepted);
        if (!keys.add("use:" + id) || RoleInteractions.hasUse(id))
            throw new IllegalArgumentException("Duplicate interaction handler " + id);
        writes.add(() -> RoleInteractions.acceptedUse(id, recording, accepted));
    }

    @Override public void registerFishing(ResourceLocation id, Predicate<ItemStack> restricted,
                                          RoleInteractions.FishingHandler handler) {
        check();
        Objects.requireNonNull(id);
        Objects.requireNonNull(restricted);
        Objects.requireNonNull(handler);
        if (!keys.add("fishing:" + id) || RoleInteractions.hasFishing(id))
            throw new IllegalArgumentException("Duplicate fishing handler " + id);
        writes.add(() -> RoleInteractions.fishing(id, restricted, handler));
    }

    @Override public RoleSkillHandler registerSkillHandler(ResourceLocation id, RoleSkillHandler handler) {
        return stage(ROLE_SKILL_HANDLER, id, handler);
    }

    @Override public RoleWinPredicate registerWinPredicate(ResourceLocation id, RoleWinPredicate predicate) {
        return stage(WIN_PREDICATE, id, predicate);
    }
}
