package io.wifi.starrailexpress.api.registry;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import io.wifi.starrailexpress.api.*;
import io.wifi.starrailexpress.api.registry.RoleDataPackReloadListener.Entry;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.contract.match.PlayerParticipation;
import io.wifi.starrailexpress.contract.role.RolePackDefaults;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;

import java.nio.file.Files;
import java.util.*;
import static io.wifi.starrailexpress.api.registry.SreRoleRegistries.*;

/** Only the pack loader can publish a catalog. The static registries contain code, never live round data. */
public final class RolePacks {
    public interface Host {
        Session open(String provider);
        boolean locked();
        /** Compile and materialize against the server-thread candidate. False delegates defaults to L1. */
        default boolean activate(long revision) { return false; }
        default boolean pairedSync() { return false; }
        void changed(MinecraftServer server);
    }
    public interface Session {
        Object service();
        /** Existing hosts can still supply a single binding callback. */
        void commit(boolean requiresClient, RoleBootstrap.Context context);
        default void prepare(boolean requiresClient, RoleBootstrap.Context context) { commit(requiresClient, context); }
        /** The host may still undo every write until publication succeeds. */
        default void publish(Set<ResourceLocation> rejected) {}
        default void complete() {}
        void rollback();
    }
    record Catalog(boolean resolved, Map<ResourceLocation, SRERole> roles, Map<ResourceLocation, Entry> entries,
                   Map<ResourceLocation, ResourceLocation> aliases, Map<ResourceLocation, List<RoleSkill.Definition>> skills) {
        static final Catalog EMPTY = new Catalog(false, Map.of(), Map.of(), Map.of(), Map.of());
    }
    private static final Map<ResourceLocation, SRERole> BEHAVIORS = new LinkedHashMap<>();
    private static final Map<ResourceLocation, Integer> ORIGINAL_MINIMUM = new HashMap<>();
    private static final Map<ResourceLocation, RoleFileDefinition.Spawn> BASE_SPAWN = new HashMap<>();
    private static final Map<ResourceLocation, RoleComponents.Shop> BASE_SHOPS = new HashMap<>();
    private static final Map<ResourceLocation, String> SOURCES = new TreeMap<>();
    private static final Map<String, Entry> FAILED_PROVIDERS = new HashMap<>();
    private static final Map<ResourceLocation, Entry> FAILURES = new TreeMap<>();
    record Publication(Catalog catalog, long revision) implements RolePackView {
        @Override public boolean loaded() { return catalog.resolved; }
        @Override public Map<ResourceLocation, ResourceLocation> aliases() { return catalog.aliases; }
        @Override public boolean available(ResourceLocation id) {
            // A failed provider must never enable a Java-only role before discovery completes.
            return (catalog == Catalog.EMPTY && FAILED_PROVIDERS.isEmpty()) || catalog.roles.containsKey(id);
        }
        @Override public boolean visible(ResourceLocation id) {
            var entry = id == null ? null : catalog.entries.get(id);
            var def = entry == null ? null : entry.definition();
            var rule = def == null ? null : def.components().get(RoleComponents.VISIBILITY);
            return available(id) && (rule == null || rule.showInIntroduceScreen());
        }
        @Override public RolePackDefaults defaults(SRERole role) {
            var id = role.identifier();
            return loaded() && catalog.roles.get(id) == role ? RolePacks.defaults(catalog.entries.get(id)) : null;
        }
    }
    private static volatile Publication published = new Publication(Catalog.EMPTY, 0);
    private static final ThreadLocal<Publication> CANDIDATE = new ThreadLocal<>();
    private static volatile Map<ResourceLocation, Entry> pending, prepared, rejected;
    private static Map<ResourceLocation, Entry> failed;
    private static Host host;
    private static volatile MinecraftServer server;
    private static boolean initialized, extensionsLoaded;
    private static volatile boolean collectingSkills;
    private RolePacks() {}

    public static Map<ResourceLocation, SRERole> view() {
        return new AbstractMap<>() {
            @Override public Set<Map.Entry<ResourceLocation, SRERole>> entrySet() { return active().roles.entrySet(); }
            @Override public Collection<SRERole> values() { return active().roles.values(); }
            @Override public Set<ResourceLocation> keySet() { return active().roles.keySet(); }
            @Override public boolean containsKey(Object key) { return active().roles.containsKey(key); }
            @Override public SRERole get(Object key) { return key == null ? null : active().roles.get(key); }
        };
    }

