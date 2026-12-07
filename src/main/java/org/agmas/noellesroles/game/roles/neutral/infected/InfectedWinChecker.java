// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.infected;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.AllowGameEnd;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import org.agmas.noellesroles.component.InfectedPlayerComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.BroadcastMessageS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
public class InfectedWinChecker {
    private static boolean registered = false;
    private static boolean wasAccelerated = false;
    private static int tickCounter = 0;
    private static final int TICK_INTERVAL = 20;
    private static boolean hasDoctorOrGlitchRobot(ServerLevel level, SREGameWorldComponent gameWorldComponent) {
        for (ServerPlayer player : level.getPlayers(GameUtils::isPlayerAliveAndSurvival)) {
            if (gameWorldComponent.isRole(player, ModRoles.DOCTOR)
                    || gameWorldComponent.isRole(player, ModRoles.GLITCH_ROBOT)) { return true; }
        }
        return false;
    }
    private static boolean noPyromaniac(ServerLevel level, SREGameWorldComponent gameWorldComponent) {
        ResourceLocation arsonistId = ResourceLocation.fromNamespaceAndPath("stupid_express", "arsonist");
        for (ServerPlayer player : level.getPlayers(GameUtils::isPlayerAliveAndSurvival)) {
            var role = gameWorldComponent.getRole(player);
            if (role != null) {
                ResourceLocation roleId = role.identifier();
                if (roleId != null && roleId.equals(arsonistId)) { return false; }
            }
        }
        return true;
    }
    private static boolean noPassengersAndPyromaniac(ServerLevel level, SREGameWorldComponent gameWorldComponent) {
        ResourceLocation arsonistId = ResourceLocation.fromNamespaceAndPath("stupid_express", "arsonist");
        for (ServerPlayer player : level.getPlayers(GameUtils::isPlayerAliveAndSurvival)) {
            if (gameWorldComponent.isRole(player, ModRoles.INFECTED)) { continue; }
            InfectedPlayerComponent infectedComponent = ModComponents.INFECTED.getNullable(player);
            if (infectedComponent != null && infectedComponent.infectedTicks > 0) { continue; }
            var role = gameWorldComponent.getRole(player);
            if (role != null) {
                if (role.isInnocent()) { return false; }
                ResourceLocation roleId = role.identifier();
                if (roleId != null && roleId.equals(arsonistId)) { return false; }
            }
        }
        return true;
    }
    private static void clearAllInfection(ServerLevel level) {
        for (ServerPlayer player : level.getPlayers(GameUtils::isPlayerAliveAndSurvival)) {
            InfectedPlayerComponent infectedComponent = ModComponents.INFECTED.getNullable(player);
            if (infectedComponent != null && infectedComponent.infectedTicks > 0) { infectedComponent.cure(); }
        }
    }
    public static void registerEvent() {
        if (registered) { return; }
        registered = true;
        AllowGameEnd.EVENT.register((serverWorld, winStatus, isLooseEndsMode) -> {
            if (winStatus == WinStatus.TIME) { return WinStatus.NOT_MODIFY; }
            var gameWorldComponent = SREGameWorldComponent.KEY.get(serverWorld);
            var players = serverWorld.getPlayers(GameUtils::isPlayerAliveAndSurvival);
            boolean infectedAlive = false;
            int infectedCount = 0;
            int totalAlive = players.size();
            int infectedInfectedCount = 0;
            for (ServerPlayer player : players) {
                if (gameWorldComponent.isRole(player, ModRoles.INFECTED)) {
                    infectedAlive = true;
                    infectedCount++;
                }
                InfectedPlayerComponent infectedComponent = ModComponents.INFECTED.getNullable(player);
                if (infectedComponent != null && infectedComponent.infectedTicks > 0) {
                    if (!gameWorldComponent.isRole(player, ModRoles.INFECTED)) { infectedInfectedCount++; }
                }
            }
            if (infectedAlive && totalAlive == infectedCount && wasAccelerated) {
                clearAllInfection(serverWorld);
                RoleUtils.customWinnerWin(serverWorld, WinStatus.KILLERS,
                    org.agmas.noellesroles.role.ModRoles.INFECTED.identifier().getPath(),
                    java.util.OptionalInt.of(org.agmas.noellesroles.role.ModRoles.INFECTED.color()));
                return WinStatus.KILLERS;
            }
            if (infectedAlive && infectedInfectedCount == totalAlive - infectedCount && wasAccelerated) {
                clearAllInfection(serverWorld);
                RoleUtils.customWinnerWin(serverWorld, WinStatus.KILLERS,
                    org.agmas.noellesroles.role.ModRoles.INFECTED.identifier().getPath(),
                    java.util.OptionalInt.of(org.agmas.noellesroles.role.ModRoles.INFECTED.color()));
                return WinStatus.KILLERS;
            }
            if (winStatus == WinStatus.KILLERS) { return WinStatus.NOT_MODIFY; }
            if (infectedAlive && winStatus == WinStatus.PASSENGERS) {
                if (noPyromaniac(serverWorld, gameWorldComponent) && hasDoctorOrGlitchRobot(serverWorld, gameWorldComponent)) {
                    return WinStatus.NOT_MODIFY;
                }
                if (wasAccelerated) {
                    if (noPassengersAndPyromaniac(serverWorld, gameWorldComponent)) {
                        clearAllInfection(serverWorld);
                        RoleUtils.customWinnerWin(serverWorld, WinStatus.KILLERS, ModRoles.INFECTED.identifier().getPath(),
                            java.util.OptionalInt.of(ModRoles.INFECTED.color()));
                        return WinStatus.KILLERS;
                    }
                    return WinStatus.NONE;
                }
                return WinStatus.NONE;
            }
            return WinStatus.NOT_MODIFY;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            tickCounter++;
            if (tickCounter < TICK_INTERVAL) { return; }
            tickCounter = 0;
            ServerLevel level = server.overworld();
            var gameWorldComponent = SREGameWorldComponent.KEY.maybeGet(level).orElse(null);
            if (gameWorldComponent == null || !gameWorldComponent.isRunning()) { return; }
            boolean hasInfected = false;
            boolean hasKiller = false;
            boolean hasDoctor = false;
            boolean hasLooseEnd = false;
            boolean hasSafeTime = false;
            for (ServerPlayer player : level.getPlayers(GameUtils::isPlayerAliveAndSurvival)) {
                if (gameWorldComponent.isRole(player, ModRoles.INFECTED)) { hasInfected = true; }
                var role = gameWorldComponent.getRole(player);
                if (role != null && role.isKiller() && !hasKiller) { hasKiller = true; }
                if (!hasDoctor && (gameWorldComponent.isRole(player, ModRoles.DOCTOR)
                        || gameWorldComponent.isRole(player, ModRoles.GLITCH_ROBOT))) { hasDoctor = true; }
                if (!hasLooseEnd && gameWorldComponent.isRole(player, TMMRoles.LOOSE_END)) { hasLooseEnd = true; }
                if (!hasSafeTime && player.hasEffect(ModEffects.SAFE_TIME)) { hasSafeTime = true; }
            }
            if (!hasInfected) {
                boolean infectedInPelicanBelly = false;
                for (ServerPlayer player : level.getPlayers(p -> true)) {
                    if (PelicanManager.isStashed(player) && gameWorldComponent.isRole(player, ModRoles.INFECTED)) {
                        infectedInPelicanBelly = true;
                        break;
                    }
                }
                if (infectedInPelicanBelly) { return; }
                if (wasAccelerated) {
                    deactivateAcceleration(level, gameWorldComponent);
                }
                return;
            }
            boolean killersAllDead = !hasKiller;
            boolean shouldAccelerate = killersAllDead && !hasDoctor && !hasLooseEnd && !hasSafeTime;
            if (shouldAccelerate) {
                if (!wasAccelerated) {
                    activateAcceleration(level, gameWorldComponent);
                }
                checkAndTriggerLastInfected(level);
            } else {
                if (wasAccelerated) {
                    deactivateAcceleration(level, gameWorldComponent);
                }
            }
        });
    }
    private static void activateAcceleration(ServerLevel level, SREGameWorldComponent gameWorldComponent) {
        InfectedPlayerComponent.setSpreadAcceleratedForAll(level, true);
        wasAccelerated = true;
        for (ServerPlayer p : level.getPlayers(GameUtils::isPlayerAliveAndSurvival)) {
            if (gameWorldComponent.isRole(p, ModRoles.INFECTED)) {
                InfectedPlayerComponent comp = ModComponents.INFECTED.getNullable(p);
                if (comp != null) {
                    comp.spreadAccelerated = true;
                    comp.sync();
                }
                SREAbilityPlayerComponent abilityComponent = SREAbilityPlayerComponent.KEY.getNullable(p);
                if (abilityComponent != null) {
                    abilityComponent.status = 2;
                    abilityComponent.resetAllCooldowns();
                }
            }
        }
        for (ServerPlayer p : level.players()) {
            level.playSound(null, p.getX(), p.getY(), p.getZ(),
                    SoundEvents.WITCH_CELEBRATE, SoundSource.MASTER, 1.0F, 1.0F);
        }
        Component broadcast = Component.translatable("message.noellesroles.infected.time.triggered")
                .withStyle(ChatFormatting.DARK_GREEN, ChatFormatting.BOLD);
        for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(p, new BroadcastMessageS2CPacket(broadcast));
        }
    }
    private static void deactivateAcceleration(ServerLevel level, SREGameWorldComponent gameWorldComponent) {
        InfectedPlayerComponent.setSpreadAcceleratedForAll(level, false);
        wasAccelerated = false;
        for (ServerPlayer p : level.players()) {
            if (gameWorldComponent.isRole(p, ModRoles.INFECTED)) {
                InfectedPlayerComponent comp = ModComponents.INFECTED.getNullable(p);
                if (comp != null && comp.spreadAccelerated) {
                    comp.spreadAccelerated = false;
                    comp.sync();
                }
                SREAbilityPlayerComponent abilityComponent = SREAbilityPlayerComponent.KEY.getNullable(p);
                if (abilityComponent != null && abilityComponent.status == 2) {
                    abilityComponent.status = -1;
                    abilityComponent.sync();
                }
            }
        }
    }
    static void checkAndTriggerLastInfected(ServerLevel serverWorld) {
        var gameWorldComponent = SREGameWorldComponent.KEY.get(serverWorld);
        var players = serverWorld.getPlayers(GameUtils::isPlayerAliveAndSurvival);
        ServerPlayer infectedPlayer = null;
        int totalNonInfected = 0;
        for (ServerPlayer player : players) {
            if (gameWorldComponent.isRole(player, ModRoles.INFECTED)) {
                infectedPlayer = player;
                continue;
            }
            InfectedPlayerComponent ic = ModComponents.INFECTED.getNullable(player);
            if (ic == null || ic.infectedTicks <= 0) totalNonInfected++;
        }
        if (infectedPlayer == null || totalNonInfected > 0) return;
        SREAbilityPlayerComponent abilityComponent = SREAbilityPlayerComponent.KEY.getNullable(infectedPlayer);
        if (abilityComponent != null) {
            abilityComponent.resetAllCooldowns();
            abilityComponent.cooldown = GameConstants.getInTicks(0, 3);
            abilityComponent.getSkillState(SRE.id("infected_infect")).cooldown = abilityComponent.cooldown;
            abilityComponent.sync();
        }
        for (ServerPlayer player : players) {
            if (gameWorldComponent.isRole(player, ModRoles.INFECTED)) continue;
            InfectedPlayerComponent ic = ModComponents.INFECTED.getNullable(player);
            if (ic != null && ic.infectedTicks > 0 && InfectedPlayerComponent.canDieFromInfection(player)) {
                GameUtils.killPlayer(player, true, infectedPlayer, InfectedPlayerComponent.INFECTION_DEATH_REASON, true);
            }
        }
    }
    public static boolean isAccelerated() { return wasAccelerated; }
    public static void onInfectedReleasedFromPelican(ServerLevel level) {
        var gameWorldComponent = SREGameWorldComponent.KEY.maybeGet(level).orElse(null);
        if (gameWorldComponent == null || !gameWorldComponent.isRunning()) { return; }
        boolean hasInfected = false;
        boolean hasKiller = false;
        boolean hasDoctor = false;
        boolean hasLooseEnd = false;
        boolean hasSafeTime = false;
        for (ServerPlayer player : level.getPlayers(GameUtils::isPlayerAliveAndSurvival)) {
            if (gameWorldComponent.isRole(player, ModRoles.INFECTED)) { hasInfected = true; }
            var role = gameWorldComponent.getRole(player);
            if (role != null && role.isKiller() && !hasKiller) { hasKiller = true; }
            if (!hasDoctor && (gameWorldComponent.isRole(player, ModRoles.DOCTOR)
                    || gameWorldComponent.isRole(player, ModRoles.GLITCH_ROBOT))) { hasDoctor = true; }
            if (!hasLooseEnd && gameWorldComponent.isRole(player, TMMRoles.LOOSE_END)) { hasLooseEnd = true; }
            if (!hasSafeTime && player.hasEffect(ModEffects.SAFE_TIME)) { hasSafeTime = true; }
        }
        if (!hasInfected) {
            if (wasAccelerated) {
                deactivateAcceleration(level, gameWorldComponent);
            }
            return;
        }
        boolean killersAllDead = !hasKiller;
        boolean shouldAccelerate = killersAllDead && !hasDoctor && !hasLooseEnd && !hasSafeTime;
        if (shouldAccelerate) {
            if (!wasAccelerated) {
                activateAcceleration(level, gameWorldComponent);
            }
            checkAndTriggerLastInfected(level);
        } else {
            if (wasAccelerated) {
                deactivateAcceleration(level, gameWorldComponent);
            }
        }
    }
    public static boolean isInInfectedMoment() { return wasAccelerated; }
    public static void resetAcceleratedState() { wasAccelerated = false; }
}
