// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game.modes;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameLifecycleManager;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.network.original.AnnounceWelcomePayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;

import java.util.ArrayList;
import java.util.List;

public class SRESuperLooseEndGameMode extends GameMode {
    public SRESuperLooseEndGameMode(ResourceLocation identifier) {
        super(identifier, SREConfig.instance().defaultStartTimeForMurder, 2);
    }

    @Override
    public boolean isLooseEndMode() {
        return true;
    }

    @Override
    public boolean shouldRecordPlayerStats() {
        return true;
    }

    @Override
    public boolean hasMood() {
        return false;
    }

    @Override
    public boolean canHaveMeeting() {
        return false;
    }

    @Override
    public boolean canAllPeopleSeeTime() {
        return true;
    }

    @Override
    public void initializeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent, List<ServerPlayer> players) {
        var current = GameLifecycleManager.assignmentGuard(serverWorld);
        Harpymodloader.refreshRoles();
        gameWorldComponent.clearRoleMap();
        WorldModifierComponent modifierComp = WorldModifierComponent.KEY.get(serverWorld);
        modifierComp.getModifiers().clear();
        modifierComp.sync();

        for (ServerPlayer player : players) {
            gameWorldComponent.addRole(player, SpecialGameModeRoles.SUPER_LOOSE_END, false);
            SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
            if (shop.balance < GameConstants.getMoneyStart()) {
                shop.initializeBalance(GameConstants.getMoneyStart());
            }
        }
        gameWorldComponent.syncRoles();

        for (ServerPlayer player : players) {
            ServerPlayNetworking.send(player, new AnnounceWelcomePayload(
                    SpecialGameModeRoles.SUPER_LOOSE_END.identifier().toString(), players.size(), 0));
            ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, SpecialGameModeRoles.SUPER_LOOSE_END);
            if (!current.getAsBoolean()) return;
        }
    }

    @Override
    public void tickServerGameLoop(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        super.tickServerGameLoop(serverWorld, gameWorldComponent);
        if (gameWorldComponent.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) {
            return;
        }

        List<ServerPlayer> alive = new ArrayList<>();
        for (ServerPlayer player : serverWorld.players()) {
            if (io.wifi.starrailexpress.api.PlayerParticipationFilter.isExcluded(player)) {
                continue;
            }
            if (gameWorldComponent.canAutoAddMoney(player)) {
                Integer balanceToAdd = GameConstants.getPassiveMoneyTicker().apply(serverWorld.getGameTime());
                if (balanceToAdd != null && balanceToAdd > 0) {
                    SREPlayerShopComponent.KEY.get(player).award(balanceToAdd, LedgerCategory.NATURAL_PASSIVE_INCOME);
                }
            }
            if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) {
                alive.add(player);
            }
        }

        SREGameRoundEndComponent roundEnd = SREGameRoundEndComponent.KEY.get(serverWorld);
        if (alive.isEmpty()) {
            roundEnd.setRoundEndData(new ArrayList<>(serverWorld.players()), GameUtils.WinStatus.NO_PLAYER);
            GameUtils.stopGame(serverWorld);
        } else if (alive.size() == 1) {
            ServerPlayer winner = alive.getFirst();
            gameWorldComponent.setLooseEndWinner(winner.getUUID());
            roundEnd.CustomWinnerID = "loose_end";
            roundEnd.CustomWinnerPlayers.clear();
            roundEnd.CustomWinnerPlayers.add(winner.getUUID());
            roundEnd.setRoundEndData(new ArrayList<>(serverWorld.players()), GameUtils.WinStatus.LOOSE_END);
            roundEnd.setPlayerWin(winner.getUUID(), true);
            roundEnd.sync();
            GameUtils.stopGame(serverWorld);
        } else if (!SREGameTimeComponent.KEY.get(serverWorld).hasTime()) {
            roundEnd.setRoundEndData(new ArrayList<>(serverWorld.players()), GameUtils.WinStatus.TIME);
            GameUtils.stopGame(serverWorld);
        }
    }
}
