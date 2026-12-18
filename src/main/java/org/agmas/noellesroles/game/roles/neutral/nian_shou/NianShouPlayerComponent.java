// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.nian_shou;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMEntities;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class NianShouPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<NianShouPlayerComponent> KEY = ModComponents.NIAN_SHOU;
    private static final int DARKNESS_SPEED_TICKS = 220;
    private static final int DARKNESS_NIGHT_VISION_TICKS = 400;
    private static boolean eventsRegistered = false;
    private static boolean gongXiFaCaiTriggeredThisGame = false;
    private final Player player;
    private int redPacketCount = 0;
    private int tasksCompleted = 0;
    private boolean darknessShieldTriggered = false;
    private int speedEffectCooldown = 0;
    private boolean inDarkness = false;
    private long darknessSpeedEndTick = -1L;
    private long darknessNightVisionEndTick = -1L;
    private boolean gongXiFaCaiPlaying = false;
    private boolean gongXiFaCaiTriggered = false;
    private int gongXiFaCaiTimer = 0;
    public NianShouPlayerComponent(Player player) {
        this.player = player;
        if (player != null && !player.level().isClientSide()) {
            registerEvents();
        }
    }
    public static void registerEvents() {
        if (eventsRegistered) return;
        eventsRegistered = true;
        GameInitializeEvent.EVENT.register((serverLevel, gameWorldComponent, players) -> gongXiFaCaiTriggeredThisGame = false);
        OnGameEnd.EVENT.register((serverLevel, gameWorldComponent) -> gongXiFaCaiTriggeredThisGame = false);
    }
    @Override public void init() {
        this.redPacketCount = 0;
        this.tasksCompleted = 0;
        this.darknessShieldTriggered = false;
        this.speedEffectCooldown = 0;
        this.inDarkness = false;
        this.darknessSpeedEndTick = -1L;
        this.darknessNightVisionEndTick = -1L;
        this.gongXiFaCaiPlaying = false;
        this.gongXiFaCaiTriggered = false;
        this.gongXiFaCaiTimer = 0;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public int getRedPacketCount() { return redPacketCount; }
    public boolean isGongXiFaCaiPlaying() { return gongXiFaCaiPlaying; }
    public void addRedPacket() {
        this.redPacketCount++;
        ModComponents.NIAN_SHOU.sync(this.player);
    }
    public void useRedPacket() { tryUseRedPacket(); }
    public boolean tryUseRedPacket() {
        if (redPacketCount <= 0) return false;
        redPacketCount--;
        ModComponents.NIAN_SHOU.sync(this.player);
        return true;
    }
    public void onTaskCompleted() {
        this.tasksCompleted++;
        if (this.tasksCompleted >= 2) {
            this.tasksCompleted = 0;
            this.redPacketCount++;
            ModComponents.NIAN_SHOU.sync(this.player);
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.translatable("message.noellesroles.nianshou.red_packet_earned")
                                .withStyle(ChatFormatting.GOLD), true);
            }
        }
        sync();
    }
    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.NIAN_SHOU))
            return;
        if (!GameUtils.isPlayerAliveAndSurvival(serverPlayer))
            return;
        checkDarkness(serverPlayer);
        checkFirecrackers();
        checkGongXiFaCai();
        if (gongXiFaCaiPlaying) {
            gongXiFaCaiTimer++;
            if (gongXiFaCaiTimer >= 1460) {
                gongXiFaCaiPlaying = false;
                gongXiFaCaiTimer = 0;
                this.sync();
            }
        }
    }
    public void sync() {
        if (player != null && !player.level().isClientSide()) {
            ModComponents.NIAN_SHOU.sync(this.player);
        }
    }
    private void checkDarkness(ServerPlayer sp) {
        int lightLevel = player.level().getBrightness(LightLayer.BLOCK, player.blockPosition());
        var blackOut = SREWorldBlackoutComponent.KEY.maybeGet(player.level()).orElse(null);
        long now = sp.level().getGameTime();
        if (lightLevel <= 5 || (blackOut != null && blackOut.isBlackoutActive())) {
            if (!inDarkness) {
                inDarkness = true;
                if (!darknessShieldTriggered) {
                    darknessShieldTriggered = true;
                    RoleUtils.giveOrDropItem(sp, new ItemStack(TMMItems.DEFENSE_VIAL));
                    sp.displayClientMessage(Component.translatable("message.noellesroles.nianshou.darkness_shield")
                                    .withStyle(ChatFormatting.GOLD), true);
                    this.sync();
                }
            }
            if (speedEffectCooldown <= 0) {
                MobEffectInstance curSpeed = sp.getEffect(MobEffects.MOVEMENT_SPEED);
                if (curSpeed == null || curSpeed.getAmplifier() < 1
                        || (curSpeed.getAmplifier() == 1 && curSpeed.getDuration() <= DARKNESS_SPEED_TICKS)) {
                    sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, DARKNESS_SPEED_TICKS, 1));
                    darknessSpeedEndTick = now + DARKNESS_SPEED_TICKS;
                } else {
                    darknessSpeedEndTick = -1L;
                }
                MobEffectInstance curNv = sp.getEffect(MobEffects.NIGHT_VISION);
                if (curNv == null || curNv.getAmplifier() < 1
                        || (curNv.getAmplifier() == 1 && curNv.getDuration() <= DARKNESS_NIGHT_VISION_TICKS)) {
                    sp.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, DARKNESS_NIGHT_VISION_TICKS, 1));
                    darknessNightVisionEndTick = now + DARKNESS_NIGHT_VISION_TICKS;
                } else {
                    darknessNightVisionEndTick = -1L;
                }
                sp.displayClientMessage(Component.translatable("message.noellesroles.nianshou.darkness_speed")
                                .withStyle(ChatFormatting.GOLD), true);
                speedEffectCooldown = 200;
            } else { speedEffectCooldown--; }
        } else {
            if (inDarkness) {
                if (darknessNightVisionEndTick > 0L) {
                    MobEffectInstance curNv = sp.getEffect(MobEffects.NIGHT_VISION);
                    long remNv = darknessNightVisionEndTick - now;
                    if (curNv != null && curNv.getAmplifier() == 1 && curNv.getDuration() <= remNv + 5L) {
                        sp.removeEffect(MobEffects.NIGHT_VISION);
                    }
                    darknessNightVisionEndTick = -1L;
                }
                if (darknessSpeedEndTick > 0L) {
                    MobEffectInstance curSpeed = sp.getEffect(MobEffects.MOVEMENT_SPEED);
                    long remSpeed = darknessSpeedEndTick - now;
                    if (curSpeed != null && curSpeed.getAmplifier() == 1 && curSpeed.getDuration() <= remSpeed + 5L) {
                        sp.removeEffect(MobEffects.MOVEMENT_SPEED);
                    }
                    darknessSpeedEndTick = -1L;
                }
                inDarkness = false;
                speedEffectCooldown = 0;
            }
        }
    }
    private void checkFirecrackers() {
        if (PelicanManager.isStashed(player))
            return;
        if (player.level() instanceof ServerLevel serverLevel) {
            AABB searchBox = new AABB(
                    player.getX() - 5.0D, player.getY() - 1.0D, player.getZ() - 5.0D,
                    player.getX() + 5.0D, player.getY() + 1.0D, player.getZ() + 5.0D);
            int firecrackerCount = 0;
            for (var entity : serverLevel.getEntities(TMMEntities.FIRECRACKER, searchBox,
                    e -> e.isAlive() && !e.isRemoved())) {
                double dx = entity.getX() - player.getX();
                double dz = entity.getZ() - player.getZ();
                double dy = entity.getY() - player.getY();
                if (dx * dx + dz * dz <= 25.0D && Math.abs(dy) <= 1.0D) { firecrackerCount++; }
            }
            int alivePlayers = 0;
            for (ServerPlayer p : serverLevel.players()) {
                if (GameUtils.isPlayerAliveAndSurvival(p) && !PelicanManager.isStashed(p)) {
                    alivePlayers++;
                }
            }
            int requiredFirecrackers = Math.max(1, (int) Math.ceil(alivePlayers * 2.0D / 3.0D));
            if (firecrackerCount >= requiredFirecrackers) {
                for (Player p : player.level().players()) {
                    p.displayClientMessage(Component.translatable("message.noellesroles.nianshou.death_by_firecrackers",
                                            player.getName()).withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
                }
                GameUtils.killPlayer(player, true, null, Noellesroles.id("nianshou_firecrackers"));
            }
        }
    }
    private void checkGongXiFaCai() {
        if (player.level() instanceof ServerLevel serverLevel) {
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverLevel);
            if (!gameWorld.isRunning() || gongXiFaCaiTriggered || gongXiFaCaiTriggeredThisGame || gongXiFaCaiPlaying) {
                return;
            }
            int remainingTime = SREGameTimeComponent.KEY.get(serverLevel).getTime();
            if (remainingTime > 0 && remainingTime <= 6000) {
                boolean hasAliveNianShou = false;
                for (Player p : serverLevel.players()) {
                    if (gameWorld.isRole(p, ModRoles.NIAN_SHOU) && GameUtils.isPlayerAliveAndSurvival(p)
                            && !PelicanManager.isStashed(p)) {
                        hasAliveNianShou = true;
                        break;
                    }
                }
                if (hasAliveNianShou) {
                    gongXiFaCaiTriggered = true;
                    gongXiFaCaiTriggeredThisGame = true;
                    gongXiFaCaiPlaying = true;
                    gongXiFaCaiTimer = 0;
                    for (Player p : serverLevel.players()) {
                        if (GameUtils.isPlayerAliveAndSurvival(p) && !PelicanManager.isStashed(p)) {
                            if (p instanceof ServerPlayer sp) {
                                SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(sp);
                                shopComponent.award(100, LedgerCategory.MODIFIER_EFFECT);
                                shopComponent.sync();
                                SREPlayerMoodComponent moodComponent = SREPlayerMoodComponent.KEY.get(sp);
                                moodComponent.setMood(1f);
                                sp.displayClientMessage(
                                        Component.translatable("message.noellesroles.nianshou.gongxi_facai_reward")
                                                .withStyle(ChatFormatting.GOLD), true);
                                sp.playNotifySound(NRSounds.GONGXI_FACAI, SoundSource.AMBIENT, 0.3F, 1.0F);
                            }
                        }
                    }
                    this.sync();
                }
            }
        }
    }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        if(!tag.contains("redPacketCount")){
            this.clear();
            return;
        }
        this.redPacketCount = tag.getInt("redPacketCount");
        this.tasksCompleted = tag.getInt("tasksCompleted");
        this.darknessShieldTriggered = tag.getBoolean("darknessShieldTriggered");
        this.speedEffectCooldown = tag.getInt("speedEffectCooldown");
        this.inDarkness = tag.getBoolean("inDarkness");
        this.gongXiFaCaiPlaying = tag.getBoolean("gongXiFaCaiPlaying");
        this.gongXiFaCaiTriggered = tag.getBoolean("gongXiFaCaiTriggered");
        this.gongXiFaCaiTimer = tag.getInt("gongXiFaCaiTimer");
    }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorldComponent.isRunning()) { return; }
        if (!gameWorldComponent.isRole(this.player, ModRoles.NIAN_SHOU)) { return; }
        tag.putInt("redPacketCount", redPacketCount);
        tag.putInt("tasksCompleted", tasksCompleted);
        tag.putBoolean("darknessShieldTriggered", darknessShieldTriggered);
        tag.putInt("speedEffectCooldown", speedEffectCooldown);
        tag.putBoolean("inDarkness", inDarkness);
        tag.putBoolean("gongXiFaCaiPlaying", gongXiFaCaiPlaying);
        tag.putBoolean("gongXiFaCaiTriggered", gongXiFaCaiTriggered);
        tag.putInt("gongXiFaCaiTimer", gongXiFaCaiTimer);
    }
    @Override public Player getPlayer() { return player; }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
