// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.role;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.utils.RoleUtils;
import java.util.Set;
import java.util.UUID;
public class ModifierEffects {
    public static void init() {
        registerTickEvents();
        registerEatEvents();
        registerInsaneSeeDeathEvents();
    }
    private static void registerTickEvents() { ServerTickEvents.END_SERVER_TICK.register(ModifierEffects::onServerTick); }
    private static void onServerTick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID uuid = player.getUUID();
            ServerLevel level = player.serverLevel();
            long gameTime = level.getGameTime();
            if (TraitorAndModifiers.LAST_GASP_TRIGGERED.contains(uuid)) {
                player.addEffect(new MobEffectInstance(ModEffects.INVINCIBLE, 5, 5, false, false, false));
                Long triggerTime = TraitorAndModifiers.LAST_GASP_TRIGGER_GAME_TIME.get(uuid);
                if (triggerTime != null && (gameTime < triggerTime || gameTime - triggerTime >= 60)) {
                    TraitorAndModifiers.LAST_GASP_TRIGGERED.remove(uuid);
                    TraitorAndModifiers.LAST_GASP_TRIGGER_GAME_TIME.remove(uuid);
                    UUID killerUuid = TraitorAndModifiers.LAST_GASP_KILLER.remove(uuid);
                    ResourceLocation deathReason = TraitorAndModifiers.LAST_GASP_DEATH_REASON.remove(uuid);
                    TraitorAndModifiers.clearLastGaspEffects(player);
                    if (GameUtils.isPlayerAliveAndSurvival(player)) {
                        level.sendParticles(ParticleTypes.SOUL, player.getX(), player.getY() + 1.0, player.getZ(),
                                20, 0.5, 0.8, 0.5, 0.02);
                        player.displayClientMessage(net.minecraft.network.chat.Component
                                .translatable("modifier.noellesroles.last_gasp.death"), true);
                        ServerPlayer killer = killerUuid != null ? server.getPlayerList().getPlayer(killerUuid) : null;
                        ResourceLocation reason = deathReason != null ? deathReason : GameConstants.DeathReasons.GENERIC;
                        GameUtils.forceKillPlayer(player, true, killer, reason);
                    }
                }
                continue;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(player))
                continue;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(level);
            if (gameWorld == null || !gameWorld.isRunning())
                continue;
            WorldModifierComponent modifiers = WorldModifierComponent.KEY.getNullable(level);
            if (modifiers == null)
                continue;
            if (modifiers.isModifier(uuid, TraitorAndModifiers.GENEROUS)) {
                Long lastTime = TraitorAndModifiers.LAST_GIVE_COIN_TIME.get(uuid);
                if (lastTime == null || gameTime < lastTime) {
                    TraitorAndModifiers.LAST_GIVE_COIN_TIME.put(uuid, gameTime);
                } else if (gameTime - lastTime >= 90L * 20L) {
                    ServerPlayer nearest = findNearestPlayer(player, 6);
                    if (nearest != null && nearest != player) {
                        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(nearest);
                        shop.replaceBalance(shop.balance + 25, LedgerCategory.MODIFIER_EFFECT);
                        shop.sync();
                    }
                    TraitorAndModifiers.LAST_GIVE_COIN_TIME.put(uuid, gameTime);
                }
            }
            if (modifiers.isModifier(uuid, TraitorAndModifiers.BIG_EATER)) {
                Long lastTime = TraitorAndModifiers.LAST_APPLE_TIME.get(uuid);
                if (lastTime == null || gameTime < lastTime) {
                    TraitorAndModifiers.LAST_APPLE_TIME.put(uuid, gameTime);
                } else if (gameTime - lastTime >= 90L * 20L) {
                    RoleUtils.giveOrDropItem(player, new ItemStack(Items.APPLE));
                    TraitorAndModifiers.LAST_APPLE_TIME.put(uuid, gameTime);
                }
            }
            if (modifiers.isModifier(uuid, TraitorAndModifiers.BRAVE)) {
                SREWorldBlackoutComponent blackout = SREWorldBlackoutComponent.KEY.getNullable(level);
                if (blackout != null && blackout.isBlackoutActive() && gameTime % 20 == 0) {
                    SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(player);
                    if (mood != null) {
                        mood.setMood(mood.getMood() + 0.5f);
                        mood.sync();
                    }
                }
            }
            if (modifiers.isModifier(uuid, TraitorAndModifiers.DESPERATE_FAITH)) {
                if (!TraitorAndModifiers.DESPERATE_FAITH_ACTIVATED.contains(uuid)) {
                    int otherKillerCount = 0;
                    for (ServerPlayer p : level.players()) {
                        if (p != player && GameUtils.isPlayerAliveAndSurvival(p)) {
                            var role = gameWorld.getRole(p);
                            if (role != null && role.canUseKiller() && !role.isInnocent()) {
                                if (!role.identifier().getPath().equals("traitor")) { otherKillerCount++; }
                            }
                        }
                    }
                    if (otherKillerCount > 0) {
                        TraitorAndModifiers.DESPERATE_FAITH_HAD_TEAMMATE.add(uuid);
                    } else if (gameWorld.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE
                            && !player.hasEffect(ModEffects.SAFE_TIME)
                            && TraitorAndModifiers.DESPERATE_FAITH_HAD_TEAMMATE.contains(uuid)) {
                        TraitorAndModifiers.DESPERATE_FAITH_ACTIVATED.add(uuid);
                        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
                        shop.replaceBalance(shop.balance + 100, LedgerCategory.MODIFIER_EFFECT);
                        shop.sync();
                        player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, Integer.MAX_VALUE, 4, false, false, false));
                        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, Integer.MAX_VALUE, 1, false,
                                false, false));
                        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0f, 1.0f);
                        player.displayClientMessage(net.minecraft.network.chat.Component
                                        .translatable("modifier.noellesroles.desperate_faith.activated"), true);
                    }
                }
            }
            if (modifiers.isModifier(uuid, TraitorAndModifiers.NIGHT_OWL)) {
                if (player.hasEffect(MobEffects.DARKNESS)) { player.removeEffect(MobEffects.DARKNESS); }
                if (player.hasEffect(MobEffects.BLINDNESS)) { player.removeEffect(MobEffects.BLINDNESS); }
            }
        }
    }
    private static void registerEatEvents() {
    }
    private static void registerInsaneSeeDeathEvents() {
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (victim.level().isClientSide)
                return;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(victim.level());
            if (gameWorld == null || !gameWorld.isRunning())
                return;
            WorldModifierComponent modifiers = WorldModifierComponent.KEY.getNullable(victim.level());
            if (modifiers == null)
                return;
            for (Player player : victim.level().players()) {
                if (!(player instanceof ServerPlayer sp))
                    continue;
                if (!GameUtils.isPlayerAliveAndSurvival(sp))
                    continue;
                if (sp == victim)
                    continue;
                UUID uuid = sp.getUUID();
                if (modifiers.isModifier(uuid, TraitorAndModifiers.HEMOPHOBIA)) {
                    if (sp.hasLineOfSight(victim) && isInFieldOfView(sp, victim, 7.0, 0.707)) {
                        sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2, false, false, false));
                        sp.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 2, false, false, false));
                        sp.displayClientMessage(net.minecraft.network.chat.Component
                                        .translatable("modifier.noellesroles.hemophobia.trigger"), true);
                    }
                }
            }
        });
    }
    private static boolean isInFieldOfView(ServerPlayer player, Player target, double maxDistance, double minDot) {
        Vec3 lookDir = player.getLookAngle();
        Vec3 toTarget = target.getEyePosition().subtract(player.getEyePosition());
        double dist = toTarget.length();
        if (dist > maxDistance)
            return false;
        if (dist < 1.0E-4)
            return true;
        double dot = lookDir.dot(toTarget.scale(1.0 / dist));
        return dot >= minDot;
    }
    private static ServerPlayer findNearestPlayer(ServerPlayer player, double maxDistance) {
        ServerPlayer nearest = null;
        double nearestDist = maxDistance;
        var playerPos = player.position();
        for (Player p : player.level().players()) {
            if (p == player)
                continue;
            if (!GameUtils.isPlayerAliveAndSurvival(p))
                continue;
            double dist = playerPos.distanceTo(p.position());
            if (dist < nearestDist) {
                nearestDist = dist;
                nearest = (ServerPlayer) p;
            }
        }
        return nearest;
    }
    public static void onNearbyTaskComplete(ServerPlayer manicPlayer, ServerPlayer completingPlayer) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(manicPlayer.serverLevel());
        if (gameWorld == null || !gameWorld.isRunning() || !GameUtils.isPlayerAliveAndSurvival(manicPlayer)) { return; }
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.getNullable(manicPlayer.serverLevel());
        if (modifiers == null) { return; }
        UUID uuid = manicPlayer.getUUID();
        if (modifiers.isModifier(uuid, TraitorAndModifiers.MANIC)) {
            SREPlayerTaskComponent taskComponent = SREPlayerTaskComponent.KEY.get(manicPlayer);
            if (taskComponent != null && taskComponent.tasks.containsKey(SREPlayerTaskComponent.Task.MANIC)) {
                Set<UUID> completers = TraitorAndModifiers.MANIC_TASK_COMPLETERS.computeIfAbsent(uuid,
                        ignored -> java.util.concurrent.ConcurrentHashMap.newKeySet());
                completers.add(completingPlayer.getUUID());
                if (completers.size() >= 4 && taskComponent.completeManicTask()) { completers.clear(); }
            }
            long gameTime = manicPlayer.serverLevel().getGameTime();
            Long lastTime = TraitorAndModifiers.LAST_MANIC_TRIGGER_TIME.get(uuid);
            if (lastTime != null && gameTime >= lastTime && gameTime - lastTime < 20L) { return; }
            TraitorAndModifiers.LAST_MANIC_TRIGGER_TIME.put(uuid, gameTime);
            SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(manicPlayer);
            if (mood != null) {
                mood.setMood(mood.getMood() + 0.1f);
                mood.sync();
            }
        }
    }
    public static void onBigEaterTaskComplete(ServerPlayer player) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(player.serverLevel());
        if (gameWorld == null || !gameWorld.isRunning() || !GameUtils.isPlayerAliveAndSurvival(player)) { return; }
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.getNullable(player.serverLevel());
        if (modifiers == null) { return; }
        UUID uuid = player.getUUID();
        if (modifiers.isModifier(uuid, TraitorAndModifiers.BIG_EATER)) {
            SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(player);
            if (mood != null) {
                mood.setMood(mood.getMood() + 0.25f);
                mood.sync();
            }
            var role = gameWorld.getRole(player);
            if (role == null) { return; }
            int coinReward = (gameWorld.isInnocent(player) || role.isNeutrals()) ? 25 : 5;
            SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
            shop.replaceBalance(shop.balance + coinReward, LedgerCategory.MODIFIER_EFFECT);
            shop.sync();
        }
    }
    public static int calculateStingyRefund(int originalPrice) {
        return TraitorAndModifiers.calculateStingyRefund(originalPrice);
    }
    public static void onStingyPurchase(ServerPlayer player, int originalPrice) {
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(player.level());
        UUID uuid = player.getUUID();
        if (modifiers.isModifier(uuid, TraitorAndModifiers.STINGY)) {
            int refund = calculateStingyRefund(originalPrice);
            if (refund > 0) {
                SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
                shop.replaceBalance(shop.balance + refund, LedgerCategory.MODIFIER_EFFECT);
                shop.sync();
                player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable("modifier.noellesroles.stingy.refund", refund), true);
            }
        }
    }
}
