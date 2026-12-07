// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.detective;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.screen.DetectiveInspectScreenHandler;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class AgentPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    @Override public Player getPlayer() { return player; }
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<AgentPlayerComponent> KEY = ModComponents.AGENT;
    public static final int INSPECT_COOLDOWN = 60 * 20;
    public static final int INSPECT_COST = 150;
    private final Player player;
    public int conspiratorInstinctTime = 0;
    public int cooldown = 0;
    private ServerPlayer inspectingTarget = null;
    private double lastTargetX = 0;
    private double lastTargetY = 0;
    private double lastTargetZ = 0;
    public void triggerConspiratorInstinct(int time){
        this.conspiratorInstinctTime = time;
        this.sync();
    }
    public AgentPlayerComponent(Player player) { this.player = player; }
    @Override public void init() {
        this.cooldown = 0;
        this.conspiratorInstinctTime = 0;
        this.closeInspectScreen();
        this.sync();
    }
    @Override public void clear() { this.init(); }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return player == this.player; }
    public void startInspecting(ServerPlayer target) {
        this.inspectingTarget = target;
        this.lastTargetX = target.getX();
        this.lastTargetY = target.getY();
        this.lastTargetZ = target.getZ();
    }
    public void stopInspecting() { this.inspectingTarget = null; }
    public ServerPlayer getInspectingTarget() { return this.inspectingTarget; }
    public boolean isInspecting() { return this.inspectingTarget != null; }
    public void setCooldown(int ticks) {
        this.cooldown = ticks;
        this.sync();
    }
    public boolean canUseAbility() { return cooldown <= 0; }
    public float getCooldownSeconds() { return cooldown / 20.0f; }
    public void sync() { ModComponents.AGENT.sync(this.player); }
    @Override public void serverTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(this.player.level());
        if (gameWorld == null || !gameWorld.isRunning()
                || !gameWorld.isRole(this.player, ModRoles.AGENT)
                || !GameUtils.isPlayerAliveAndSurvival(this.player)) {
            if (this.inspectingTarget != null
                    || (this.player instanceof ServerPlayer serverPlayer
                    && serverPlayer.containerMenu instanceof DetectiveInspectScreenHandler)) {
                this.closeInspectScreen();
            }
            return;
        }
        if (this.conspiratorInstinctTime > 0) {
            this.conspiratorInstinctTime--;
            if (this.conspiratorInstinctTime % 60 == 0 || this.conspiratorInstinctTime == 0) { this.sync(); }
        }
        if (this.cooldown > 0) {
            this.cooldown--;
            if (this.cooldown % 60 == 0 || this.cooldown == 0) { this.sync(); }
        }
        if (this.inspectingTarget != null) {
            if (this.inspectingTarget.hasDisconnected()
                    || this.inspectingTarget.isDeadOrDying()
                    || !GameUtils.isPlayerAliveAndSurvival(this.inspectingTarget)
                    || this.inspectingTarget.level() != this.player.level()) {
                this.closeInspectScreen();
                return;
            }
            if (this.player instanceof ServerPlayer serverPlayer
                    && !(serverPlayer.containerMenu instanceof DetectiveInspectScreenHandler)) {
                this.stopInspecting();
                return;
            }
            double dx = Math.abs(this.inspectingTarget.getX() - this.lastTargetX);
            double dy = Math.abs(this.inspectingTarget.getY() - this.lastTargetY);
            double dz = Math.abs(this.inspectingTarget.getZ() - this.lastTargetZ);
            if (dx > 0.5 || dy > 0.5 || dz > 0.5) { this.closeInspectScreen(); }
        }
    }
    private void closeInspectScreen() {
        if (this.player instanceof ServerPlayer serverPlayer
                && serverPlayer.containerMenu instanceof DetectiveInspectScreenHandler) {
            serverPlayer.closeContainer();
        }
        this.stopInspecting();
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("cooldown", this.cooldown);
        tag.putInt("conspiratorInstinctTime", this.conspiratorInstinctTime);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.cooldown = tag.contains("cooldown") ? tag.getInt("cooldown") : 0;
        this.conspiratorInstinctTime = tag.contains("conspiratorInstinctTime") ? tag.getInt("conspiratorInstinctTime")
                : 0;
    }
    @Override public void clientTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(this.player.level());
        if (gameWorld == null || !gameWorld.isRunning()
                || !gameWorld.isRole(this.player, ModRoles.AGENT)
                || !GameUtils.isPlayerAliveAndSurvival(this.player)) {
            return;
        }
        if (this.conspiratorInstinctTime > 1) { this.conspiratorInstinctTime--; }
        if (this.cooldown > 1) { this.cooldown--; }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
