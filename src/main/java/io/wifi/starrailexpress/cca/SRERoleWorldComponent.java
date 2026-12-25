// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.cca;
import io.wifi.starrailexpress.contract.role.RoleCatalogBridgeSpi;
import io.wifi.starrailexpress.contract.role.RoleAssignment;
import io.wifi.starrailexpress.api.registry.RoleChanges;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleVisibilityService;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.util.SRETrackedMaps;
import io.wifi.starrailexpress.util.CollisionRuntimeCache;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import java.util.*;
import java.util.Map.Entry;
public class SRERoleWorldComponent implements AutoSyncedComponent {
    public static final ComponentKey<SRERoleWorldComponent> KEY = ComponentRegistry.getOrCreate(SRE.id("roles"),
            SRERoleWorldComponent.class);
    private final Level world;
    HashMap<String, SRERole> pathToRole = new HashMap<>();
    private final SRETrackedMaps.TrackedRoleMap<SRERole> roles = new SRETrackedMaps.TrackedRoleMap<>();
    private final Map<UUID, SRERole> roleView = Collections.unmodifiableMap(roles);
    private final Map<UUID, Change> staged = new HashMap<>();
    public static final int VIEW_VERSION = 2;
    private final RoleVisibilityService visibility;
    private final Set<UUID> teammates = new HashSet<>();
    private final Set<UUID> inspected = new HashSet<>();
    private volatile Set<UUID> instinctHidden = Set.of();
    private volatile Set<UUID> hiddenWhenEnabled = Set.of();
    private final Map<UUID, Integer> instinctColors = new HashMap<>();
    private final Map<UUID, SRERole> publicSkinRoles = new HashMap<>();
    private boolean incompatibleView;
    private long viewRevision;
    private static java.util.function.Consumer<Map<UUID, SRERole>> clientResult = ignored -> {};

    public static void onClientResult(java.util.function.Consumer<Map<UUID, SRERole>> listener) {
        clientResult = Objects.requireNonNull(listener);
    }

    public SRERoleWorldComponent(Level world) {
        this.world = world;
        this.visibility = world instanceof ServerLevel level ? new RoleVisibilityService(level) : null;
    }

    public RoleVisibilityService visibility() { return Objects.requireNonNull(visibility, "Server roles only"); }
    public boolean isVisibleTeammate(UUID target) { return teammates.contains(target); }
    public boolean isInspected(UUID target) { return inspected.contains(target); }
    public boolean isInstinctHidden(UUID target) { return target != null && instinctHidden.contains(target); }
    public boolean isInstinctHidden(UUID target, boolean enabled) {
        return isInstinctHidden(target) || (enabled && target != null && hiddenWhenEnabled.contains(target));
    }
    public @Nullable Integer getInstinctColorOverride(UUID target) { return target == null ? null : instinctColors.get(target); }
    public @Nullable SRERole getPublicSkinRole(@Nullable UUID target) {
        if (target == null) return null;
        if (world instanceof ServerLevel serverLevel) {
            SRERole role = roles.get(target);
            if (role == null) return null;
            return RoleVisibilityService.hasPublicFixedSkin(role, serverLevel.getPlayerByUUID(target)) ? role : null;
        }
        return publicSkinRoles.get(target);
    }
    public boolean isPublicLooseEndVisual(@Nullable UUID target) {
        if (target == null) return false;
        return RoleVisibilityService.isLooseEndRole(getPublicSkinRole(target))
                || RoleVisibilityService.isLooseEndRole(roles.get(target));
    }
    public boolean incompatibleView() { return incompatibleView; }
    public long viewRevision() { return viewRevision; }
    /** Server-local assignment generation, including silent role writes. Zero means unassigned. */
    public long assignmentSequence(UUID player) {
        return world instanceof ServerLevel ? roles.assignmentSequence(player) : 0L;
    }
    public void addRole(Player player, SRERole role) {
        if (player == null) { return; }
        this.addRole(player.getUUID(), role);
    }
    public void addRole(UUID player, SRERole role, boolean sync) {
        if (player == null) { return; }
        write(player, role);
        if (sync)
            this.sync();
    }
    public void addRole(UUID player, SRERole role) { this.addRole(player, role, true); }
    public void removeRole(Player player) { this.removeRole(player.getUUID()); }
    public void removeRole(UUID player) { this.removeRole(player, true); }
    public void removeRole(UUID player, boolean sync) {
        if (player == null) return;
        write(player, null);
        if (sync)
            this.sync();
    }

    private void write(UUID player, @Nullable SRERole next) {
        staged.remove(player);
        if (next == null) roles.remove(player);
        else roles.put(player, next);
        // An inspection belongs to an assignment, even if the same role object is re-used.
        if (visibility != null) visibility.invalidate(player);
    }

