// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.athlete;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class AthletePlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<AthletePlayerComponent> KEY = ModComponents.ATHLETE;
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return player == this.player; }
    public static final int ABILITY_COOLDOWN = 2400;
    public static final int SPEED_DURATION = 400;
    public static final int SPEED_AMPLIFIER = 4;
    private final Player player;
    public int cooldown = 0;
    public int speedTicks = 0;
    public boolean isSprinting = false;
    public AthletePlayerComponent(Player player) { this.player = player; }
    @Override public void init() {
        this.cooldown = 1200;
        this.speedTicks = 0;
        this.isSprinting = false;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public boolean canUseAbility() { return cooldown <= 0 && !isSprinting; }
    public boolean useAbility() {
        if (!(player instanceof ServerPlayer serverPlayer) || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return false;
        }
        if (!canUseAbility()) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(serverPlayer, ModRoles.ATHLETE)) {
            return false;
        }
        serverPlayer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, SPEED_DURATION, SPEED_AMPLIFIER, true, false, false
        ));
        this.isSprinting = true;
        this.speedTicks = SPEED_DURATION;
        this.cooldown = ABILITY_COOLDOWN;
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.athlete.ability_activated"), true);
        this.sync();
        return true;
    }
    public float getCooldownSeconds() { return cooldown / 20.0f; }
    public float getSpeedSeconds() { return speedTicks / 20.0f; }
    public void sync() { ModComponents.ATHLETE.sync(this.player); }
    @Override public void serverTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning()
                || !gameWorld.isRole(player, ModRoles.ATHLETE)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            if (this.isSprinting || this.speedTicks > 0) {
                this.isSprinting = false;
                this.speedTicks = 0;
                this.sync();
            }
            return;
        }
        if (this.cooldown > 0) {
            this.cooldown--;
            if (this.cooldown % 200 == 0 || this.cooldown == 0) { this.sync(); }
        }
        if (this.speedTicks > 0) {
            this.speedTicks--;
            if (this.speedTicks <= 0) {
                this.isSprinting = false;
                if (player instanceof ServerPlayer serverPlayer) {
                    serverPlayer.displayClientMessage(
                            Component.translatable("message.noellesroles.athlete.ability_ended"), true);
                }
                this.sync();
            }
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("cooldown", this.cooldown);
        tag.putInt("speedTicks", this.speedTicks);
        tag.putBoolean("isSprinting", this.isSprinting);
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.cooldown = tag.contains("cooldown") ? tag.getInt("cooldown") : 0;
        this.speedTicks = tag.contains("speedTicks") ? tag.getInt("speedTicks") : 0;
        this.isSprinting = tag.contains("isSprinting") && tag.getBoolean("isSprinting");
    }
    @Override public void clientTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning()
                || !gameWorld.isRole(player, ModRoles.ATHLETE)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return;
        }
        if (this.cooldown > 1) { this.cooldown--; }
        if (this.speedTicks > 1) { this.speedTicks--; }
    }
}