    public static ResourceLocation canonical(ResourceLocation id) {
        return id == null ? null : active().aliases.getOrDefault(id, id);
    }

    static String provider(ResourceLocation id) { return SOURCES.getOrDefault(id, "data"); }
    static boolean hasBinding(ResourceLocation id) { return BEHAVIORS.containsKey(id); }
    static void invalid(ResourceLocation id, String source, Throwable failure) {
        SOURCES.put(id, source);
        FAILURES.put(id, RoleDataPackReloadListener.invalid(id, List.of(source), failure));
        org.slf4j.LoggerFactory.getLogger("sre/roles").error("Role provider failure {}", source, failure);
    }

    static void failedProvider(String mod, String source, Set<ResourceLocation> staged, Throwable failure) {
        var id = ResourceLocation.fromNamespaceAndPath(mod, "bootstrap");
        if (!hasBinding(id)) {
            invalid(id, source, failure);
            FAILED_PROVIDERS.put(mod, FAILURES.get(id));
        } else {
            FAILED_PROVIDERS.put(mod, RoleDataPackReloadListener.invalid(id, List.of(source), failure));
        }
        for (var key : staged) {
            if (!hasBinding(key)) invalid(key, source, failure);
        }
    }

    record Binding(ResourceLocation id, SRERole role, int originalMinimum,
                   RoleFileDefinition.Spawn spawn, RoleComponents.Shop shop, Exception failure) {
        boolean available() { return spawn != null; }
    }

    /** Parse every descriptor with the provider's own staged component codecs before publication. */
    static Binding prepare(ModContainer provider, SRERole role, com.mojang.serialization.Codec<RoleFileDefinition> codec) {
        var id = role.identifier();
        int original = role.defaultEnableNeedPlayerCount;
        String file = "data/" + id.getNamespace() + "/sre_roles/" + id.getPath() + ".json";
        try {
            var path = provider.findPath(file).orElseGet(() -> provider.findPath("resourcepacks/production_roles/" + file)
                    .orElseThrow(() -> new IllegalArgumentException("Missing behavior descriptor " + file)));
            try (var reader = Files.newBufferedReader(path)) {
                var data = RoleDataPackReloadListener.merge(null, JsonParser.parseReader(reader).getAsJsonObject());
                if (data == null) return new Binding(id, role, original, null, null, null);
                var definition = codec.parse(JsonOps.INSTANCE, data).getOrThrow();
                definition.validateStructure();
                applyDefaults(role, definition, data, original);
                TMMRoles.addRoleComponents(role.getComponentKey());
                TMMRoles.addRoleComponents(role.getSparseSlotKey());
                return new Binding(id, role, original, definition.spawn(), definition.components().get(RoleComponents.SHOP), null);
            }
        } catch (Exception ex) {
            return new Binding(id, role, original, null, null, ex);
        }
    }

    static void publishProvider(String source, List<Binding> batch) {
        for (var binding : batch) {
            var id = binding.id();
            SOURCES.put(id, source);
            if (binding.failure() != null) {
                invalid(id, source, binding.failure());
            } else if (binding.available()) {
                FAILURES.remove(id);
                ORIGINAL_MINIMUM.put(id, binding.originalMinimum());
                BASE_SPAWN.put(id, binding.spawn());
                if (binding.shop() != null) BASE_SHOPS.put(id, binding.shop());
                BEHAVIORS.put(id, binding.role());
            }
        }
        publishBindings();
    }

    static void publishBindings() {
        published = new Publication(new Catalog(false, Collections.unmodifiableMap(new LinkedHashMap<>(BEHAVIORS)),
                Map.of(), Map.of(), Map.of()), published.revision + 1);
    }

    /** During bootstrap there is no pack snapshot yet. A loaded, empty pack still excludes every ID. */
    public static boolean loaded() { return publication().loaded(); }
    public static Map<ResourceLocation, Entry> diagnostics() { return active().entries; }
    public static Map<ResourceLocation, ResourceLocation> aliases() { return publication().aliases(); }
    public static long revision() { return publication().revision; }
    public static RoleFileDefinition.Spawn baseSpawn(ResourceLocation id) { return BASE_SPAWN.get(id); }
    public static boolean available(ResourceLocation id) { return publication().available(id); }