    /** Server host adapter only. Guard the request before entering this reversible section. */
    public RoleAssignment stageRole(ServerPlayer player, @Nullable SRERole next) {
        if (player.level() != world || !player.serverLevel().getServer().isSameThread())
            throw new IllegalStateException("Role changes require the player's server thread");
        UUID id = player.getUUID();
        if (staged.containsKey(id)) throw new IllegalStateException("Role change already staged for " + id);
        var change = new Change(player, roles.get(id), next);
        write(id, next);
        staged.put(id, change);
        return change;
    }

    private final class Change implements RoleAssignment {
        private final ServerPlayer player;
        private final UUID id;
        private final SRERole previous;
        private final SRERole next;
        private boolean committed;

        private Change(ServerPlayer player, SRERole previous, SRERole next) {
            this.player = player;
            this.id = player.getUUID();
            this.previous = previous;
            this.next = next;
        }

        @Override public net.minecraft.resources.ResourceLocation previousRole() {
            return previous == null ? null : previous.identifier();
        }

        @Override public void commit() {
            if (committed || staged.get(id) != this || player.level() != world
                    || world.getPlayerByUUID(id) != player)
                throw new IllegalStateException("Expired role change for " + id);
            committed = true;
        }

        @Override public boolean rollback() {
            if (committed || staged.get(id) != this) return false;
            // Restore absence explicitly. Never rewind the assignment counter or revive grants.
            write(id, previous);
            sync();
            return true;
        }

        @Override public void publish(boolean record, boolean addStats, java.util.function.Consumer<Runnable> removalScope) {
            if (!committed || !staged.remove(id, this))
                throw new IllegalStateException("Role change is not current for " + id);
            RoleChanges.publish(player, previous, next, record, addStats, removalScope);
        }
    }

    public void resetRole(SRERole role) { this.resetRole(role, true); }
    public void resetRole(SRERole role, boolean sync) {
        for (UUID player : getAllWithRole(role)) removeRole(player, false);
        if (sync)
            this.sync();
    }
    public void sync() {
        if (this.world != null) {
            KEY.sync(this.world);
        }
    }
    public void setRoles(List<UUID> players, SRERole role) {
        if (players == null) { return; }
        resetRole(role, false);
        for (UUID player : players) {
            if (player == null) continue;
            addRole(player, role, false);
        }
        this.sync();
    }
    /** Detached snapshot for the legacy HashMap ABI. Use roleView() for read-only iteration. */
    public HashMap<UUID, SRERole> getRoles() { return new HashMap<>(roles); }
    public Map<UUID, SRERole> roleView() { return roleView; }
    public SRERole getRole(Player player) {
        if (player == null) { return null; }
        return getRole(player.getUUID());
    }
    public @Nullable SRERole getRole(UUID uuid) {
        if (uuid == null) { return null; }
        return roles.get(uuid);
    }
    public List<UUID> getAllKillerTeamPlayers() {
        List<UUID> ret = new ArrayList<>();
        roles.forEach((uuid, playerRole) -> {
            if ((isKillerTeamRole(playerRole))) { ret.add(uuid); }
        });
        return ret;
    }
    public List<UUID> getAllKillerPlayers() {
        List<UUID> ret = new ArrayList<>();
        roles.forEach((uuid, playerRole) -> {
            if (playerRole != null && playerRole.canUseKiller() && !playerRole.isNeutrals()) { ret.add(uuid); }
        });
        return ret;
    }
    public List<UUID> getAllWithRole(SRERole role) {
        List<UUID> ret = new ArrayList<>();
        roles.forEach((uuid, playerRole) -> {
            if (playerRole == role) { ret.add(uuid); }
        });
        return ret;
    }
    public boolean isRole(@NotNull Player player, SRERole role) {
        if (player == null) { return role == null; }
        return isRole(player.getUUID(), role);
    }
    public boolean isRole(@NotNull UUID uuid, SRERole role) {
        if (uuid == null) { return role == null; }
        return this.roles.get(uuid) == role;
    }
    public boolean isNeutralForKiller(@NotNull Player player) {
        SRERole role = getRole(player);
        return role != null && role.isNeutralForKiller();
    }
    public boolean canUseKillerFeatures(@NotNull Player player) {
        SRERole role = getRole(player);
        return role != null && role.canUseKiller();
    }
    public boolean isInnocent(@NotNull Player player) {
        SRERole role = getRole(player);
        return role != null && role.isInnocent();
    }
    public void clearRoleMap(boolean sync) {
        staged.clear();
        this.roles.clear();
        teammates.clear();
        inspected.clear();
        instinctHidden = Set.of();
        hiddenWhenEnabled = Set.of();
        instinctColors.clear();
        publicSkinRoles.clear();
        if (visibility != null) visibility.reset();
        if (sync)
            this.sync();
    }
    public void clearRoleMap() { clearRoleMap(true); }
    @Override public boolean shouldSyncWith(ServerPlayer sp) { return sp.level() == world; }

