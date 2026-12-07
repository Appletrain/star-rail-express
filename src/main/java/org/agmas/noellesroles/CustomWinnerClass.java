// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles;
import io.wifi.starrailexpress.api.CustomWinnerRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.AllowGameEnd;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.neutral.candlebearer.CandleBearerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.cuckoo.CuckooPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.doomedsinner.DoomedSinnerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.raven.RavenPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.reasoner.ReasonerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
import java.util.OptionalInt;
public class CustomWinnerClass {
    public static void registerCustomWinners() {
        AllowGameEnd.EVENT.register((serverLevel, winStatus, isLooseEnd) -> {
            if (isLooseEnd) { return WinStatus.NOT_MODIFY; }
            var refugeeCCA = RefugeeComponent.KEY.get(serverLevel);
            if(refugeeCCA.isPendingRestore){ return WinStatus.NONE; }
            var gameComponent = SREGameWorldComponent.KEY.get(serverLevel);
            boolean hasFurandoru = false;
            boolean hasThiefAlive = false;
            boolean hasPelicanAlive = false;
            boolean hasMonokumaAlive = false;
            boolean hasNianShouAlive = false;
            boolean hasLooseEndAlive = false;
            boolean deferredCustomRoleBlock = false;
            int alivePlayerCount = 0;
            for (var player : serverLevel.players()) {
                if (GameUtils.isPlayerAliveAndSurvival(player) && !PelicanManager.isStashed(player)) {
                    alivePlayerCount++;
                    SRERole role = gameComponent.getRole(player);
                    if (role != null) {
                        if (role instanceof CustomWinnerRole cwr) {
                            WinStatus resultWinStatus = cwr.checkWin(player, winStatus);
                            if (resultWinStatus == WinStatus.NONE) {
                                deferredCustomRoleBlock = true;
                            } else if (resultWinStatus != WinStatus.NOT_MODIFY) {
                                if (resultWinStatus == WinStatus.CUSTOM) { cwr.win(player); }
                                return resultWinStatus;
                            }
                        }
                    }
                    if (gameComponent.isRole(player, ModRoles.THIEF)) { hasThiefAlive = true; }
                    if (gameComponent.isRole(player, RedHouseRoles.FURANDORU)) { hasFurandoru = true; }
                    if (gameComponent.isRole(player, ModRoles.PELICAN)) { hasPelicanAlive = true; }
                    if (gameComponent.isRole(player, ModRoles.MONOKUMA)) { hasMonokumaAlive = true; }
                    if (gameComponent.isRole(player, ModRoles.NIAN_SHOU)) { hasNianShouAlive = true; }
                    if (gameComponent.isRole(player, TMMRoles.LOOSE_END)) { hasLooseEndAlive = true; }
                }
            }
            if (hasThiefAlive) {
                for (ServerPlayer sp : serverLevel.players()) {
                    if (!GameUtils.isPlayerAliveAndSurvival(sp) || PelicanManager.isStashed(sp)) { continue; }
                    if (!gameComponent.isRole(sp, ModRoles.THIEF)) { continue; }
                    if (sp.getMainHandItem().is(Items.GOLD_INGOT) && sp.isSleeping()) {
                        RoleUtils.customWinnerWin(serverLevel, WinStatus.CUSTOM, "thief",
                                OptionalInt.of(new java.awt.Color(255, 215, 0).getRGB()));
                        return WinStatus.CUSTOM;
                    }
                }
            }
            for (ServerPlayer sp : serverLevel.players()) {
                if (!GameUtils.isPlayerAliveAndSurvival(sp) || PelicanManager.isStashed(sp)) { continue; }
                if (!gameComponent.isRole(sp, ModRoles.CANDLE_BEARER)) { continue; }
                CandleBearerPlayerComponent candleBearer = ModComponents.CANDLE_BEARER.getNullable(sp);
                if (candleBearer != null && candleBearer.successfulCandles >= candleBearer.requiredCandles
                        && candleBearer.requiredCandles > 0) {
                    RoleUtils.customWinnerWin(serverLevel, WinStatus.CUSTOM, ModRoles.CANDLE_BEARER_ID.getPath(),
                            OptionalInt.of(ModRoles.CANDLE_BEARER.color()));
                    return WinStatus.CUSTOM;
                }
            }
            for (ServerPlayer player : serverLevel.players()) {
                if (PelicanManager.isStashed(player) || !gameComponent.isRole(player, ModRoles.DOOMED_SINNER)) {
                    continue;
                }
                DoomedSinnerPlayerComponent doomedSinner = ModComponents.DOOMED_SINNER.getNullable(player);
                if (doomedSinner != null && !doomedSinner.isPermanentlyDead() && doomedSinner.requiredReasons > 0
                        && doomedSinner.getDistinctCount() >= doomedSinner.requiredReasons) {
                    RoleUtils.customWinnerWin(serverLevel, WinStatus.CUSTOM, ModRoles.DOOMED_SINNER_ID.getPath(),
                            OptionalInt.of(ModRoles.DOOMED_SINNER.color()));
                    return WinStatus.CUSTOM;
                }
            }
            for (ServerPlayer player : serverLevel.players()) {
                if (!GameUtils.isPlayerAliveAndSurvival(player) || PelicanManager.isStashed(player)
                        || !gameComponent.isRole(player, ModRoles.RAVEN)) {
                    continue;
                }
                RavenPlayerComponent raven = ModComponents.RAVEN.getNullable(player);
                if (raven != null && raven.kills >= raven.requiredKills && raven.requiredKills > 0) {
                    RoleUtils.customWinnerWin(serverLevel, WinStatus.CUSTOM, ModRoles.RAVEN_ID.getPath(),
                            OptionalInt.of(ModRoles.RAVEN.color()));
                    return WinStatus.CUSTOM;
                }
            }
            if (winStatus != WinStatus.CUSTOM && winStatus != WinStatus.CUSTOM_COMPONENT
                    && winStatus != WinStatus.RECORDER && winStatus != WinStatus.GAMBLER
                    && winStatus != WinStatus.LOVERS
                    && ReasonerPlayerComponent.checkReasonerVictory(serverLevel)) {
                return WinStatus.CUSTOM;
            }
            if (winStatus.equals(WinStatus.PASSENGERS) || winStatus.equals(WinStatus.KILLERS) || winStatus.equals(WinStatus.TIME)
                    || winStatus.equals(WinStatus.NIAN_SHOU)) {
                if (CuckooPlayerComponent.checkCuckooVictory(serverLevel)) { return WinStatus.CUSTOM; }
            }
            if (winStatus.equals(WinStatus.TIME) || winStatus.equals(WinStatus.PASSENGERS)
                    || winStatus.equals(WinStatus.LOOSE_END)) {
                if (hasNianShouAlive) { return WinStatus.NIAN_SHOU; }
            }
            boolean alreadyCustomWinner = winStatus == WinStatus.CUSTOM || winStatus == WinStatus.CUSTOM_COMPONENT
                    || winStatus == WinStatus.RECORDER || winStatus == WinStatus.GAMBLER
                    || winStatus == WinStatus.LOVERS || winStatus == WinStatus.NIAN_SHOU;
            if (!alreadyCustomWinner) {
                if (deferredCustomRoleBlock) { return WinStatus.NONE; }
                WinStatus amonResult = org.agmas.noellesroles.game.roles.neutral.amon.AmonPlayerComponent
                        .handleGameEnd(serverLevel, winStatus);
                if (amonResult != WinStatus.NOT_MODIFY) { return amonResult; }
                if (hasPelicanAlive && PelicanPlayerComponent.checkPelicanVictory(serverLevel)) {
                    return WinStatus.CUSTOM;
                }
                if (org.agmas.noellesroles.game.roles.neutral.mafia.MafiaManager.checkMafiaVictory(serverLevel)) {
                    return WinStatus.CUSTOM;
                }
                if (org.agmas.noellesroles.game.roles.neutral.mafia.MafiaManager.shouldPreventGameEnd(serverLevel)
                        && (winStatus == WinStatus.KILLERS || winStatus == WinStatus.PASSENGERS)) {
                    return WinStatus.NONE;
                }
                if (hasPelicanAlive && (alivePlayerCount == 1 || (alivePlayerCount == 2 && hasMonokumaAlive))) {
                    RoleUtils.customWinnerWin(serverLevel, ModRoles.PELICAN_ID.getPath(), ModRoles.PELICAN.color());
                    return WinStatus.CUSTOM;
                }
                if (hasPelicanAlive && (winStatus == WinStatus.KILLERS || winStatus == WinStatus.PASSENGERS)) {
                    return WinStatus.NONE;
                }
                if (hasFurandoru) {
                    if (alivePlayerCount <= 1 || winStatus.equals(WinStatus.TIME)) {
                        RoleUtils.customWinnerWin(serverLevel, "furandoru", RedHouseRoles.FURANDORU.color());
                        return WinStatus.CUSTOM;
                    }
                    if (winStatus == WinStatus.KILLERS || winStatus == WinStatus.PASSENGERS) {
                        return WinStatus.NONE;
                    }
                }
            }
            if (winStatus.equals(WinStatus.LOOSE_END)) {
                return hasLooseEndAlive ? WinStatus.LOOSE_END : WinStatus.PASSENGERS;
            }
            return WinStatus.NOT_MODIFY;
        });
    }
}