    public static synchronized void initialize() {
        if (initialized) return;
        initialized = true;
        RoleDiscovery.discover(true, null);
    }

    public static void installLifecycle() {
        PlayerActionRules.registerDamage(RolePacks::damage);
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new RoleDataPackReloadListener());
        RoleDiagnostics.register();
        RoleCatalogSync.register();
        ServerLifecycleEvents.SERVER_STARTING.register(s -> {
            server = s;
            acceptPrepared();
        });
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((s, resources, success) -> {
            if (success) acceptPrepared();
            else prepared = null;
        });
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (pending != null && pending != failed && !locked()) promote();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            server = null;
            pending = prepared = failed = rejected = null;
            publishBindings();
        });
    }

    public static boolean hasExtensionHost() { return RoleHostOrder.installed().host() != null; }

    public static synchronized void bootstrapExtensions(Host services) {
        if (extensionsLoaded) return;
        initialize();
        extensionsLoaded = true;
        host = services;
        RoleDiscovery.discover(false, services);
        collectingSkills = true;
        RoleSkill.getAllSkills().forEach(skill -> RoleSkills.capture(skill.roleId(), RoleSkill.getDefinitions(skill.roleId())));
    }

    // Fabric does not sort main entrypoints by dependency. Some native behavior constructors
    // may finish after Core's transaction. Only bind to an already declared role during bootstrap.
    public static void bindInitialSkills(ResourceLocation owner, List<RoleSkill.Definition> definitions) {
        if (collectingSkills && BEHAVIORS.containsKey(owner)) RoleSkills.capture(owner, definitions);
    }

    static void seal() { collectingSkills = false; }

    static void stage(Map<ResourceLocation, Entry> entries) { prepared = Collections.unmodifiableMap(new TreeMap<>(entries)); }
    static void acceptPrepared() {
        if (prepared == null) return;
        rejected = null;
        pending = prepared;
        prepared = null;
        if (!locked()) promote();
    }

    private static boolean locked() {
        if (host != null) return host.locked();
        return server != null && server.overworld() != null && SREGameWorldComponent.KEY.get(server.overworld()).isRunning();
    }

    public static void promote() {
        if (!promoteForBoundary()) return;
        if (host != null) host.changed(server);
        if (!pairedSync()) RoleCatalogSync.broadcast(server);
    }

    static boolean pairedSync() { return host != null && host.pairedSync(); }
    public static void sendSnapshot(ServerPlayer player, CustomPacketPayload snapshot) {
        RoleCatalogSync.sendPaired(player, snapshot);
    }

    public static boolean hasPending() { return pending != null; }

    /** At a round boundary the host already owns the notification, so never send from this method. */
    public static boolean promoteForBoundary() {
        if (pending == null || locked() || CANDIDATE.get() != null) return false;
        var entries = pending;
        try {
            activate(entries, host);
            if (pending == entries) pending = null;
            failed = null;
            return true;
        } catch (RuntimeException failure) {
            failed = entries;
            org.slf4j.LoggerFactory.getLogger("sre/roles").error(
                    "Role catalog activation failed, retaining revision {}", published.revision, failure);
            return false;
        }
    }

    static void receive(Map<ResourceLocation, Entry> entries) {
        seal();
        if (server == null) activate(entries, null);
    }
    public static void disconnect() { if (server == null) publishBindings(); }

    private static void activate(Map<ResourceLocation, Entry> entries, Host coordinator) {
        var next = new Publication(compile(entries), published.revision + 1);
        // A broken overlay must not silently remove an already working role, or let Core
        // publish a snapshot built from only the surviving part of that overlay.
        if (published.loaded()) {
            var invalid = new TreeMap<ResourceLocation, Entry>();
            next.catalog.entries.forEach((id, entry) -> {
                if ("INVALID".equals(entry.status()) && published.catalog.roles.containsKey(id)) invalid.put(id, entry);
            });
            if (!invalid.isEmpty()) {
                if (pending == entries) {
                    rejected = Map.copyOf(invalid);
                    pending = null;
                }
                throw new IllegalArgumentException("Invalid role overrides " + invalid.keySet());
            }
        }
        CANDIDATE.set(next);
        try {
            if (coordinator == null || !coordinator.activate(next.revision)) refreshDefaults();
            published = next;
        } finally {
            CANDIDATE.remove();
        }
    }

    private static Catalog compile(Map<ResourceLocation, Entry> entries) {
        var roles = new TreeMap<ResourceLocation, SRERole>();
        var aliases = new TreeMap<ResourceLocation, ResourceLocation>();
        var skills = new TreeMap<ResourceLocation, List<RoleSkill.Definition>>();
        var report = new TreeMap<>(entries);
        report.putAll(FAILURES);
        for (var entry : new ArrayList<>(report.values())) {
            var def = entry.definition();
            if (def == null) continue;
            var id = entry.id();
            try {
                var role = BEHAVIORS.get(id);
                if (role == null && FAILED_PROVIDERS.containsKey(id.getNamespace())) {
                    var failed = FAILED_PROVIDERS.get(id.getNamespace());
                    report.put(id, new Entry(id, "INVALID", entry.lineage(), failed.codeProvider(),
                            failed.errorDetail(), null, null));
                    continue;
                }
                if (role == null) role = new NormalRole(id, 0xFFFFFF, true, false, SRERole.MoodType.REAL, 200, false);
                var compiled = RoleSkills.compile(id, def.skills());
                RoleShops.validate(id, role, def.components().get(RoleComponents.SHOP));
                roles.put(id, role);
                skills.put(id, compiled);
                for (var alias : def.aliases()) if (!entries.containsKey(alias)) aliases.putIfAbsent(alias, id);
            } catch (RuntimeException ex) {
                report.put(id, RoleDataPackReloadListener.invalid(id, entry.lineage(), ex));
            }
        }
        return new Catalog(true, Collections.unmodifiableMap(roles), Collections.unmodifiableMap(report),
                Map.copyOf(aliases), Map.copyOf(skills));
    }

    public static void refreshDefaults() {
        var snapshot = active();
        if (!snapshot.resolved) return;
        var undo = new ArrayDeque<Runnable>();
        try {
            snapshot.roles.forEach((id, role) -> {
                undo.push(role.checkpointPackDefaults());
                applyDefaults(role, defaults(snapshot.entries.get(id)));
            });
        } catch (RuntimeException | Error failure) {
            undo.forEach(Runnable::run);
            throw failure;
        }
    }

    /** A replacement may share the key but never receives the original object's pack writes. */
    public static RolePackDefaults defaults(SRERole role) {
        return publication().defaults(role);
    }

    private static RolePackDefaults defaults(Entry entry) {
        return defaults(entry.definition(), entry.data(),
                ORIGINAL_MINIMUM.getOrDefault(entry.id(), entry.definition().spawn().minPlayers()));
    }

    private static void applyDefaults(SRERole role, RoleFileDefinition def, JsonObject data, int original) {
        applyDefaults(role, defaults(def, data, original));
    }

    private static RolePackDefaults defaults(RoleFileDefinition def, JsonObject data, int original) {
        var spawn = def.spawn();
        boolean explicit = data.has("spawn") && data.getAsJsonObject("spawn").has("min_players");
        var shop = def.components().get(RoleComponents.SHOP);
        return new RolePackDefaults(spawn.maxCount(), RolePackDefaults.minimum(spawn.minPlayers(), explicit, original),
                shop == null ? -1 : shop.initialCoins(), def.faction().getPath());
    }

    private static void applyDefaults(SRERole role, RolePackDefaults defaults) {
        if (role.defaultMaxCount != defaults.maxCount()) role.setDefaultMax(defaults.maxCount());
        if (role.defaultEnableNeedPlayerCount != defaults.minPlayers())
            role.setDefaultEnableNeededPlayerCount(defaults.minPlayers());
        var current = new RolePackDefaults.Team(role.isInnocent(), role.canUseKiller(), role.isVigilanteTeam(),
                role.isNeutrals(), role.isNeutralForKiller(), role.isNeutralForInnocent());
        var team = defaults.resolve(current);
        if (!team.equals(current)) {
            role.setInnocent(team.innocent()).setCanUseKiller(team.canUseKiller())
                    .setNeutralForKiller(team.neutralForKiller()).setNeutralForInnocent(team.neutralForInnocent())
                    .setNeutrals(team.neutral()).setVigilanteTeam(team.vigilanteTeam());
        }
        role.setInitialCoinCount(defaults.initialCoins());
    }

    static Publication publication() {
        var preview = CANDIDATE.get();
        return preview == null ? published : preview;
    }
    static Catalog active() { return publication().catalog; }
    static Map<ResourceLocation, Entry> pending() { return pending == null ? rejected : pending; }
    static RoleComponents.Shop packagedShop(ResourceLocation id) { return BASE_SHOPS.get(id); }
    static RoleFileDefinition definition(ResourceLocation role) {
        var entry = role == null ? null : active().entries.get(role);
        return entry == null ? null : entry.definition();
    }
    public static List<RoleSkill.Definition> skills(ResourceLocation id, List<RoleSkill.Definition> fallback) {
        var snapshot = active();
        return id == null || !snapshot.entries.containsKey(id) ? fallback : snapshot.skills.getOrDefault(id, List.of());
    }
    public static RoleFileDefinition.Spawn spawn(ResourceLocation role) {
        var def = definition(role);
        return def == null ? null : def.spawn();
    }

    public static boolean incompatible(ResourceLocation left, ResourceLocation right) {
        var a = spawn(left);
        var b = spawn(right);
        return (a != null && a.incompatible().contains(right)) || (b != null && b.incompatible().contains(left));
    }

    public static DataComponentMap components(ResourceLocation role) {
        var def = definition(role);
        return def == null ? DataComponentMap.EMPTY : def.components();
    }
    public static boolean visible(ResourceLocation role) { return publication().visible(role); }
    private static RoleComponents.Combat combat(ServerPlayer player) {
        var game = SREGameWorldComponent.KEY.get(player.level());
        if (!game.isRunning() || !PlayerParticipation.isActive(player)) return null;
        var role = game.getRole(player);
        return role == null ? null : components(role.identifier()).get(RoleComponents.COMBAT);
    }

    private static float damage(Player victim, net.minecraft.world.damagesource.DamageSource source, float damage) {
        if (!(victim instanceof ServerPlayer serverPlayer) || damage <= 0) return damage;
        var incoming = combat(serverPlayer);
        if (incoming != null) damage *= incoming.incomingDamageMultiplier();
        if (source.getEntity() instanceof ServerPlayer attacker) {
            var outgoing = combat(attacker);
            if (outgoing != null) damage *= outgoing.outgoingDamageMultiplier();
        }
        return damage;
    }

    public static boolean wins(ServerPlayer player, SRERole role) {
        if (role == null) return false;
        var def = definition(role.identifier());
        if (def == null || def.winPredicate().isEmpty()) return false;
        var predicate = resolve(WIN_PREDICATE, def.winPredicate().get());
        return predicate != null && predicate.testWin(new RoleActions(player, role.identifier(), null));
    }

    public static int scaleCooldown(ServerPlayer player, Item item, int ticks) {
        if (ticks <= 0 || player == null) return ticks;
        var game = SREGameWorldComponent.KEY.get(player.level());
        var role = game.getRole(player);
        if (role == null) return ticks;
        var rule = components(role.identifier()).get(RoleComponents.COOLDOWN);
        if (rule == null || !game.isRunning() || !PlayerParticipation.isActive(player)) return ticks;
        for (var modifier : rule.modifiers()) {
            if (modifier.item() != null ? item == net.minecraft.core.registries.BuiltInRegistries.ITEM.get(modifier.item())
                    : item.builtInRegistryHolder().is(TagKey.create(Registries.ITEM, modifier.itemTag())))
                ticks = modifier.multiplier() == 0 ? 0 : Math.max(1, Math.round(ticks * modifier.multiplier()));
        }
        return ticks;
    }

    public static void dispatch(Player player, SRERole role, String slot) {
        if (!(player instanceof ServerPlayer sp) || role == null) return;
        var def = definition(role.identifier());
        if (def == null) return;
        for (var skill : def.skills()) if (slot.equals(skill.slot())) {
            var handler = resolve(ROLE_SKILL_HANDLER, skill.handler());
            if (handler != null) handler.execute(new RoleActions(sp, role.identifier(), null));
        }
    }
}
