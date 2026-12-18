// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.super_star;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.EnumSet;
public class SuperStarPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    @Override public Player getPlayer() { return player; }
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<SuperStarPlayerComponent> KEY = ModComponents.STAR;
    public static final int GLOW_DURATION = 40;
    public static final int ABILITY_COOLDOWN = 1200;
    public static final double ABILITY_RANGE = 15.0;
    private final Player player;
    public boolean isGlowing = false;
    public int glowTicksRemaining = 0;
    public int abilityCooldown = 0;
    public boolean isActive = false;
    public SuperStarPlayerComponent(Player player) { this.player = player; }
    @Override public void init() {
        this.isGlowing = false;
        this.glowTicksRemaining = 0;
        this.abilityCooldown = 0;
        this.isActive = true;
        this.sync();
    }
    @Override public void clear() { clearAll(); }
    public void clearAll() {
        this.isGlowing = false;
        this.glowTicksRemaining = 0;
        this.abilityCooldown = 0;
        this.isActive = false;
        if (player != null && !player.level().isClientSide()) { player.removeEffect(MobEffects.GLOWING); }
        this.sync();
    }
    public boolean isActiveStar() {
        if (!isActive || player == null || player.level().isClientSide())
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        return gameWorld.isRunning()
                && gameWorld.isRole(player, ModRoles.SUPERSTAR)
                && GameUtils.isPlayerAliveAndSurvival(player);
    }
    public boolean canUseAbility() { return abilityCooldown <= 0 && isActive; }
    public boolean useAbility() {
        if (!canUseAbility()) { return false; }
        if (!(player instanceof ServerPlayer serverPlayer)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (!gameWorld.isRunning() || !gameWorld.isSkillAvailable
                || !gameWorld.isRole(serverPlayer, ModRoles.SUPERSTAR)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return false;
        }
        ServerLevel world = serverPlayer.serverLevel();
        int affectedCount = 0;
        for (Player target : world.players()) {
            if (target.equals(player))
                continue;
            if (!GameUtils.isPlayerAliveAndSurvival(target))
                continue;
            double distance = target.distanceToSqr(player);
            if (distance > ABILITY_RANGE * ABILITY_RANGE)
                continue;
            if (target instanceof ServerPlayer serverTarget) {
                if (serverTarget.connection == null || serverTarget.hasDisconnected()) {
                    continue;
                }
                double dx = player.getX() - target.getX();
                double dy = (player.getY() + player.getEyeHeight(player.getPose()))
                        - (target.getY() + target.getEyeHeight(target.getPose()));
                double dz = player.getZ() - target.getZ();
                double horizontalDistance = Math.sqrt(dx * dx + dz * dz);
                if (horizontalDistance < 1.0e-5 && Math.abs(dy) < 1.0e-5) {
                    continue;
                }
                float yaw = horizontalDistance < 1.0e-5
                        ? serverTarget.getYRot()
                        : (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
                float pitch = (float) -Math.toDegrees(Math.atan2(dy, horizontalDistance));
                serverTarget.connection.teleport(
                        serverTarget.getX(),
                        serverTarget.getY(),
                        serverTarget.getZ(),
                        yaw,
                        pitch,
                        EnumSet.of(RelativeMovement.X, RelativeMovement.Y, RelativeMovement.Z));
                serverTarget.setYHeadRot(yaw);
                serverTarget.displayClientMessage(Component.translatable("message.noellesroles.star.attracted")
                                .withStyle(ChatFormatting.GOLD), true);
                affectedCount++;
            }
        }
        this.abilityCooldown = ABILITY_COOLDOWN;
        world.playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.2F);
        startGlowing();
        int balanceAwardCount = affectedCount * 10;
        if (balanceAwardCount >= 150) { balanceAwardCount = 150; }
        SREPlayerShopComponent.KEY.get(serverPlayer).award(balanceAwardCount, LedgerCategory.MODIFIER_EFFECT);
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.star.ability_used", affectedCount)
                        .withStyle(ChatFormatting.GOLD), true);
        this.sync();
        return true;
    }
    private void startGlowing() {
        if (player == null)
            return;
        this.isGlowing = true;
        this.glowTicksRemaining = GLOW_DURATION;
        player.addEffect(new MobEffectInstance(MobEffects.GLOWING, GLOW_DURATION + 5, 0, false, false, true
        ));
        this.sync();
    }
    private void stopGlowing() {
        this.isGlowing = false;
        this.glowTicksRemaining = 0;
        if (player != null) { player.removeEffect(MobEffects.GLOWING); }
        this.sync();
    }
    public float getCooldownSeconds() { return abilityCooldown / 20.0f; }
    public void sync() {
        if (player != null && !player.level().isClientSide()) { ModComponents.STAR.sync(this.player); }
    }
    @Override public void serverTick() {
        if (player == null || player.level().isClientSide()) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.SUPERSTAR)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            if (this.isGlowing) {
                stopGlowing();
            }
            if (!gameWorld.isRunning() && this.abilityCooldown > 0) {
                this.abilityCooldown = 0;
                this.sync();
            }
            return;
        }
        if (!this.isActive) { return; }
        if (this.abilityCooldown > 0) {
            this.abilityCooldown--;
            if (this.abilityCooldown % 20 == 0 || this.abilityCooldown == 0) { this.sync(); }
        }
        if (this.isGlowing) {
            this.glowTicksRemaining--;
            if (this.glowTicksRemaining <= 0) { stopGlowing(); }
        }
    }
    @Override public void clientTick() {
        if (this.abilityCooldown > 1) {
            this.abilityCooldown--;
        }
        if (this.isGlowing && this.glowTicksRemaining > 1) {
            this.glowTicksRemaining--;
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("isGlowing", this.isGlowing);
        tag.putInt("glowTicksRemaining", this.glowTicksRemaining);
        tag.putInt("abilityCooldown", this.abilityCooldown);
        tag.putBoolean("isActive", this.isActive);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.isGlowing = tag.contains("isGlowing") && tag.getBoolean("isGlowing");
        this.glowTicksRemaining = tag.contains("glowTicksRemaining") ? tag.getInt("glowTicksRemaining") : 0;
        this.abilityCooldown = tag.contains("abilityCooldown") ? tag.getInt("abilityCooldown") : 0;
        this.isActive = tag.contains("isActive") && tag.getBoolean("isActive");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
