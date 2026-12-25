// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.cca;
import io.wifi.starrailexpress.contract.state.SafeSparseRoleSlotKey;
import java.util.function.Supplier;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import net.fabricmc.api.EnvType;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.sync.ComponentPacketWriter;
import org.ladysnake.cca.api.v3.component.sync.PlayerSyncPredicate;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import org.ladysnake.cca.api.v3.util.CheckEnvironment;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
public class SRERoleDataPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    private static final Set<ResourceLocation> LOGGED_UNKNOWN_SLOTS = ConcurrentHashMap.newKeySet();
    public static final ComponentKey<SRERoleDataPlayerComponent> KEY = ComponentRegistry.getOrCreate(
            SRE.id("role_data"), SRERoleDataPlayerComponent.class);
    private static final byte MODE_FULL = 0;
    private static final byte MODE_SLOTS_DELTA = 1;
    private static final byte MODE_CLEAR_ALL_SLOTS = 2;
    private static final byte MODE_REMOVE_SLOT = 3;
    private final Player player;
    public RoleData roleData = null;
    public SRERole playerRole = null;
    private boolean initSync = false;
    // Plain values are transient and server-only. Registered CCA keys retain their own sync and lifecycle.
    private Object2ObjectOpenHashMap<ResourceLocation, Object> transientSlots;

    public static void installSafeSlots() {
        SafeSparseRoleSlotKey.installBackend(new SafeSparseRoleSlotKey.SlotStorageBackend() {
            @Override public <V> V peekSlot(Player player, ResourceLocation id, Class<V> type) {
                var host = KEY.getNullable(player);
                if (host == null) return null;
                var registered = SparseRoleSlotKey.byId(id);
                if (registered != null) return type.cast(host.peekSlot(registered));
                return host.transientSlots == null ? null : type.cast(host.transientSlots.get(id));
            }

            @Override public <V> V getOrCreateServerSlot(ServerPlayer player, ResourceLocation id, Supplier<V> factory) {
                var host = KEY.get(player);
                var registered = SparseRoleSlotKey.byId(id);
                if (registered != null) return (V) host.getOrCreateSlot(registered);
                if (host.transientSlots == null) host.transientSlots = new Object2ObjectOpenHashMap<>();
                return (V) host.transientSlots.computeIfAbsent(id, ignored -> java.util.Objects.requireNonNull(factory.get()));
            }

            @Override public void removeServerSlot(ServerPlayer player, ResourceLocation id) {
                var host = KEY.getNullable(player);
                if (host == null) return;
                if (host.transientSlots != null) host.transientSlots.remove(id);
                if (SparseRoleSlotKey.byId(id) != null) host.removeSlotById(id, true);
            }
        });
    }

    private boolean clearingAllSlots = false;
    private @Nullable Object2ObjectOpenHashMap<ResourceLocation, AutoSyncedComponent> activeSlots;
    private @Nullable ObjectArrayList<ServerTickingComponent> serverTickSlots;
    private @Nullable ObjectArrayList<ClientTickingComponent> clientTickSlots;
    private @Nullable ObjectOpenHashSet<ResourceLocation> dirtySlotIds;
    private transient ServerTickingComponent @Nullable [] cachedServerTickSlots;
    private transient boolean serverTickSlotsDirty = false;
    private transient ClientTickingComponent @Nullable [] cachedClientTickSlots;
    private transient boolean clientTickSlotsDirty = false;
    public SRERoleDataPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @SuppressWarnings("unchecked")
    public <C extends AutoSyncedComponent> @Nullable C peekSlot(SparseRoleSlotKey<C> key) {
        return (activeSlots == null || activeSlots.isEmpty()) ? null : (C) activeSlots.get(key.getId());
    }
    @SuppressWarnings("unchecked")
    public <C extends AutoSyncedComponent> C getOrCreateSlot(SparseRoleSlotKey<C> key) {
        if (activeSlots == null) activeSlots = new Object2ObjectOpenHashMap<>(4);
        AutoSyncedComponent existing = activeSlots.get(key.getId());
        if (existing != null) return (C) existing;
        C created = key.createInstance(player);
        activeSlots.put(key.getId(), created);
        if (created instanceof ServerTickingComponent st) {
            if (serverTickSlots == null) serverTickSlots = new ObjectArrayList<>(2);
            serverTickSlots.add(st);
            serverTickSlotsDirty = true;
        }
        if (created instanceof ClientTickingComponent ct) {
            if (clientTickSlots == null) clientTickSlots = new ObjectArrayList<>(2);
            clientTickSlots.add(ct);
            clientTickSlotsDirty = true;
        }
        return created;
    }
    public void removeSlot(SparseRoleSlotKey<?> key, boolean sendSync) {
        if (key != null) removeSlotById(key.getId(), sendSync);
    }
    private void removeSlotById(ResourceLocation id, boolean sendSync) {
        AutoSyncedComponent removed = null;
        if (activeSlots != null) {
            removed = activeSlots.remove(id);
            if (removed != null) {
                if (removed instanceof RoleComponent rc) {
                    try {
                        rc.clear();
                    } catch (Exception e) {
                        SRE.LOGGER.warn("Failed clearing role data/slot for {}", player.getScoreboardName(), e);
                    }
                }
                if (serverTickSlots != null && serverTickSlots.remove(removed)) { serverTickSlotsDirty = true; }
                if (clientTickSlots != null && clientTickSlots.remove(removed)) { clientTickSlotsDirty = true; }
            }
        }
        if (dirtySlotIds != null) dirtySlotIds.remove(id);
        if (sendSync && !player.level().isClientSide()) {
            final AutoSyncedComponent removedSlot = removed;
            KEY.sync(player, (buf, rec) -> { buf.writeByte(MODE_REMOVE_SLOT); buf.writeResourceLocation(id); },
                    rec -> removedSlot != null ? removedSlot.shouldSyncWith(rec) : rec == player);
        }
    }
    private static void writeFramedSlot(RegistryFriendlyByteBuf buf, ResourceLocation id, ComponentPacketWriter writer, ServerPlayer rec) {
        buf.writeResourceLocation(id);
        int lenPos = buf.writerIndex();
        buf.writeInt(0);
        int startPos = buf.writerIndex();
        writer.writeSyncPacket(buf, rec);
        buf.setInt(lenPos, buf.writerIndex() - startPos);
    }
    public void flushCustomSlot(SparseRoleSlotKey<?> key, ComponentPacketWriter writer, @Nullable PlayerSyncPredicate pred) {
        if (player.level().isClientSide() || clearingAllSlots || activeSlots == null) return;
        AutoSyncedComponent comp = activeSlots.get(key.getId());
        if (comp == null) return;
        KEY.sync(player, (buf, rec) -> { buf.writeByte(MODE_SLOTS_DELTA); buf.writeVarInt(1); writeFramedSlot(buf, key.getId(), writer, rec); },
                rec -> pred != null ? pred.shouldSyncWith(rec) : comp.shouldSyncWith(rec));
    }
    public void flushCustomSlotTo(SparseRoleSlotKey<?> key, ServerPlayer recipient, ComponentPacketWriter writer) {
        if (clearingAllSlots || activeSlots == null || activeSlots.get(key.getId()) == null) return;
        KEY.syncWith(recipient, player.asComponentProvider(), (buf, rec) -> {
            buf.writeByte(MODE_SLOTS_DELTA); buf.writeVarInt(1); writeFramedSlot(buf, key.getId(), writer, rec);
        }, r -> r == recipient);
    }
    public int activeSlotCount() { return activeSlots == null ? 0 : activeSlots.size(); }
    public void markSlotDirty(SparseRoleSlotKey<?> key) {
        if (player.level().isClientSide() || clearingAllSlots) return;
        if (dirtySlotIds == null) dirtySlotIds = new ObjectOpenHashSet<>(4);
        dirtySlotIds.add(key.getId());
    }
    public void flushSingleSlotTo(SparseRoleSlotKey<?> key, ServerPlayer recipient) {
        if (activeSlots == null) return;
        AutoSyncedComponent comp = activeSlots.get(key.getId());
        if (comp == null || !comp.shouldSyncWith(recipient)) return;
        KEY.syncWith(recipient, player.asComponentProvider(), (buf, rec) -> {
            buf.writeByte(MODE_SLOTS_DELTA);
            buf.writeVarInt(1);
            writeFramedSlot(buf, key.getId(), comp::writeSyncPacket, rec);
        }, r -> r == recipient);
    }
    public void flushDirtySlots() {
        if (dirtySlotIds == null || dirtySlotIds.isEmpty() || activeSlots == null || player.level().isClientSide()) return;
        List<ResourceLocation> snapshot = new ObjectArrayList<>(dirtySlotIds);
        dirtySlotIds.clear();
        KEY.sync(player, (buf, recipient) -> {
            buf.writeByte(MODE_SLOTS_DELTA);
            List<ResourceLocation> allowed = new ObjectArrayList<>(snapshot.size());
            for (int i = 0, n = snapshot.size(); i < n; i++) {
                ResourceLocation id = snapshot.get(i);
                AutoSyncedComponent comp = activeSlots.get(id);
                if (comp != null && comp.shouldSyncWith(recipient)) allowed.add(id);
            }
            buf.writeVarInt(allowed.size());
            for (int i = 0, n = allowed.size(); i < n; i++) {
                ResourceLocation id = allowed.get(i);
                AutoSyncedComponent comp = activeSlots.get(id);
                writeFramedSlot(buf, id, comp::writeSyncPacket, recipient);
            }
        }, recipient -> {
            for (int i = 0, n = snapshot.size(); i < n; i++) {
                AutoSyncedComponent comp = activeSlots.get(snapshot.get(i));
                if (comp != null && comp.shouldSyncWith(recipient)) return true;
            }
            return false;
        });
    }
    public void clearAllSlots(boolean sendSync) {
        transientSlots = null;
        boolean hadSlots = activeSlots != null && !activeSlots.isEmpty();
        if (hadSlots) {
            ObjectArrayList<AutoSyncedComponent> vals = new ObjectArrayList<>(activeSlots.values());
            clearingAllSlots = true;
            try {
                for (int i = 0, n = vals.size(); i < n; i++) {
                    if (vals.get(i) instanceof RoleComponent rc) {
                        try {
                            rc.clear();
                        } catch (Exception e) {
                            SRE.LOGGER.warn("Failed clearing role data/slot for {}", player.getScoreboardName(), e);
                        }
                    }
                }
            } finally {
                clearingAllSlots = false;
            }
            activeSlots.clear();
        }
        if (serverTickSlots != null) serverTickSlots.clear();
        if (clientTickSlots != null) clientTickSlots.clear();
        cachedServerTickSlots = null;
        serverTickSlotsDirty = false;
        cachedClientTickSlots = null;
        clientTickSlotsDirty = false;
        if (dirtySlotIds != null) dirtySlotIds.clear();
        if (sendSync && !player.level().isClientSide()) {
            KEY.sync(player, (buf, rec) -> buf.writeByte(MODE_CLEAR_ALL_SLOTS), rec -> true);
        }
    }
    @Override public boolean shouldSyncWith(ServerPlayer sp) {
        if (this.player == sp) return true;
        if (roleData != null && roleData.shouldSyncWith(sp)) return true;
        if (activeSlots != null && !activeSlots.isEmpty()) {
            for (AutoSyncedComponent c : activeSlots.values()) { if (c.shouldSyncWith(sp)) return true; }
        }
        return false;
    }
    @Override public void writeSyncPacket(RegistryFriendlyByteBuf buf, ServerPlayer recipient) {
        buf.writeByte(MODE_FULL);
        CompoundTag tag = new CompoundTag();
        if (this.player == recipient || (roleData != null && roleData.shouldSyncWith(recipient)
                && player.level() == recipient.level() && playerRole != null
                && SRERoleWorldComponent.KEY.get(player.level()).visibility().snapshot(recipient).roles().get(player.getUUID()) == playerRole)) {
            this.writeToSyncNbtWithPlayer(tag, buf.registryAccess(), recipient);
        } else {
            tag.putBoolean("__clear__", true);
        }
        buf.writeNbt(tag);
        if (activeSlots == null || activeSlots.isEmpty()) {
            buf.writeVarInt(0);
            return;
        }
        List<ResourceLocation> allowed = new ObjectArrayList<>(activeSlots.size());
        for (var e : activeSlots.object2ObjectEntrySet()) {
            if (e.getValue().shouldSyncWith(recipient)) allowed.add(e.getKey());
        }
        buf.writeVarInt(allowed.size());
        for (int i = 0, n = allowed.size(); i < n; i++) {
            ResourceLocation id = allowed.get(i);
            writeFramedSlot(buf, id, activeSlots.get(id)::writeSyncPacket, recipient);
        }
    }
    @CheckEnvironment(EnvType.CLIENT)
    private boolean readFramedSlots(RegistryFriendlyByteBuf buf, int count, @Nullable ObjectOpenHashSet<ResourceLocation> seenIds) {
        if (count < 0) return false;
        try {
            for (int i = 0; i < count; i++) {
                ResourceLocation id = buf.readResourceLocation();
                int len = buf.readInt();
                if (len < 0 || len > buf.readableBytes()) { buf.readerIndex(buf.writerIndex()); return false; }
                int endIdx = buf.readerIndex() + len;
                if (seenIds != null) seenIds.add(id);
                SparseRoleSlotKey<?> key = SparseRoleSlotKey.byId(id);
                if (key != null) {
                    try { getOrCreateSlot(key).applySyncPacket(buf); } finally { buf.readerIndex(endIdx); }
                } else {
                    if (LOGGED_UNKNOWN_SLOTS.add(id)) {
                        SRE.LOGGER.warn("Received unknown sparse role slot {} for {}", id, player.getScoreboardName());
                    }
                    buf.readerIndex(endIdx);
                }
            }
            return true;
        } catch (Throwable t) {
            SRE.LOGGER.warn("Failed reading framed sparse role slots for {}", player.getScoreboardName(), t);
            return false;
        }
    }
    @Override
    @CheckEnvironment(EnvType.CLIENT)
    public void applySyncPacket(RegistryFriendlyByteBuf buf) {
        byte mode = buf.readByte();
        if (mode == MODE_CLEAR_ALL_SLOTS) { clearAllSlots(false); return; }
        if (mode == MODE_REMOVE_SLOT) { removeSlotById(buf.readResourceLocation(), false); return; }
        if (mode == MODE_SLOTS_DELTA) { readFramedSlots(buf, buf.readVarInt(), null); return; }
        if (mode != MODE_FULL) return;
        CompoundTag tag = buf.readNbt();
        if (tag != null && !tag.isEmpty()) { this.readFromSyncNbt(tag, buf.registryAccess()); }
        int count = buf.readVarInt();
        ObjectOpenHashSet<ResourceLocation> seenIds = new ObjectOpenHashSet<>(Math.max(0, count));
        if (readFramedSlots(buf, count, seenIds) && activeSlots != null && !activeSlots.isEmpty()) {
            List<ResourceLocation> staleIds = null;
            for (ResourceLocation existingId : activeSlots.keySet()) {
                if (!seenIds.contains(existingId)) {
                    if (staleIds == null) staleIds = new ObjectArrayList<>();
                    staleIds.add(existingId);
                }
            }
            if (staleIds != null) {
                for (int i = 0, n = staleIds.size(); i < n; i++) {
                    removeSlotById(staleIds.get(i), false);
                }
            }
        }
    }
    @Override public void clientTick() {
        if (SREGameWorldComponent.getInstance(player).isRunning() && roleData != null) roleData.clientTick();
        if (clientTickSlots != null && !clientTickSlots.isEmpty()) {
            if (clientTickSlotsDirty || cachedClientTickSlots == null) {
                cachedClientTickSlots = clientTickSlots.toArray(ClientTickingComponent[]::new);
                clientTickSlotsDirty = false;
            }
            ClientTickingComponent[] snapshot = cachedClientTickSlots;
            for (int i = 0, n = snapshot.length; i < n; i++) {
                ClientTickingComponent ct = snapshot[i];
                if (ct != null && (!clientTickSlotsDirty || (clientTickSlots != null && clientTickSlots.contains(ct)))) {
                    ct.clientTick();
                }
            }
        }
    }
    @Override public void serverTick() {
        if (SREGameWorldComponent.getInstance(player).isRunning() && roleData != null) roleData.serverTick();
        if (serverTickSlots != null && !serverTickSlots.isEmpty()) {
            if (serverTickSlotsDirty || cachedServerTickSlots == null) {
                cachedServerTickSlots = serverTickSlots.toArray(ServerTickingComponent[]::new);
                serverTickSlotsDirty = false;
            }
            ServerTickingComponent[] snapshot = cachedServerTickSlots;
            for (int i = 0, n = snapshot.length; i < n; i++) {
                ServerTickingComponent st = snapshot[i];
                if (st != null && (!serverTickSlotsDirty || (serverTickSlots != null && serverTickSlots.contains(st)))) {
                    st.serverTick();
                }
            }
        }
        flushDirtySlots();
    }
    public <T extends RoleData> @Nullable T getOrCreateRoleData(Class<T> clazz) {
        if (this.roleData != null && clazz.isInstance(this.roleData)) {
            return clazz.cast(this.roleData);
        }
        try {
            var ctor = clazz.getDeclaredConstructor(RoleDataContext.class);
            SRERole currentRole = SREGameWorldComponent.getInstance(player).getRole(player);
            RoleDataContext ctx = new RoleDataContext(player, currentRole,
                    player.level().isClientSide() ? null : this::sync);
            T created = ctor.newInstance(ctx);
            this.playerRole = currentRole;
            this.roleData = created;
            if (!player.level().isClientSide()) {
                this.initSync = true;
                created.init();
                this.sync();
            }
            return created;
        } catch (ReflectiveOperationException e) {
            SRE.LOGGER.error("Error while create instance.", e);
            return null;
        }
    }
    @Override public void init() { serverInit(); }
    public void serverInit() {
        final var cca = SREGameWorldComponent.getInstance(player);
        SRERole nextRole = cca.getRole(player);
        if (nextRole == null) { clear(); return; }
        boolean hadPreviousRoleOrData = playerRole != null || roleData != null || initSync;
        if (roleData != null) {
            try {
                roleData.clear();
            } catch (Exception e) {
                SRE.LOGGER.warn("Failed clearing previous role data for {}", player.getScoreboardName(), e);
            }
            roleData = null;
        }
        playerRole = nextRole;
        final var roleDataFunc = playerRole.getRoleDataFunc();
        if (roleDataFunc != null) {
            final RoleDataContext ctx = new RoleDataContext(player, playerRole, this::sync);
            roleData = roleDataFunc.apply(ctx);
        }
        if (roleData != null) {
            initSync = true;
            sync();
            roleData.init();
        } else {
            initSync = false;
            if (hadPreviousRoleOrData) {
                sync();
            }
        }
    }
    public void clientInit() {
        final var cca = SREGameWorldComponent.getInstance(player);
        playerRole = cca.getRole(player);
        if (playerRole == null) { clearLocalOnly(); return; }
        final var roleDataFunc = playerRole.getRoleDataFunc();
        if (roleDataFunc != null) {
            final RoleDataContext ctx = new RoleDataContext(player, playerRole, null);
            roleData = roleDataFunc.apply(ctx);
        } else {
            roleData = null;
        }
    }
    private void clearLocalOnly() {
        playerRole = null;
        roleData = null;
        initSync = false;
    }
    public void clearRoleDataOnly() {
        boolean hadRoleOrData = playerRole != null || roleData != null || initSync;
        if (roleData != null) {
            try {
                roleData.clear();
            } catch (Exception e) {
                SRE.LOGGER.warn("Failed clearing role data/slot for {}", player.getScoreboardName(), e);
            }
        }
        clearLocalOnly();
        if (hadRoleOrData && !player.level().isClientSide()) sync();
    }
    public void clearForDiscard() {
        if (roleData != null) {
            try {
                roleData.clear();
            } catch (Exception e) {
                SRE.LOGGER.warn("Failed clearing role data on discard for {}", player.getScoreboardName(), e);
            }
        }
        clearAllSlots(false);
        clearLocalOnly();
    }
    @Override public void clear() {
        boolean hadRoleOrData = playerRole != null || roleData != null || initSync;
        if (roleData != null) {
            try {
                roleData.clear();
            } catch (Exception e) {
                SRE.LOGGER.warn("Failed clearing role data/slot for {}", player.getScoreboardName(), e);
            }
        }
        clearAllSlots(!player.level().isClientSide());
        clearLocalOnly();
        if (hadRoleOrData && !player.level().isClientSide()) sync();
    }
    public void sync() {
        if (!player.level().isClientSide()) KEY.sync(this.player);
        initSync = false;
    }
    @Override public void writeToSyncNbt(CompoundTag tag, Provider registryLookup) {
        if (playerRole != null) { tag.putString("__role__", playerRole.identifier().toString()); }
        if (initSync) { tag.putBoolean("__init__", true); return; }
        if (roleData == null) { tag.putBoolean("__clear__", true); return; }
        roleData.writeToSyncNbt(tag, registryLookup);
    }
    @Override public void readFromSyncNbt(CompoundTag tag, Provider registryLookup) {
        if (tag.contains("__init__")) {
            SRERole syncedRole = resolveSyncedRole(tag);
            if (syncedRole != null) {
                initRoleDataClient(syncedRole);
            } else {
                clientInit();
            }
            return;
        }
        if (tag.contains("__clear__")) { clearLocalOnly(); return; }
        SRERole syncedRole = resolveSyncedRole(tag);
        if (syncedRole != null && (this.playerRole != syncedRole || this.roleData == null)) {
            initRoleDataClient(syncedRole);
        } else if (this.roleData == null) {
            clientInit();
        }
        if (roleData != null) roleData.readFromSyncNbt(tag, registryLookup);
    }
    private @Nullable SRERole resolveSyncedRole(CompoundTag tag) {
        if (!tag.contains("__role__", CompoundTag.TAG_STRING)) { return null; }
        ResourceLocation roleId = ResourceLocation.tryParse(tag.getString("__role__"));
        return roleId == null ? null : TMMRoles.getRole(roleId);
    }
    private void initRoleDataClient(SRERole role) {
        this.playerRole = role;
        final var roleDataFunc = role.getRoleDataFunc();
        final RoleDataContext ctx = new RoleDataContext(player, role, null);
        this.roleData = roleDataFunc != null ? roleDataFunc.apply(ctx) : null;
    }
    public void onRemoveRole() {
        clearRoleDataOnly();
    }

    /**
     * Captures an authoritative server-side checkpoint of both {@link #roleData} and all active
     * {@link SparseRoleSlotKey} slots so rewind mechanics can restore role progress losslessly.
     */
    public CompoundTag captureServerSnapshot(Provider registryLookup) {
        CompoundTag out = new CompoundTag();
        if (playerRole != null) {
            out.putString("role", playerRole.identifier().toString());
        }
        if (roleData != null) {
            CompoundTag rd = new CompoundTag();
            roleData.writeServerSnapshot(rd, registryLookup);
            out.put("roleData", rd);
        }
        if (activeSlots != null && !activeSlots.isEmpty()) {
            CompoundTag slots = new CompoundTag();
            for (var entry : activeSlots.object2ObjectEntrySet()) {
                ResourceLocation slotId = entry.getKey();
                AutoSyncedComponent comp = entry.getValue();
                if (comp == null) continue;
                CompoundTag slotTag = new CompoundTag();
                CompoundTag persistTag = new CompoundTag();
                comp.writeToNbt(persistTag, registryLookup);
                if (!persistTag.isEmpty()) {
                    slotTag.put("nbt", persistTag);
                }
                if (comp instanceof RoleComponent rc) {
                    CompoundTag syncTag = new CompoundTag();
                    rc.writeToSyncNbt(syncTag, registryLookup);
                    if (!syncTag.isEmpty()) {
                        slotTag.put("sync", syncTag);
                    }
                }
                slots.put(slotId.toString(), slotTag);
            }
            out.put("slots", slots);
        }
        return out;
    }

    /**
     * Restores an authoritative server-side checkpoint created by {@link #captureServerSnapshot(Provider)}
     * and synchronizes both {@link #roleData} and restored sparse slots to tracking clients.
     */
    public void restoreServerSnapshot(CompoundTag snapshot, Provider registryLookup) {
        if (snapshot == null) return;
        SRERole expectedRole = null;
        if (snapshot.contains("role", CompoundTag.TAG_STRING)) {
            ResourceLocation roleId = ResourceLocation.tryParse(snapshot.getString("role"));
            expectedRole = roleId == null ? null : TMMRoles.getRole(roleId);
        }
        if (expectedRole != null && (this.playerRole != expectedRole || this.roleData == null)) {
            this.playerRole = expectedRole;
            final var roleDataFunc = expectedRole.getRoleDataFunc();
            this.roleData = roleDataFunc != null
                    ? roleDataFunc.apply(new RoleDataContext(player, expectedRole, this::sync))
                    : null;
        }
        if (this.roleData != null && snapshot.contains("roleData", CompoundTag.TAG_COMPOUND)) {
            this.roleData.readServerSnapshot(snapshot.getCompound("roleData"), registryLookup);
        }
        transientSlots = null;
        if (!snapshot.contains("slots", CompoundTag.TAG_COMPOUND)) {
            clearAllSlots(!player.level().isClientSide());
        } else {
            CompoundTag slots = snapshot.getCompound("slots");
            Set<String> snapshotKeys = slots.getAllKeys();
            if (snapshotKeys.isEmpty()) {
                clearAllSlots(!player.level().isClientSide());
            } else {
                ObjectOpenHashSet<ResourceLocation> keepIds = new ObjectOpenHashSet<>(snapshotKeys.size());
                for (String keyStr : snapshotKeys) {
                    ResourceLocation slotId = ResourceLocation.tryParse(keyStr);
                    if (slotId != null && SparseRoleSlotKey.byId(slotId) != null) {
                        keepIds.add(slotId);
                    }
                }
                if (activeSlots != null && !activeSlots.isEmpty()) {
                    for (ResourceLocation existingId : new ObjectArrayList<>(activeSlots.keySet())) {
                        if (!keepIds.contains(existingId)) {
                            removeSlotById(existingId, !player.level().isClientSide());
                        }
                    }
                }
                for (String keyStr : snapshotKeys) {
                    ResourceLocation slotId = ResourceLocation.tryParse(keyStr);
                    SparseRoleSlotKey<?> slotKey = SparseRoleSlotKey.byId(slotId);
                    if (slotKey == null) continue;
                    boolean existed = activeSlots != null && activeSlots.containsKey(slotId);
                    AutoSyncedComponent comp = getOrCreateSlot(slotKey);
                    if (existed && comp instanceof RoleComponent rc) {
                        clearingAllSlots = true;
                        try {
                            rc.clear();
                        } catch (Exception e) {
                            SRE.LOGGER.warn("Failed clearing role data/slot for {}", player.getScoreboardName(), e);
                        } finally {
                            clearingAllSlots = false;
                        }
                    }
                    CompoundTag slotTag = slots.getCompound(keyStr);
                    if (slotTag.contains("nbt", CompoundTag.TAG_COMPOUND)) {
                        comp.readFromNbt(slotTag.getCompound("nbt"), registryLookup);
                    }
                    if (comp instanceof RoleComponent rc && slotTag.contains("sync", CompoundTag.TAG_COMPOUND)) {
                        rc.readFromSyncNbt(slotTag.getCompound("sync"), registryLookup);
                    }
                    markSlotDirty(slotKey);
                }
            }
        }
        if (!player.level().isClientSide()) {
            this.initSync = false;
            sync();
            flushDirtySlots();
        }
    }
}
