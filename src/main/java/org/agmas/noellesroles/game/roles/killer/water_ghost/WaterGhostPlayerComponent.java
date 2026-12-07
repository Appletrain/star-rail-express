// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.water_ghost;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.concurrent.atomic.AtomicBoolean;
public class WaterGhostPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<WaterGhostPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "water_ghost"), WaterGhostPlayerComponent.class, WaterGhostPlayerComponent::new);
    private static final AtomicBoolean EVENTS_REGISTERED = new AtomicBoolean(false);
    static { registerEvents(); }
    public static void registerEvents() {
        if (!EVENTS_REGISTERED.compareAndSet(false, true)) { return; }
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            WaterGhostPlayerComponent comp = KEY.getNullable(victim);
            if (comp != null) { comp.cleanupOnExit(); }
        });
        ModdedRoleRemoved.EVENT.register((player, role) -> {
            if (RoleUtils.compareRole(role, ModRoles.WATER_GHOST)) {
                WaterGhostPlayerComponent comp = KEY.getNullable(player);
                if (comp != null) { comp.cleanupOnExit(); }
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            WaterGhostPlayerComponent comp = KEY.getNullable(handler.getPlayer());
            if (comp != null) { comp.cleanupOnExit(); }
        });
    }
    public static final int RAIN_DURATION = 20 * 20;
    public static final int RAIN_COOLDOWN = 60 * 20;
    public static final int SKILL_COOLDOWN = 40 * 20;
    public static final int SKILL_DURATION = 10 * 20;
    public static final int DRY_DEATH_TIME = 35 * 20;
    private final Player player;
    private int skillCooldown = 0;
    private int skillDuration = 0;
    private int rainDuration = 0;
    private int rainCooldown = 0;
    private int outOfWaterTimer = 0;
    public WaterGhostPlayerComponent(Player player) { this.player = player; }
    public Player getPlayer() { return player; }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.skillCooldown = tag.getInt("SkillCooldown");
        this.skillDuration = tag.getInt("SkillDuration");
        this.rainDuration = tag.getInt("RainDuration");
        this.outOfWaterTimer = tag.getInt("OutOfWaterTimer");
    }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("SkillCooldown", this.skillCooldown);
        tag.putInt("SkillDuration", this.skillDuration);
        tag.putInt("RainDuration", this.rainDuration);
        tag.putInt("OutOfWaterTimer", this.outOfWaterTimer);
    }
    @Override public void init() {
        cleanupActiveWeatherAndEffects();
        this.skillCooldown = 0;
        this.skillDuration = 0;
        this.rainDuration = 0;
        this.rainCooldown = 0;
        this.outOfWaterTimer = 0;
        sync();
    }
    @Override public void clear() { this.init(); }
    private void cleanupActiveWeatherAndEffects() {
        if (this.rainDuration > 0 && player.level() instanceof ServerLevel serverLevel) {
            serverLevel.setWeatherParameters(6000, 0, false, false);
        }
        if (!player.level().isClientSide() && player.hasEffect(MobEffects.DOLPHINS_GRACE)) {
            player.removeEffect(MobEffects.DOLPHINS_GRACE);
        }
    }
    public void cleanupOnExit() {
        boolean hadState = this.skillDuration > 0 || this.rainDuration > 0 || this.outOfWaterTimer > 0
                || (!player.level().isClientSide() && player.hasEffect(MobEffects.DOLPHINS_GRACE));
        cleanupActiveWeatherAndEffects();
        this.skillDuration = 0;
        this.rainDuration = 0;
        this.outOfWaterTimer = 0;
        if (hadState) { sync(); }
    }
    @Override public void serverTick() {
        if (!(player.level() instanceof ServerLevel serverLevel))
            return;
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorldComponent == null || !gameWorldComponent.isRunning()
                || !gameWorldComponent.isRole(player, ModRoles.WATER_GHOST)
                || !(player instanceof ServerPlayer serverPlayer)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            cleanupOnExit();
            return;
        }
        boolean shouldSync = false;
        if (skillCooldown > 0) {
            skillCooldown--;
            if (skillCooldown == 0 || skillCooldown % 200 == 0) { shouldSync = true; }
        }
        if (skillDuration > 0) {
            skillDuration--;
            if (skillDuration == 0) {
                player.removeEffect(MobEffects.DOLPHINS_GRACE);
                serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.water_ghost.skill_end")
                                .withStyle(ChatFormatting.AQUA), true);
                shouldSync = true;
            }
        }
        if (rainDuration > 0) {
            rainDuration--;
            if (rainDuration == 0) {
                serverLevel.setWeatherParameters(6000, 0, false, false);
                serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.water_ghost.rain_end")
                                .withStyle(ChatFormatting.BLUE), true);
                shouldSync = true;
            }
        }
        if (rainCooldown > 0) {
            rainCooldown--;
            if (rainCooldown == 0 || rainCooldown % 200 == 0) { shouldSync = true; }
        }
        boolean isInWater = isInWater();
        if (isInWater) {
            if (outOfWaterTimer > 0) {
                outOfWaterTimer = 0;
                shouldSync = true;
            }
        } else {
            if (!serverPlayer.hasEffect(ModEffects.SAFE_TIME)) {
                outOfWaterTimer++;
                if (outOfWaterTimer == 30 * 20) {
                    serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.water_ghost.warning_30s")
                                    .withStyle(ChatFormatting.YELLOW), true);
                    shouldSync = true;
                }
                if (outOfWaterTimer == DRY_DEATH_TIME
                        || (outOfWaterTimer > DRY_DEATH_TIME && (outOfWaterTimer - DRY_DEATH_TIME) % 20 == 0)) {
                    GameUtils.killPlayer(serverPlayer, true, null, GameConstants.DeathReasons.DRY_DEATH);
                    if (!GameUtils.isPlayerAliveAndSurvival(serverPlayer)) { return; }
                }
                if (outOfWaterTimer % 200 == 0) { shouldSync = true; }
            }
        }
        if (shouldSync) { sync(); }
    }
    public void useSkill() {
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gw == null || !gw.isRunning() || !gw.isRole(serverPlayer, ModRoles.WATER_GHOST)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return;
        }
        if (skillCooldown > 0) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.water_ghost.cooldown",
                            (skillCooldown + 19) / 20).withStyle(ChatFormatting.RED), true);
            return;
        }
        ConfigWorldComponent.onPlayerUsedSkill(serverPlayer);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.DOLPHIN_PLAY, SoundSource.PLAYERS, 1.0F, 1.0F);
        player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, SKILL_DURATION, 0, true, true));
        skillCooldown = SKILL_COOLDOWN;
        skillDuration = SKILL_DURATION;
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.water_ghost.skill_used")
                        .withStyle(ChatFormatting.AQUA), true);
        sync();
    }
    public boolean buyRain() {
        if (!(player instanceof ServerPlayer serverPlayer))
            return false;
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gw == null || !gw.isRunning() || !gw.isRole(serverPlayer, ModRoles.WATER_GHOST)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return false;
        }
        if (rainCooldown > 0 || this.player.getCooldowns().isOnCooldown(Items.WATER_BUCKET)) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.water_ghost.rain_cooldown",
                                    Math.max(1, (rainCooldown + 19) / 20))
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        ServerLevel serverLevel = serverPlayer.serverLevel();
        serverLevel.setWeatherParameters(0, RAIN_DURATION, true, false);
        rainDuration = RAIN_DURATION;
        rainCooldown = RAIN_COOLDOWN;
        player.getCooldowns().addCooldown(Items.WATER_BUCKET, RAIN_COOLDOWN);
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.water_ghost.rain_purchased")
                        .withStyle(ChatFormatting.BLUE), true);
        sync();
        return true;
    }
    public int getSkillCooldownRemaining() { return (skillCooldown + 19) / 20; }
    public int getSkillDurationRemaining() { return (skillDuration + 19) / 20; }
    public int getDryDeathRemaining() { return Math.max(0, DRY_DEATH_TIME / 20 - (outOfWaterTimer + 19) / 20); }
    private void sync() {
        if (!player.level().isClientSide) { KEY.sync(player); }
    }
    @Override public void clientTick() {
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorldComponent == null || !gameWorldComponent.isRunning()
                || !gameWorldComponent.isRole(player, ModRoles.WATER_GHOST)) {
            skillCooldown = 0;
            skillDuration = 0;
            rainDuration = 0;
            outOfWaterTimer = 0;
            return;
        }
        if (skillCooldown > 0) { skillCooldown--; }
        if (skillDuration > 0) { skillDuration--; }
        boolean isInWater = isInWater();
        if (isInWater) {
            if (outOfWaterTimer > 0) { outOfWaterTimer = 0; }
        } else if (!player.hasEffect(ModEffects.SAFE_TIME) && GameUtils.isPlayerAliveAndSurvival(player)) {
            if (outOfWaterTimer < DRY_DEATH_TIME) { outOfWaterTimer++; }
        }
    }
    private boolean isInWater() {
        return player.isInWater() || player.isUnderWater()
                || (player.level().isRaining() && player.level().canSeeSky(player.blockPosition()));
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
