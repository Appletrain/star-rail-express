// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;
import io.wifi.starrailexpress.cca.SRERoleDataPlayerComponent;
import io.wifi.starrailexpress.contract.state.SafeSparseRoleSlotKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentProvider;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.sync.ComponentPacketWriter;
import org.ladysnake.cca.api.v3.component.sync.PlayerSyncPredicate;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
public final class SparseRoleSlotKey<C extends AutoSyncedComponent> {
    private static final Map<ResourceLocation, SparseRoleSlotKey<?>> REGISTRY = new ConcurrentHashMap<>();
    private final ResourceLocation id;
    private final Class<C> componentClass;
    private volatile Function<Player, C> factory;
    private SparseRoleSlotKey(ResourceLocation id, Class<C> componentClass, @Nullable Function<Player, C> factory) {
        this.id = Objects.requireNonNull(id, "id");
        this.componentClass = Objects.requireNonNull(componentClass, "componentClass");
        this.factory = factory;
    }
    @SuppressWarnings("unchecked")
    public static <C extends AutoSyncedComponent> SparseRoleSlotKey<C> getOrCreate(
            ResourceLocation id, Class<C> componentClass, Function<Player, C> factory) {
        SparseRoleSlotKey<C> key = (SparseRoleSlotKey<C>) REGISTRY.computeIfAbsent(
                id, k -> new SparseRoleSlotKey<>(k, componentClass, factory));
        if (factory != null && key.factory == null) { key.factory = factory; }
        return key;
    }
    @SuppressWarnings("unchecked")
    public static <C extends AutoSyncedComponent> SparseRoleSlotKey<C> getOrCreate(
            ResourceLocation id, Class<C> componentClass) {
        return (SparseRoleSlotKey<C>) REGISTRY.computeIfAbsent(id, k -> new SparseRoleSlotKey<>(k, componentClass, null));
    }
    public static @Nullable SparseRoleSlotKey<?> byId(ResourceLocation id) { return id == null ? null : REGISTRY.get(id); }
    public static <C extends AutoSyncedComponent> SafeSparseRoleSlotKey<C> registerSafe(
            ResourceLocation id, Class<C> type, Function<Player, C> factory) {
        var registered = getOrCreate(id, type, Objects.requireNonNull(factory, "factory"));
        if (registered.componentClass != type) throw new IllegalArgumentException("Conflicting slot type for " + id);
        return SafeSparseRoleSlotKey.forRegistered(id, type);
    }

    /** Retain dirty tracking and recipient filters when binding a role or delivering packets. */
    public static SparseRoleSlotKey<?> registered(SafeSparseRoleSlotKey<?> view) {
        return Objects.requireNonNull(byId(view.slotId()), "Unregistered slot " + view.slotId());
    }

    public static int registeredCount() { return REGISTRY.size(); }
    public void bindFactory(Function<Player, C> factory) { this.factory = Objects.requireNonNull(factory, "factory"); }
    public ResourceLocation getId() { return id; }
    public Class<C> getComponentClass() { return componentClass; }
    public C createInstance(Player player) {
        Function<Player, C> fn = this.factory;
        if (fn != null) { return fn.apply(player); }
        try {
            return componentClass.getDeclaredConstructor(Player.class).newInstance(player);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Missing factory or (Player) constructor for sparse slot " + id, e);
        }
    }
    public @Nullable C getNullable(@Nullable Object provider) {
        if (!(provider instanceof Player player)) { return null; }
        SRERoleDataPlayerComponent host = SRERoleDataPlayerComponent.KEY.getNullable(player);
        return host == null ? null : host.peekSlot(this);
    }
    public C getOrCreate(ServerPlayer player) {
        if (player.getServer() == null || !player.getServer().isSameThread())
            throw new IllegalStateException("Off-thread sparse slot allocation: " + id);
        return SRERoleDataPlayerComponent.KEY.get(player).getOrCreateSlot(this);
    }

    public @Nullable C peek(Player player) { return getNullable(player); }

    /** @deprecated Allocates implicitly. Use peek for reads or getOrCreate for server writes. */
    @Deprecated(since = "5.1.0")
    public C get(Object provider) {
        if (!(provider instanceof Player player)) {
            throw new NoSuchElementException(provider + " is not a Player for sparse role slot " + id);
        }
        return SRERoleDataPlayerComponent.KEY.get(player).getOrCreateSlot(this);
    }
    /**
     * Gets or creates the sparse slot instance for {@code provider}.
     * <p><strong>Warning:</strong> This method allocates and inserts a slot via {@code getOrCreateSlot}
     * if none is present yet. Callers performing read-only queries must use {@link #getNullable(Object)}
     * or {@link #maybePeek(Object)} instead.
     */
    @Deprecated(since = "5.1.0")
    public Optional<C> maybeGet(@Nullable Object provider) {
        if (!(provider instanceof Player player)) { return Optional.empty(); }
        SRERoleDataPlayerComponent host = SRERoleDataPlayerComponent.KEY.getNullable(player);
        return host == null ? Optional.empty() : Optional.ofNullable(host.getOrCreateSlot(this));
    }
    public Optional<C> maybePeek(@Nullable Object provider) { return Optional.ofNullable(getNullable(provider)); }
    public boolean isProvidedBy(@Nullable Object provider) { return provider instanceof Player; }
    public void sync(Object provider) {
        if (provider instanceof Player player && !player.level().isClientSide()) {
            SRERoleDataPlayerComponent host = SRERoleDataPlayerComponent.KEY.getNullable(player);
            if (host != null) { host.markSlotDirty(this); }
        }
    }
    public void remove(@Nullable Object provider) {
        if (provider instanceof Player player) {
            SRERoleDataPlayerComponent host = SRERoleDataPlayerComponent.KEY.getNullable(player);
            if (host != null) host.removeSlot(this, !player.level().isClientSide());
        }
    }
    public void sync(Object provider, ComponentPacketWriter writer) { sync(provider, writer, null); }
    public void sync(Object provider, ComponentPacketWriter writer, @Nullable PlayerSyncPredicate predicate) {
        if (writer == null) { sync(provider); return; }
        if (provider instanceof Player player && !player.level().isClientSide()) {
            SRERoleDataPlayerComponent host = SRERoleDataPlayerComponent.KEY.getNullable(player);
            if (host != null) host.flushCustomSlot(this, writer, predicate);
        }
    }
    public void syncWith(ServerPlayer recipient, ComponentProvider provider) {
        if (provider instanceof Player owner) {
            SRERoleDataPlayerComponent host = SRERoleDataPlayerComponent.KEY.getNullable(owner);
            if (host != null) { host.flushSingleSlotTo(this, recipient); }
        }
    }
    public void syncWith(ServerPlayer recipient, ComponentProvider provider, ComponentPacketWriter writer) {
        if (writer == null) { syncWith(recipient, provider); return; }
        if (provider instanceof Player owner) {
            SRERoleDataPlayerComponent host = SRERoleDataPlayerComponent.KEY.getNullable(owner);
            if (host != null) host.flushCustomSlotTo(this, recipient, writer);
        }
    }
    public void syncWith(ServerPlayer recipient, ComponentProvider provider, ComponentPacketWriter writer,
            PlayerSyncPredicate predicate) {
        if (predicate == null || predicate.shouldSyncWith(recipient)) { syncWith(recipient, provider, writer); }
    }
    @Override public String toString() { return "SparseRoleSlotKey[" + id + "]"; }
}
