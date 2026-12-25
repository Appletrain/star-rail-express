// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.dio;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.AllowPlayerDeath;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector3f;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class DIOPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    @Override public Player getPlayer() { return player; }
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<DIOPlayerComponent> KEY = ModComponents.DIO;
    public static final int TIME_STOP_DURATION = 200;
    public static final int TIME_STOP_COOLDOWN = 300;
    public static final int[] TIME_STOP_UNLOCK_THRESHOLDS = { 1, 4, 7, 10, 13, 16, 19, 22, 25, 28, 31, 34, 37, 40, 43,
            46, 49, 52, 55, 58, 61, 64, 67, 70, 73, 76, 79, 82, 85, 88, 91, 94, 97, 100, 103, 106, 109, 112, 115, 118,
            121, 124, 127, 130, 133, 136, 139, 142, 145, 148, 151, 154, 157 };
    public static final int FINAL_CARNIVAL_THRESHOLD = 8;
    public static final int TEMP_LIFE_BASE_DURATION = 600;
    public static final float DAMAGE_IMMUNITY_CHANCE = 0.5f;
    public static final float SPEED_BONUS_FINAL = 0.3f;
    public static final float SPEED_BONUS_FEED = 0.4f;
    public static final int SPEED_BONUS_FEED_DURATION = 100;
    public static final int MONEY_PER_FEED = 30;
    public static final int MAX_TIME_STOP_CHARGES = 5;
    private final Player player;
    public int totalFeedCount = 0;
    public int timeStopCharges = 0;
    public int timeStopCooldown = 0;
    public boolean isFinalCarnivalUnlocked = false;
    public boolean isFinalCarnivalActive = false;
    public int tempLifeRemaining = 0;
    public boolean isFeeding = false;
    public int feedingRemaining = 0;
    public DIOPlayerComponent(Player player) { this.player = player; }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    @Override public void init() {
        this.totalFeedCount = 0;
        this.timeStopCharges = 0;
        this.timeStopCooldown = 0;
        this.isFinalCarnivalUnlocked = false;
        this.isFinalCarnivalActive = false;
        this.tempLifeRemaining = 0;
        this.isFeeding = false;
        this.feedingRemaining = 0;
        this.tickCounter = 0;
        this.player.setSwimming(false);
        this.sync();
    }
    @Override public void clear() {
        this.totalFeedCount = 0;
        this.timeStopCharges = 0;
        this.timeStopCooldown = 0;
        this.isFinalCarnivalUnlocked = false;
        this.isFinalCarnivalActive = false;
        this.tempLifeRemaining = 0;
        this.isFeeding = false;
        this.feedingRemaining = 0;
        this.tickCounter = 0;
        this.player.setSwimming(false);
        this.sync();
    }
    public void clearAll() { clear(); }
    public boolean canUseTimeStop() { return timeStopCharges > 0 && timeStopCooldown <= 0; }
    public int getTimeStopCharges() { return timeStopCharges; }
    public int getTotalFeedCount() { return totalFeedCount; }
    public boolean hasFinalCarnival() { return isFinalCarnivalUnlocked; }
    static {
        AllowPlayerDeath.EVENT.register((player, resourceLocation) -> {
            if (SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.DIO)) {
                DIOPlayerComponent dio = KEY.getNullable(player);
                if (dio == null)
                    return true;
                if (dio.isFinalCarnivalActive) { return true; }
                if (!dio.isFinalCarnivalActive && dio.hasFinalCarnival()) {
                    dio.activateFinalCarnival();
                    return false;
                }
            }
            return true;
        });
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (victim == null || victim.level().isClientSide())
                return;
            DIOPlayerComponent dio = KEY.getNullable(victim);
            if (dio != null && (dio.isFeeding || victim.isSwimming())) {
                dio.isFeeding = false;
                dio.feedingRemaining = 0;
                victim.setSwimming(false);
                dio.sync();
            } else if (SREGameWorldComponent.KEY.get(victim.level()).isRole(victim, ModRoles.DIO)) {
                victim.setSwimming(false);
            }
        });
    }
    public boolean tryActivateTimeStop() {
        if (!(player instanceof ServerPlayer serverPlayer))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(serverPlayer, ModRoles.DIO)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer))
            return false;
        if (timeStopCooldown > 0 || player.getCooldowns().isOnCooldown(Items.CLOCK)) {
            player.displayClientMessage(Component.translatable("tip.noellesroles.cooldown", timeStopCooldown / 20)
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (player.hasEffect(ModEffects.TIME_STOP))
            return false;
        if (!canUseTimeStop()) {
            player.displayClientMessage(Component.translatable("message.noellesroles.dio.no_charges", timeStopCooldown / 20)
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        boolean started = TimeStopEffect.tryTriggerStart(serverPlayer, TIME_STOP_DURATION,
                Component.translatable("message.noellesroles.time_stop.the_world").withStyle(ChatFormatting.GOLD,
                        ChatFormatting.BOLD));
        if (!started)
            return false;
        this.timeStopCharges--;
        this.timeStopCooldown = TIME_STOP_COOLDOWN;
        Level world = player.level();
        world.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1.0f, 1.0f);
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.dio.time_stop_activate")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
        this.sync();
        return true;
    }
    public boolean feedOnCorpse(Entity corpse) {
        if (corpse == null || !(corpse instanceof PlayerBodyEntity) || corpse.isRemoved()
                || org.agmas.noellesroles.content.entity.DoomedSinnerBodyEntity.isDoomedSinnerBody(corpse))
            return false;
        if (!(player instanceof ServerPlayer serverPlayer))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(serverPlayer, ModRoles.DIO)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer))
            return false;
        if (this.isFeeding)
            return false;
        double dist = player.distanceTo(corpse);
        if (dist > 3.0)
            return false;
        PlayerBodyEntityComponent bodyDeathReasonComponent = PlayerBodyEntityComponent.KEY.get(corpse);
        if (bodyDeathReasonComponent.vultured)
            return false;
        bodyDeathReasonComponent.vultured = true;
        bodyDeathReasonComponent.sync();
        this.isFeeding = true;
        this.feedingRemaining = 60;
        Level world = player.level();
        world.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 1.0f, 0.8f);
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.dio.feeding_start")
                        .withStyle(ChatFormatting.RED), true);
        this.sync();
        return true;
    }
    private void completeFeeding() {
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        this.totalFeedCount++;
        for (int threshold : TIME_STOP_UNLOCK_THRESHOLDS) {
            if (totalFeedCount == threshold && timeStopCharges < MAX_TIME_STOP_CHARGES) {
                this.timeStopCharges++;
                serverPlayer.displayClientMessage(
                        Component.translatable("message.noellesroles.dio.time_stop_unlocked", threshold)
                                .withStyle(ChatFormatting.GOLD), false);
            }
        }
        if (totalFeedCount == FINAL_CARNIVAL_THRESHOLD) {
            this.isFinalCarnivalUnlocked = true;
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.dio.final_carnival_unlocked")
                            .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), false);
        }
        SREPlayerShopComponent.KEY.get(player).award(MONEY_PER_FEED, LedgerCategory.MODIFIER_EFFECT);
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, SPEED_BONUS_FEED_DURATION, 1, false, false, true));
        Level world = player.level();
        world.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 1.0f, 1.0f);
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.dio.feed_complete", MONEY_PER_FEED)
                        .withStyle(ChatFormatting.GREEN), true);
        this.isFeeding = false;
        this.feedingRemaining = 0;
        this.player.setSwimming(false);
        this.sync();
    }
    public void activateFinalCarnival() {
        if (!isFinalCarnivalUnlocked || isFinalCarnivalActive)
            return;
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        this.isFeeding = false;
        this.feedingRemaining = 0;
        this.player.setSwimming(false);
        this.isFinalCarnivalActive = true;
        this.tempLifeRemaining = TEMP_LIFE_BASE_DURATION;
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 5, 1, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 20 * 5, 1, false, false, true));
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.dio.final_carnival_activate")
                        .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), true);
        serverPlayer.serverLevel().sendParticles(new DustParticleOptions(new Vector3f(1, 0, 0), 1f), player.getX(), player.getY(),
                player.getZ(), 1, 0.0, 0.0, 0.0, 0.05
        );
        this.sync();
    }
    public void extendTempLife() {
        if (!isFinalCarnivalActive)
            return;
        this.tempLifeRemaining += TEMP_LIFE_BASE_DURATION;
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 5, 1, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 20 * 5, 2, false, false, true));
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.dio.temp_life_extended")
                            .withStyle(ChatFormatting.GREEN), true);
        }
        this.sync();
    }
    public void cancelFinalCarnival() {
        if (!isFinalCarnivalActive)
            return;
        this.isFinalCarnivalActive = false;
        this.tempLifeRemaining = 0;
        player.removeEffect(MobEffects.REGENERATION);
        player.removeEffect(MobEffects.MOVEMENT_SPEED);
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.dio.final_carnival_ended")
                            .withStyle(ChatFormatting.RED), true);
        }
        this.clear();
        GameUtils.killPlayer(player, true, null, Noellesroles.id("dio_final_carnival_cancel"));
    }
    public void sync() { ModComponents.DIO.sync(this.player); }
    private int tickCounter = 0;
    @Override public void serverTick() {
        if (getPlayer() == null)
            return;
        Level level = getPlayer().level();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(level);
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.DIO)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            if (this.isFeeding || this.feedingRemaining > 0) {
                this.isFeeding = false;
                this.feedingRemaining = 0;
                this.player.setSwimming(false);
                this.sync();
            }
            return;
        }
        if (TimeStopEffect.isPlayerFrozen(player)) {
            return;
        }
        if (level.canSeeSky(getPlayer().blockPosition())) {
            if (level.isDay() && level.getGameTime() % 20 == 0) {
                if (getPlayer().getRemainingFireTicks() <= 0) { getPlayer().setRemainingFireTicks(30); }
            }
        }
        tickCounter++;
        if (timeStopCooldown > 0) {
            timeStopCooldown--;
            if (timeStopCooldown % 200 == 0) {
                tickCounter = 0;
                sync();
            }
        } else {
            if (tickCounter % 200 == 0) { sync(); }
        }
        if (isFeeding) {
            if (feedingRemaining > 0) {
                player.setSwimming(true);
                feedingRemaining--;
                if (feedingRemaining % 10 == 0) {
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 15, 255, false, false, false));
                }
                if (feedingRemaining == 0) { completeFeeding(); }
            } else {
                isFeeding = false;
                player.setSwimming(false);
                sync();
            }
        }
        if (isFinalCarnivalActive) {
            if (tempLifeRemaining > 0) {
                if (tempLifeRemaining % 60 == 0) {
                    player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 5, 1, false, false, true));
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 20 * 5, 2, false, false, true));
                }
                tempLifeRemaining--;
                if (tempLifeRemaining == 0) { cancelFinalCarnival(); }
            }
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("totalFeedCount", this.totalFeedCount);
        tag.putInt("timeStopCharges", this.timeStopCharges);
        tag.putInt("timeStopCooldown", this.timeStopCooldown);
        tag.putBoolean("isFinalCarnivalUnlocked", this.isFinalCarnivalUnlocked);
        tag.putBoolean("isFinalCarnivalActive", this.isFinalCarnivalActive);
        tag.putInt("tempLifeRemaining", this.tempLifeRemaining);
        tag.putBoolean("isFeeding", this.isFeeding);
        tag.putInt("feedingRemaining", this.feedingRemaining);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.totalFeedCount = tag.contains("totalFeedCount") ? tag.getInt("totalFeedCount") : 0;
        this.timeStopCharges = tag.contains("timeStopCharges") ? tag.getInt("timeStopCharges") : 0;
        this.timeStopCooldown = tag.contains("timeStopCooldown") ? tag.getInt("timeStopCooldown") : 0;
        this.isFinalCarnivalUnlocked = tag.contains("isFinalCarnivalUnlocked") && tag.getBoolean("isFinalCarnivalUnlocked");
        this.isFinalCarnivalActive = tag.contains("isFinalCarnivalActive") && tag.getBoolean("isFinalCarnivalActive");
        this.tempLifeRemaining = tag.contains("tempLifeRemaining") ? tag.getInt("tempLifeRemaining") : 0;
        this.isFeeding = tag.contains("isFeeding") && tag.getBoolean("isFeeding");
        this.feedingRemaining = tag.contains("feedingRemaining") ? tag.getInt("feedingRemaining") : 0;
    }
    @Override public void clientTick() {
        if (this.timeStopCooldown > 1) { this.timeStopCooldown--; }
        if (this.feedingRemaining > 1) { this.feedingRemaining--; }
        if (this.tempLifeRemaining > 1) { this.tempLifeRemaining--; }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
