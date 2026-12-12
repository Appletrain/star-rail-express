package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.RoleVisibilityService;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.replay.GameReplayData;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnRoleSkillUse;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.game.modes.SRERolePickGameMode;
import io.wifi.starrailexpress.game.modes.SRERoleRotationGameMode;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.stats.PlayerStatsManager;
import net.exmo.sre.record.MatchRecordStore;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.xiaoyu.addon.role.behavior.Traitors;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.noellesroles.game.roles.neutral.mercenary.MercenaryPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.monokuma.MonokumaPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.tulpa.cca.TulpaComponents;
import org.agmas.tulpa.game.roles.neutral.DevilRole;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static io.wifi.starrailexpress.game.LifecyclePairTest.check;

final class PairRounds extends GameMode {
    static final String RESULT = "pair-result/";
    static final String VIEW = "pair-role-view/";
    static final int VIEW_COUNT = 6;
    static final int RESULT_COUNT = 5;
    private UUID guestId;
    private ServerPlayer previous;
    private SRERole guestRole;
    private int assignments;
    private int ends;
    private int skills;
    private int results;
    private int draftGames;
    private int draftOutcomes;

    PairRounds() {
        super(SRE.id("pair_probe"), 1200, 2);
        ModdedRoleAssigned.EVENT.register((player, role) -> {
            if (player.getUUID().equals(guestId)) assignments++;
        });
        OnGameEnd.EVENT.register((world, game) -> ends++);
        OnRoleSkillUse.AFTER.register((player, role) -> {
            if (player.getUUID().equals(guestId)) skills++;
            return true;
        });
    }

    @Override public boolean canHaveMeeting() { return false; }
    @Override public boolean hasSafeTime() { return false; }
    @Override public boolean enableEnvironmentDetection() { return false; }
    @Override public boolean enablePlayAreaDetections() { return false; }
    @Override public boolean shouldRecordPlayerStats() { return true; }

    @Override public void beforeInitializeGame(ServerLevel world, SREGameWorldComponent game, List<ServerPlayer> players) {
        game.setPlayerCount(players.size());
    }