    @Override public void writeSyncPacket(RegistryFriendlyByteBuf buf, ServerPlayer recipient) {
        var view = visibility().snapshot(recipient);
        CompoundTag tag = new CompoundTag();
        tag.putInt("roleViewVersion", VIEW_VERSION);
        if (view.active()) tag.putBoolean("active", true);
        if (view.finalRoles()) tag.putBoolean("finalRoles", true);
        writeRoles(tag, view.roles());
        writeIds(tag, "teammates", view.teammates());
        writeIds(tag, "inspected", view.inspected());
        writeIds(tag, "instinctHidden", view.instinctHidden());
        writeIds(tag, "instinctHiddenWhenEnabled", view.hiddenWhenEnabled());
        writeInstinctColors(tag, view.instinctColors());
        writePublicSkinRoles(tag, view.publicSkinRoles());
        buf.writeNbt(tag);
        visibility.recordSync(recipient, view);
    }

    @Override public void applySyncPacket(RegistryFriendlyByteBuf buf) {
        applyView(buf.readNbt());
    }

    void applyView(@Nullable CompoundTag tag) {
        clearRoleMap(false);
        viewRevision++;
        CollisionRuntimeCache.bumpEpoch();
        incompatibleView = tag == null || tag.getInt("roleViewVersion") != VIEW_VERSION;
        if (incompatibleView) {
            clientResult.accept(Map.of());
            return;
        }
        readRoles(tag, false);
        readIds(tag, "teammates", teammates);
        readIds(tag, "inspected", inspected);
        var hidden = new HashSet<UUID>();
        readIds(tag, "instinctHidden", hidden);
        instinctHidden = Set.copyOf(hidden);
        var conditional = new HashSet<UUID>();
        readIds(tag, "instinctHiddenWhenEnabled", conditional);
        hiddenWhenEnabled = Set.copyOf(conditional);
        readInstinctColors(tag, instinctColors);
        readPublicSkinRoles(tag, publicSkinRoles);
        inspected.retainAll(roles.keySet());
        if (tag.getBoolean("active")) {
            clientResult.accept(tag.getBoolean("finalRoles") ? Map.copyOf(roles) : Map.of());
        }
        if (world != null && world.isClientSide) {
            for (Player player : world.players()) {
                var data = SRERoleDataPlayerComponent.KEY.getNullable(player);
                if (data != null && data.playerRole != null && data.playerRole != getRole(player)) data.clearRoleDataOnly();
            }
        }
    }

    private static void writeIds(CompoundTag tag, String key, Set<UUID> ids) {
        if (ids.isEmpty()) return;
        ListTag list = new ListTag();
        for (UUID id : ids) list.add(NbtUtils.createUUID(id));
        tag.put(key, list);
    }

    private static void readIds(CompoundTag tag, String key, Set<UUID> ids) {
        for (Tag element : tag.getList(key, Tag.TAG_INT_ARRAY)) {
            if (((net.minecraft.nbt.IntArrayTag) element).size() == 4) ids.add(NbtUtils.loadUUID(element));
        }
    }

