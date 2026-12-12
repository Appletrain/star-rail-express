// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.adventurer;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.data.WaypointVisibilityManager;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.network.packet.SyncWaypointVisibilityPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
public final class AdventurerPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<AdventurerPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(Noellesroles.id("adventurer"), AdventurerPlayerComponent.class, AdventurerPlayerComponent::new);
    private static final int MESSAGE_COOLDOWN_TICKS = 70;
    private static final int WAYPOINT_COOLDOWN_TICKS = 120 * 20;
    private static final int WAYPOINT_DURATION_TICKS = 180 * 20;
    public static final Set<ResourceLocation> ENVIRONMENTAL_DEATHS = Set.of(GameConstants.DeathReasons.MANHOLE_SUFFOCATION,
            GameConstants.DeathReasons.STALACTITE_IMPALE, GameConstants.DeathReasons.FLAMETHROWER_BURNED,
            GameConstants.DeathReasons.BOULDER_CRUSH, GameConstants.DeathReasons.INCINERATOR_PUSHED,
            GameConstants.DeathReasons.FROZEN, GameConstants.DeathReasons.THIRST, GameConstants.DeathReasons.STARVED,
            GameConstants.DeathReasons.DROWNED, GameConstants.DeathReasons.SELF_LOST, GameConstants.DeathReasons.ANCIENT_BITE);
    public static boolean isEnvironmentalDeath(ResourceLocation deathReason) {
        return ENVIRONMENTAL_DEATHS.contains(deathReason);
    }
    private final Player player;
    public int waypointCooldown;
    public int waypointTimer;
    public final Map<ResourceLocation, Integer> messageCooldowns = new HashMap<>();
    public AdventurerPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer p) { return p == player; }
    public void sync() { KEY.sync(player); }
    @Override public void init() {
        waypointCooldown = 0;
        waypointTimer = 0;
        messageCooldowns.clear();
        sync();
    }
    @Override public void clear() {
        if (waypointTimer > 0) {
            waypointOff(false);
        }
        init();
    }
    @Override public void serverTick() {
        if (!messageCooldowns.isEmpty()) {
            messageCooldowns.replaceAll((k, v) -> Math.max(0, v - 1));
            messageCooldowns.values().removeIf(v -> v <= 0);
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.ADVENTURER)) return;
        boolean dirty = false;
        if (waypointCooldown > 0) {
            waypointCooldown--;
            if (waypointCooldown == 0 || waypointCooldown % 100 == 0) dirty = true;
        }
        if (waypointTimer > 0) {
            waypointTimer--;
            if (waypointTimer == 0) {
                waypointOff(false);
                dirty = true;
            }
        }
        if (dirty) sync();
    }
    @Override public void clientTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.ADVENTURER)) return;
        if (waypointCooldown > 1) waypointCooldown--;
        if (waypointTimer > 1) waypointTimer--;
    }
    public boolean blockEnvironmentalDeath(ResourceLocation deathReason) {
        if (!messageCooldowns.containsKey(deathReason)) {
            messageCooldowns.put(deathReason, MESSAGE_COOLDOWN_TICKS);
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.translatable("message.noellesroles.adventurer.immunity")
                                .withStyle(ChatFormatting.GREEN), true);
            }
        }
        return true;
    }
    public void useWaypointAbility() {
        tryUseWaypointAbility();
    }
    public boolean tryUseWaypointAbility() {
        if (!(player instanceof ServerPlayer sp)) return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning()
                || !gameWorld.isRole(sp, ModRoles.ADVENTURER)
                || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            return false;
        }
        if (waypointCooldown > 0) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.adventurer.waypoint_cooldown",
                            (waypointCooldown + 19) / 20).withStyle(ChatFormatting.RED), true);
            return false;
        }
        waypointCooldown = WAYPOINT_COOLDOWN_TICKS;
        boolean currentlyVisible = WaypointVisibilityManager.get(sp.serverLevel()).getWaypointsVisibility();
        if (!currentlyVisible) {
            setWaypointVisibility(sp, true);
            waypointTimer = WAYPOINT_DURATION_TICKS;
            sp.displayClientMessage(Component.translatable("message.noellesroles.adventurer.waypoint_on")
                            .withStyle(ChatFormatting.GOLD), true);
        } else { waypointOff(true); }
        sync();
        return true;
    }
    private void waypointOff(boolean notify) {
        waypointTimer = 0;
        if (player instanceof ServerPlayer sp) {
            setWaypointVisibility(sp, false);
            if (notify) {
                sp.displayClientMessage(Component.translatable("message.noellesroles.adventurer.waypoint_off")
                                .withStyle(ChatFormatting.GRAY), true);
            }
        }
    }
    private static void setWaypointVisibility(ServerPlayer sp, boolean visible) {
        WaypointVisibilityManager.get(sp.serverLevel()).setWaypointsVisibility(visible);
        for (ServerPlayer target : sp.serverLevel().players()) {
            PacketTracker.sendToClient(target, new SyncWaypointVisibilityPacket(visible));
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider p) {
        tag.putInt("wpCd", waypointCooldown);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider p) {
        waypointCooldown = tag.getInt("wpCd");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider p) {}
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider p) {}
}