    @Override public void initializeGame(ServerLevel world, SREGameWorldComponent game, List<ServerPlayer> players) {
        for (var player : players) {
            var role = player.getUUID().equals(guestId) ? guestRole : TMMRoles.CIVILIAN;
            game.addRole(player, role, true);
            ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, role);
        }
    }

    void run(ServerLevel world, int visit) {
        var game = SREGameWorldComponent.KEY.get(world);
        var end = SREGameRoundEndComponent.KEY.get(world);
        var guest = world.getServer().getPlayerList().getPlayerByName("pair_guest");
        check(world.players().size() == 2 && guest != null, "Expected two connected players");
        var host = world.players().stream().filter(player -> player != guest).findFirst().orElseThrow();
        if (visit == 0) {
            AreasWorldComponent.KEY.get(world).setPlayArea(new AABB(-1024, -64, -1024, 1024, 320, 1024));
            guestId = guest.getUUID();
            previous = guest;
            end.setRoundEndData(world.players(), WinStatus.PASSENGERS);
            end.setPlayerWin(guestId, true);
            GameUtils.setForcedReadyPlayers(List.of(host.getUUID(), guestId));
            GameUtils.trueStartGame(world, this, 1200);
            check(game.getGameStatus() == GameStatus.STARTING, "Missing fade");
            SRE.LOGGER.info("Pair disconnecting during fade");
            return;
        }
        check(previous != guest && guest.getUUID().equals(guestId), "Expected same UUID on a fresh connection");
        if (visit == 1) {
            previous = guest;
            check(game.getGameStatus() == GameStatus.INACTIVE && !GameUtils.isStartingGame && ends == 0
                    && GameUtils.forcedReadyPlayers() == null && !end.didWin(guestId), "Fade rollback leaked state");
            guestRole = ModRoles.MERCENARY;
            start(world, this);
            check(assignments == 1, "Guest was not assigned once");
            checkLiveViews(world, game, host, guest);
            SRE.LOGGER.info("Pair fade rollback passed, disconnecting during ACTIVE");
            return;
        }
        if (visit == 2) {
            check(game.getGameStatus() == GameStatus.ACTIVE && game.getRole(guest) == guestRole && guest.isSpectator()
                    && guest.getInventory().isEmpty() && assignments == 1, "Rejoin state or assignment count changed");
            SRE.LOGGER.info("Pair rejoin retained role without another grant");
            GameUtils.finalizeGame(world);
        }
        previous = guest;
        if (visit >= 3) {
            var restored = PlayerStatsManager.get(guest);
            check(restored.getTotalGamesPlayed() == draftGames, "Draft changed participation after rejoin");
            check(restored.getTotalWins() + restored.getTotalLosses() == draftOutcomes, "Draft changed outcomes after rejoin");
        }
        if (visit == 2 || visit == 3) {
            var draft = visit == 2 ? SREGameModes.ROLE_PICK : SREGameModes.ROLE_ROTATION;
            var stats = PlayerStatsManager.get(guest);
            draftGames = stats.getTotalGamesPlayed();
            draftOutcomes = stats.getTotalWins() + stats.getTotalLosses();
            start(world, draft);
            check(draft.isRoleSelectionPending() && game.getRole(guest) == SpecialGameModeRoles.CUSTOM_PENDING,
                    "Draft did not open");
            return;
        }
        completeDraft(world, host, guest, SREGameModes.ROLE_PICK);
        completeDraft(world, host, guest, SREGameModes.ROLE_ROTATION);
        guestRole = org.agmas.tulpa.init.ModRoles.TULPA;
        start(world, this);
        guest.setPos(host.position().add(1, 0, 0));
        check(!RoleSkill.beginUseWithTarget(guest, guestId) && skills == 0, "Invalid binding announced");
        check(RoleSkill.beginUseWithTarget(guest, host.getUUID()) && skills == 1
                && host.getUUID().equals(TulpaComponents.getTulpaComponent(guest).getBoundPlayerUuid()), "Bind failed");
        check(!RoleSkill.beginUseWithTarget(guest, host.getUUID()) && skills == 1, "Bind repeated");
        GameUtils.finalizeGame(world);
        SRE.LOGGER.info("Pair Tulpa binding passed");
        for (boolean achieved : List.of(false, true)) {
            guestRole = ModRoles.MERCENARY;
            start(world, this);
            var state = MercenaryPlayerComponent.KEY.getNullable(guest);
            state.contractKillCount = achieved ? state.requiredContractKills : 0;
            settle(world, host, guest, WinStatus.PASSENGERS, true, achieved);
        }
        guestRole = ModRoles.MONOKUMA;
        start(world, this);
        MonokumaPlayerComponent.KEY.get(guest).phase = 3;
        settle(world, host, guest, WinStatus.PASSENGERS, true, true);
        for (boolean achieved : List.of(false, true)) {
            guestRole = DevilRole.DEVIL;
            start(world, this);
            Traitors.mark(host);
            if (achieved) TulpaComponents.getDevilComponent(guest).addContract();
            int neutralWins = PlayerStatsManager.get(host).getTotalNeutralWins();
            settle(world, host, guest, achieved ? WinStatus.KILLERS : WinStatus.PASSENGERS, achieved, achieved);
            check(PlayerStatsManager.get(host).getTotalNeutralWins() == neutralWins + (achieved ? 1 : 0),
                    "Traitor category mismatch");
        }
        SRE.LOGGER.info("Pair server outcomes passed, awaiting clients");
    }

    void abortDraft(ServerLevel world) {
        var game = SREGameWorldComponent.KEY.get(world);
        var draft = game.getGameMode();
        check(draft.isRoleSelectionPending(), "Unexpected draft completion on disconnect");
        SREGameRoundEndComponent.KEY.get(world).setRoundEndData(world.players(), WinStatus.PASSENGERS);
        GameUtils.finalizeGame(world);
        check(!draft.isRoleSelectionPending() && game.getRoles().isEmpty(), "Draft state retained after abort");
        check(SRE.REPLAY_MANAGER.currentReplayData.getPlayerResults().isEmpty(), "Recorded results for aborted draft");
        SRE.LOGGER.info("Pair {} disconnect and abort passed", draft.identifier);
    }

    private static void completeDraft(ServerLevel world, ServerPlayer host, ServerPlayer guest, GameMode draft) {
        var game = SREGameWorldComponent.KEY.get(world);
        int before = PlayerStatsManager.get(guest).getTotalGamesPlayed();
        start(world, draft);
        var replay = SRE.REPLAY_MANAGER.currentReplayData;
        if (draft instanceof SRERolePickGameMode pick) {
            pick.handleSelectPacket(guest, TMMRoles.CIVILIAN.identifier().toString());
            pick.handleSelectPacket(host, TMMRoles.KILLER.identifier().toString());
            pick.handleSelectPacket(guest, "random");
        } else if (draft instanceof SRERoleRotationGameMode rotation) {
            for (int tick = 0; tick < 1402 && rotation.isRoleSelectionPending(); tick++) {
                rotation.tickServerGameLoop(world, game);
            }
            rotation.handleSelectPacket(guest, "random");
        }
        check(!draft.isRoleSelectionPending() && PlayerStatsManager.get(guest).getTotalGamesPlayed() == before + 1
                && replay.getTimeline().stream().filter(event -> event.getType() == GameReplayData.EventType.GAME_START).count() == 1,
                "Wrong participation or replay count in " + draft.identifier);
        for (var player : List.of(host, guest)) {
            var role = game.getRole(player);
            check(role != null && role != SpecialGameModeRoles.CUSTOM_PENDING
                    && role.identifier().toString().equals(replay.getPlayerRoles().get(player.getUUID())), "Wrong replay role");
        }
        GameUtils.finalizeGame(world);
        SRE.LOGGER.info("Pair {} final roles and duplicate submission passed", draft.identifier);
    }

    private static void checkLiveViews(ServerLevel world, SREGameWorldComponent game, ServerPlayer host, ServerPlayer guest) {
        var visibility = RoleVisibilityService.get(world);
        var previousType = guest.gameMode.getGameModeForPlayer();
        markViews(host, guest, 1);
        check(visibility.grant(guest, host, 200), "Inspection denied");
        markViews(host, guest, 2);
        visibility.revoke(guest, host.getUUID());
        markViews(host, guest, 3);
        game.addRole(host, TMMRoles.KILLER, false);
        game.addRole(guest, ModRoles.JESTER);
        markViews(host, guest, 4);
        game.addRole(host, TMMRoles.CIVILIAN, false);
        game.addRole(guest, ModRoles.MERCENARY);
        guest.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        visibility.tick();
        markViews(host, guest, 5);
        guest.setGameMode(previousType);
        visibility.tick();
        markViews(host, guest, 6);
    }

    private static void markViews(ServerPlayer host, ServerPlayer guest, int step) {
        host.sendSystemMessage(net.minecraft.network.chat.Component.literal(VIEW + step + "/" + guest.getUUID()));
        guest.sendSystemMessage(net.minecraft.network.chat.Component.literal(VIEW + step + "/" + host.getUUID()));
    }

    private static void start(ServerLevel world, GameMode mode) {
        GameUtils.setForcedReadyPlayers(world.players().stream().map(ServerPlayer::getUUID).toList());
        GameUtils.trueStartGame(world, mode, 1200);
        GameUtils.initializeGame(world);
        check(SREGameWorldComponent.KEY.get(world).getGameStatus() == GameStatus.ACTIVE, "Start failed: " + mode.identifier);
    }

    private void settle(ServerLevel world, ServerPlayer host, ServerPlayer guest, WinStatus status,
            boolean hostWon, boolean guestWon) {
        var result = SREGameRoundEndComponent.KEY.get(world);
        var expected = Map.of(host.getUUID(), hostWon, guestId, guestWon);
        var stats = PlayerStatsManager.get(guest);
        var hostStats = PlayerStatsManager.get(host);
        int hostWins = hostStats.getTotalWins();
        int hostLosses = hostStats.getTotalLosses();
        int wins = stats.getTotalWins();
        int losses = stats.getTotalLosses();
        check(MatchRecordStore.isAvailable(), "Lottery record store unavailable");
        var before = MatchRecordStore.listWindowAsync(0, 20).orTimeout(5, TimeUnit.SECONDS).join();
        result.setRoundEndData(world.players(), status);
        GameUtils.finalizeGame(world);
        var replay = SRE.REPLAY_MANAGER.currentReplayData.getPlayerResults();
        check(result.didWin(host.getUUID()) == hostWon && result.didWin(guestId) == guestWon && replay.equals(expected)
                && hostStats.getTotalWins() == hostWins + (hostWon ? 1 : 0)
                && hostStats.getTotalLosses() == hostLosses + (hostWon ? 0 : 1)
                && stats.getTotalWins() == wins + (guestWon ? 1 : 0) && stats.getTotalLosses() == losses + (guestWon ? 0 : 1),
                "Unexpected result for " + guestRole.identifier() + ": " + replay + " expected " + expected);
        check(SRE.REPLAY_MANAGER.loadReplay().getPlayerResults().equals(expected), "Replay file differs");
        var after = MatchRecordStore.listWindowAsync(0, 20).orTimeout(5, TimeUnit.SECONDS).join();
        var added = after.items().stream().filter(item -> before.items().stream()
                .noneMatch(old -> old.matchId.equals(item.matchId))).toList();
        check(after.total() == before.total() + 1 && added.size() == 1, "Expected a single new match");
        var saved = MatchRecordStore.loadAsync(added.getFirst().matchId).orTimeout(5, TimeUnit.SECONDS).join().orElseThrow();
        var stored = new java.util.HashMap<UUID, Boolean>();
        for (var row : saved.players) stored.put(UUID.fromString(row.uuid), row.won);
        check(saved.players.size() == 2 && stored.equals(expected), "Lottery record differs: " + stored);
        var marker = Component.literal(snapshot(++results, result));
        for (var player : world.players()) player.sendSystemMessage(marker);
        SRE.LOGGER.info("Pair {} {} host={} guest={} match={}", guestRole.identifier(), status, hostWon, guestWon, saved.matchId);
    }

    static String snapshot(int index, SREGameRoundEndComponent end) {
        return RESULT + index + "/" + end.getWinStatus() + "/" + end.players.stream()
                .map(row -> row.player().getId() + "=" + row.hasWin()).sorted().toList();
    }
}