    private static void writeInstinctColors(CompoundTag tag, Map<UUID, Integer> colors) {
        if (colors.isEmpty()) return;
        CompoundTag map = new CompoundTag();
        for (Entry<UUID, Integer> entry : colors.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                map.putInt(entry.getKey().toString(), entry.getValue());
            }
        }
        if (!map.isEmpty()) tag.put("instinctColors", map);
    }

    private static void writePublicSkinRoles(CompoundTag tag, Map<UUID, net.minecraft.resources.ResourceLocation> skinRoles) {
        if (skinRoles == null || skinRoles.isEmpty()) return;
        CompoundTag map = new CompoundTag();
        for (Entry<UUID, net.minecraft.resources.ResourceLocation> entry : skinRoles.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                map.putString(entry.getKey().toString(), entry.getValue().toString());
            }
        }
        if (!map.isEmpty()) tag.put("publicSkinRoles", map);
    }

    private static void readPublicSkinRoles(CompoundTag tag, Map<UUID, SRERole> out) {
        if (!tag.contains("publicSkinRoles", Tag.TAG_COMPOUND)) return;
        CompoundTag map = tag.getCompound("publicSkinRoles");
        for (String key : map.getAllKeys()) {
            if (!map.contains(key, Tag.TAG_STRING)) continue;
            UUID playerUid;
            try {
                playerUid = UUID.fromString(key);
            } catch (IllegalArgumentException ignored) {
                continue;
            }
            net.minecraft.resources.ResourceLocation rl = net.minecraft.resources.ResourceLocation.tryParse(map.getString(key));
            SRERole role = rl == null ? null : TMMRoles.ROLES.get(rl);
            if (role != null) out.put(playerUid, role);
        }
    }

    private static void readInstinctColors(CompoundTag tag, Map<UUID, Integer> out) {
        if (!tag.contains("instinctColors", Tag.TAG_COMPOUND)) return;
        CompoundTag map = tag.getCompound("instinctColors");
        for (String key : map.getAllKeys()) {
            if (map.contains(key, Tag.TAG_INT)) {
                try {
                    out.put(UUID.fromString(key), map.getInt(key));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
    }
    public void reloadPathToRole() {
        pathToRole.clear();
        for (var r : TMMRoles.ROLES.entrySet()) {
            var role = r.getValue();
            pathToRole.putIfAbsent(role.identifier().getPath(), role);
        }
    }
    public @Nullable SRERole getRoleFromPath(String path) {
        if (pathToRole.containsKey(path)) {
            return pathToRole.get(path);
        } else {
            reloadPathToRole();
            if (pathToRole.containsKey(path)) { return pathToRole.get(path); }
        }
        var legacy = RoleCatalogBridgeSpi.legacyRoleId(path);
        return legacy == null ? null : TMMRoles.ROLES.get(legacy);
    }
    public boolean canSeeKillerTeammate(Player player) {
        SRERole role = getRole(player);
        return role != null && role.canSeeTeammateKillerRole();
    }
    public boolean isKillerTeamRole(SRERole role) {
        return role != null && role.isKillerTeam();
    }
    public boolean isKillerTeam(Player player) {
        return player != null && isKillerTeamRole(this.getRole(player));
    }
    public static boolean isKillerTeamRoleStatic(SRERole role) {
        return role != null && role.isKillerTeam();
    }
    @Override public void readFromNbt(@NotNull CompoundTag nbtCompound, HolderLookup.Provider wrapperLookup) {
        clearRoleMap(false);
        readRoles(nbtCompound, true);
    }
    private void readRoles(CompoundTag nbtCompound, boolean legacyPaths) {
        if (nbtCompound.contains("roles", CompoundTag.TAG_COMPOUND)) {
            var roleInfoCompund = nbtCompound.getCompound("roles");
            Set<String> keys = roleInfoCompund.getAllKeys();
            for (var p_name : keys) {
                if (roleInfoCompund.contains(p_name, CompoundTag.TAG_STRING)) {
                    String rolePath = roleInfoCompund.getString(p_name);
                    UUID playerUid = null;
                    try {
                        playerUid = UUID.fromString(p_name);
                    } catch (Exception e) {
                    }
                    if (playerUid == null)
                        continue;
                    SRERole role = null;
                    if (rolePath.indexOf(':') >= 0) {
                        net.minecraft.resources.ResourceLocation rl = net.minecraft.resources.ResourceLocation.tryParse(rolePath);
                        if (rl != null) role = TMMRoles.ROLES.get(rl);
                    }
                    if (role == null && legacyPaths) {
                        int colon = rolePath.indexOf(':');
                        role = getRoleFromPath(colon >= 0 ? rolePath.substring(colon + 1) : rolePath);
                    }
                    if (role != null) { this.roles.putIfAbsent(playerUid, role); }
                }
            }
        }
    }
    @Override public void writeToNbt(@NotNull CompoundTag nbtCompound, HolderLookup.Provider wrapperLookup) {
        writeRoles(nbtCompound, roles);
    }
    private static void writeRoles(CompoundTag nbtCompound, Map<UUID, SRERole> roles) {
        if (roles.isEmpty())
            return;
        var roleInfoCompund = new CompoundTag();
        for (Entry<UUID, SRERole> info : roles.entrySet()) {
            UUID pUuid = info.getKey();
            if (pUuid == null)
                continue;
            String keyName = pUuid.toString();
            SRERole role = info.getValue();
            if (role == null)
                continue;
            String roleId = role.identifier().toString();
            roleInfoCompund.putString(keyName, roleId);
        }
        nbtCompound.put("roles", roleInfoCompund);
    }
    public void syncWith(ServerPlayer player) { KEY.syncWith(player, this.world.asComponentProvider()); }
}
