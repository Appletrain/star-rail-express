package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RoundLifecycleContractTest {
    @Test
    void lifecycleRegistersBothClientNotificationsOnce() throws IOException {
        var handlers = calls("register/SREEventRegister", "registerEventHandlers");
        assertEquals(1, Collections.frequency(handlers, "OnGameStartedPayload.<init>"));
        assertEquals(1, Collections.frequency(handlers, "OnGameFinishedPayload.<init>"));
    }

    private static List<String> calls(String type, String method) throws IOException {
        ClassNode owner = new ClassNode();
        try (var stream = RoundLifecycleContractTest.class.getResourceAsStream("/io/wifi/starrailexpress/" + type + ".class")) {
            assertNotNull(stream);
            new ClassReader(stream).accept(owner, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        List<String> result = new ArrayList<>();
        appendCalls(owner, method, result);
        return result;
    }

    private static void appendCalls(ClassNode owner, String method, List<String> result) {
        for (var instruction : owner.methods.stream().filter(candidate -> candidate.name.equals(method))
                .findFirst().orElseThrow().instructions) {
            if (instruction instanceof MethodInsnNode call) {
                result.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
            } else if (instruction instanceof FieldInsnNode field && field.owner.contains("/event/OnPlayerKilledPlayer")) {
                result.add(field.owner.substring(field.owner.lastIndexOf('/') + 1) + "." + field.name);
            } else if ((method.equals("rollbackInitialization") || method.equals("resolveStart") || method.equals("registerEventHandlers"))
                    && instruction instanceof InvokeDynamicInsnNode dynamic
                    && dynamic.bsmArgs.length > 1 && dynamic.bsmArgs[1] instanceof Handle target) {
                if (target.getOwner().equals(owner.name) && target.getName().startsWith("lambda$")) {
                    appendCalls(owner, target.getName(), result);
                } else {
                    result.add(target.getOwner().substring(target.getOwner().lastIndexOf('/') + 1) + "." + target.getName());
                }
            }
        }
    }

    @Test
    void earlyHitHooksRemainBeforeVetoesButReplayAndRewardsRequireConfirmedDeath() throws IOException {
        var kill = calls("api/GameMode", "killPlayer");
        inOrder(kill, "OnPlayerKilledPlayer.EVENT", "OnPlayerKilledPlayerIdentifier.EVENT", "SRERole.allowDeath",
                "SREArmorPlayerComponent.removeArmor", "AfterShieldAllowPlayerDeathWithKiller.allowDeath",
                "GameReplayManager.recordPlayerKill", "ServerPlayer.setGameMode", "GameUtils.refillDerringer",
                "OnPlayerKilledPlayer.CONFIRMED", "OnPlayerKilledPlayerIdentifier.CONFIRMED",
                "OnPlayerDeath.onPlayerDeath", "OnPlayerDeathWithKiller.onPlayerDeath");
        for (String call : List.of("GameReplayManager.recordPlayerKill", "OnPlayerKilledPlayer.CONFIRMED",
                "OnPlayerKilledPlayerIdentifier.CONFIRMED", "GameUtils.refillDerringer")) {
            assertEquals(1, Collections.frequency(kill, call), call);
        }
        assertTrue(kill.contains("GameReplayManager.recordPlayerNotKilled"));
    }

    private static void inOrder(List<String> calls, String... expected) {
        int previous = -1;
        for (String call : expected) {
            int index = calls.indexOf(call);
            assertTrue(index > previous, () -> "Missing or misplaced " + call + " in " + calls);
            previous = index;
        }
    }

    @Test
    void addonsCanPatchWinnersBeforeStatsAndObserveResultsBeforeRoleCleanup() throws IOException {
        var finish = calls("game/GameUtils", "finalizeGame");
        inOrder(finish, "GameLifecycleEvents$Finalization.begin", "RoundCleanup.onWorld",
                "MatchRecordService.recordFinishedMatch", "GameLifecycleEvents$FinalizationScope.markCompleted");
        inOrder(finish, "RoundCleanup.onWorld", "OnGameEnd.onGameEnd", "GameMode.recordWinStats", "RoundSettlementService.commit",
                "RoleMethodDispatcher.onEndGame", "SREGameWorldComponent.setPlayerCount", "GameMode.finalizeGame",
                "GameReplayData.setPlayerResults", "GameReplayManager.finalizeReplay",
                "MatchRecordService.recordFinishedMatch", "GameMode.showReplay", "SREGameWorldComponent.clearRoleMap");
        assertEquals(1, Collections.frequency(finish, "GameMode.recordWinStats"));
        var stats = calls("game/GameUtils", "recordWinStats");
        assertEquals(1, Collections.frequency(stats, "ServerLevel.players"));
        inOrder(stats, "ServerLevel.players", "PlayerStatsManager.get", "SparseRoleSlotKey.getNullable",
                "MercenaryPlayerComponent.canFollowFactionWin", "CustomWinnerRole.didPlayerWin",
                "RoundSettlementService.decide", "ProgressionDataManager.onRoundSettled");
        for (String hook : List.of("SRERole.winWithKiller", "SRERole.winWithInnocent", "PlayerStats.incrementTotalKillerWins",
                "PlayerStats.incrementTotalSheriffWins", "PlayerStats.incrementTotalCivilianWins")) {
            assertEquals(1, Collections.frequency(stats, hook), hook);
        }
        assertFalse(stats.contains("SparseRoleSlotKey.maybeGet"));
    }

    @Test
    void draftDefersBothStatHooksWhileOrdinaryModesKeepTheirPolicy() {
        var mode = new SREMurderGameMode(null, 1, 2) {
            boolean picking = true;
            int checks;
            @Override public boolean isRoleSelectionPending() { return picking; }
            @Override public boolean shouldRecordPlayerStats() {
                checks++;
                return false;
            }
        };
        mode.recordPlayerStats(null, null, new ArrayList<>());
        mode.recordWinStats(null, null, null);
        assertEquals(0, mode.checks);
        mode.picking = false;
        mode.recordPlayerStats(null, null, new ArrayList<>());
        mode.recordWinStats(null, null, null);
        assertEquals(2, mode.checks);
        var standard = new SREMurderGameMode(null, 1, 2);
        assertFalse(standard.isRoleSelectionPending());
        assertTrue(standard.shouldRecordPlayerStats());
    }

    @Test
    void bothDraftsCommitRealRolesOnceWithoutRestartingTheReplay() throws IOException {
        inOrder(calls("api/GameMode", "recordPlayerStats"), "GameMode.isRoleSelectionPending", "GameUtils.recordPlayerStats");
        inOrder(calls("api/GameMode", "recordWinStats"), "GameMode.isRoleSelectionPending", "GameUtils.recordWinStats");
        inOrder(calls("api/GameMode", "afterInitializeGame"), "GameMode.isRoleSelectionPending",
                "GameReplayManager.initializeReplay", "GameReplayManager.addEvent");
        for (String mode : List.of("SRERolePickGameMode", "SRERoleRotationGameMode")) {
            var finish = calls("game/modes/" + mode, mode.contains("Pick")
                    ? "finishSelectionAndStartMatch" : "finishDraftAndStartMatch");
            inOrder(finish, "SREGameWorldComponent.getGameStatus", "Map.remove", "Map.values", "SREGameWorldComponent.addRole",
                    "SREGameWorldComponent.resetRole", mode + ".recordSelectedRoles");
            assertEquals(1, Collections.frequency(finish, mode + ".recordSelectedRoles"));
        }
        var commit = calls("game/modes/SREMurderGameMode", "recordSelectedRoles");
        inOrder(commit, "GameReplayManager.updateReplayInitialRoles", "SREMurderGameMode.recordPlayerStats");
        assertFalse(commit.contains("GameReplayManager.initializeReplay"));
    }

    @Test
    void failedMapAndCancelledResetUseTheNativeConfirmationHookWithoutStarting() throws IOException {
        var start = calls("game/GameUtils", "startGame");
        inOrder(start, "GameUtils.beginStart", "GameUtils.allowStart", "GameUtils.cancelPendingStart",
                "MapManager.loadRandomMap", "MapManager.loadMap");
        inOrder(start.subList(start.indexOf("MapManager.loadMap"), start.size()),
                "MapManager.loadMap", "GameUtils.cancelPendingStart", "MapResetManager.loadArea", "GameUtils.queueResetTask");
        inOrder(calls("game/GameUtils", "cancelPendingStart"), "GameSession.preparing", "GameUtils.resolveStart");
        inOrder(calls("game/GameUtils", "resolveStart"), "GameLifecycleManager.cancel", "GameUtils.releaseStart",
                "GameLifecycleEvents$StartResolution.resolve", "GameLifecycleEvents$StartResult.confirmed");
        inOrder(calls("game/GameUtils", "trueStartGame"), "GameUtils.hasEnoughPlayers",
                "GameUtils.executeFunction", "SREGameTimeComponent.setResetTime", "SREGameWorldComponent.setGameStatus");
        for (String task : List.of("FullTrainResetTask", "OnlySomeBlockResetTask")) {
            assertTrue(calls("game/ServerTaskInfoClasses$" + task, "onFinished").contains("GameUtils.queueResetTask"));
        }
    }

    @Test
    void recheckRosterAfterFadeAndAbortWithoutSettlingThePreviousRound() throws IOException {
        inOrder(calls("game/GameUtils", "initializeGame"), "GameUtils.getStartingPlayers", "GameUtils.hasEnoughPlayers",
                "GameUtils.finalizeGame", "SREGameRoundEndComponent.resetForNewGame", "OnGameInitialized.onGameInitialized",
                "ServerPlayer.setGameMode", "GameMode.initializeGame", "GameMode.gameStarted",
                "OnGameStarted.onGameStarted", "OnTrainAreaHaveReseted.onWorldHaveInited",
                "GameLifecycleManager.activate", "GameMode.recordPlayerStats");
        var abort = calls("game/GameUtils", "rollbackInitialization");
        inOrder(abort, "GameLifecycleManager.cancel", "GameMode.resetServerState",
                "SREGameTimeComponent.setResetTime", "SREGameWorldComponent.setFade",
                "SREGameWorldComponent.setGameStatus", "SREGameWorldComponent.clearRoleMap",
                "SREGameRoundEndComponent.resetForNewGame", "GameSession.restorePlayerModes", "GameUtils.releaseStart");
        assertFalse(abort.contains("GameMode.recordWinStats"));
        assertFalse(abort.contains("GameReplayManager.finalizeReplay"));
    }

    @Test
    void enteringActiveDoesNotRedundantlySyncWorldComponentAfterSetGameStatus() throws IOException {
        var init = calls("game/GameUtils", "initializeGame");
        assertEquals(1, Collections.frequency(init, "SREGameWorldComponent.setGameStatus"),
                "initializeGame should call setGameStatus(ACTIVE) once");
        assertEquals(0, Collections.frequency(init, "SREGameWorldComponent.sync"),
                "setGameStatus already syncs SREGameWorldComponent; initializeGame must not call sync() again");
        var setStatus = calls("cca/SREGameWorldComponent", "setGameStatus");
        inOrder(setStatus, "SRERoleWorldComponent.sync", "SREGameWorldComponent.sync");
    }
}
