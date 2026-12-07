// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.monitor;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.UUID;
public class MonitorPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<MonitorPlayerComponent> KEY = ModComponents.MONITOR;
    private final Player player;
    public UUID markedTarget = null;
    public int cooldown = 0;
    public static final int COOLDOWN_TICKS = 60 * 20;
    public MonitorPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    public boolean markTarget(UUID target) {
        if (!(player instanceof ServerPlayer serverPlayer) || target == null) return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isSkillAvailable
                || !gameWorld.isRole(serverPlayer, ModRoles.MONITOR)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)
                || !canUseAbility()) {
            return false;
        }
        if (target.equals(serverPlayer.getUUID())) {
            return false;
        }
        Player targetPlayer = serverPlayer.server != null
                ? serverPlayer.server.getPlayerList().getPlayer(target)
                : serverPlayer.level().getPlayerByUUID(target);
        if (targetPlayer == null || targetPlayer.level() != serverPlayer.level()
                || !GameUtils.isPlayerAliveAndSurvival(targetPlayer)) {
            return false;
        }
        if (!io.wifi.starrailexpress.event.AllowPlayerMarked.EVENT.invoker().allowMarked(serverPlayer, targetPlayer)) {
            return false;
        }
        ConfigWorldComponent.onPlayerUsedSkill(serverPlayer);
        this.markedTarget = target;
        this.cooldown = COOLDOWN_TICKS;
        this.sync();
        return true;
    }
    public boolean canUseAbility() { return cooldown <= 0; }
    public UUID getMarkedTarget() { return markedTarget; }
    @Override public void init() {
        this.markedTarget = null;
        this.cooldown = 0;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public float getCooldownSeconds() { return cooldown / 20.0f; }
    @Override public void serverTick() {
        if (this.player == null || this.player.level() == null || this.player.level().isClientSide()) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(this.player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(this.player, ModRoles.MONITOR)) {
            if (this.markedTarget != null || this.cooldown > 0) {
                this.init();
            }
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(this.player)) {
            if (this.markedTarget != null || this.cooldown > 0) {
                this.markedTarget = null;
                this.cooldown = 0;
                this.sync();
            }
            return;
        }
        if (this.cooldown > 0) {
            this.cooldown--;
            if (this.cooldown % 20 == 0 || this.cooldown == 0) { this.sync(); }
        }
        if (this.markedTarget != null) {
            Player targetPlayer = this.player.getServer() != null
                    ? this.player.getServer().getPlayerList().getPlayer(this.markedTarget)
                    : this.player.level().getPlayerByUUID(this.markedTarget);
            if (targetPlayer == null || targetPlayer.level() != this.player.level()
                    || !GameUtils.isPlayerAliveAndSurvival(targetPlayer)) {
                this.markedTarget = null;
                Component targetPlayerName = Component.translatable("gui.noellesroles.monitor.unknown");
                if (targetPlayer != null) { targetPlayerName = targetPlayer.getName(); }
                this.player.displayClientMessage(Component.translatable("gui.noellesroles.monitor.target_died",
                                        Component.literal("").append(targetPlayerName).withStyle(ChatFormatting.GOLD))
                                .withStyle(ChatFormatting.RED), true);
                this.sync();
            }
        }
    }
    @Override public void clientTick() {
        if (this.cooldown > 1) {
            this.cooldown--;
        }
    }
    public void sync() {
        if (player != null && !player.level().isClientSide()) { KEY.sync(this.player); }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (this.markedTarget != null) { tag.putUUID("markedTarget", this.markedTarget); }
        tag.putInt("cooldown", this.cooldown);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.markedTarget = tag.contains("markedTarget") ? tag.getUUID("markedTarget") : null;
        this.cooldown = tag.contains("cooldown") ? tag.getInt("cooldown") : 0;
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
