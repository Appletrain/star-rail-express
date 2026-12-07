// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.cca;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.util.CollisionRuntimeCache;
import io.wifi.starrailexpress.util.SRETrackedMaps;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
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
    private final HashMap<UUID, SRERole> roles = new SRETrackedMaps.TrackedRoleMap<>();
    public SRERoleWorldComponent(Level world) { this.world = world; }
    public void addRole(Player player, SRERole role) {
        if (player == null) { return; }
        this.addRole(player.getUUID(), role);
    }
    public void addRole(UUID player, SRERole role, boolean sync) {
        if (player == null) { return; }
        this.roles.put(player, role);
        if (sync)
            this.sync();
    }
    public void addRole(UUID player, SRERole role) { this.addRole(player, role, true); }
    public void removeRole(Player player) { this.removeRole(player.getUUID()); }
    public void removeRole(UUID player) { this.removeRole(player, true); }
    public void removeRole(UUID player, boolean sync) {
        if (player == null) return;
        roles.remove(player);
        if (sync)
            this.sync();
    }
    public void resetRole(SRERole role) { this.resetRole(role, true); }
    public void resetRole(SRERole role, boolean sync) {
        if (roles.entrySet().removeIf(entry -> entry.getValue() == role)) {
            CollisionRuntimeCache.bumpEpoch();
        }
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
    public HashMap<UUID, SRERole> getRoles() { return roles; }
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
        this.roles.clear();
        if (sync)
            this.sync();
    }
    public void clearRoleMap() {
        this.roles.clear();
        this.sync();
    }
    @Override public boolean shouldSyncWith(ServerPlayer sp) { return true; }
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
        return null;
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
        this.roles.clear();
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
                    if (role == null) {
                        int colon = rolePath.indexOf(':');
                        role = getRoleFromPath(colon >= 0 ? rolePath.substring(colon + 1) : rolePath);
                    }
                    if (role != null) { this.roles.putIfAbsent(playerUid, role); }
                }
            }
        }
    }
    @Override public void writeToNbt(@NotNull CompoundTag nbtCompound, HolderLookup.Provider wrapperLookup) {
        if (this.roles.isEmpty())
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
