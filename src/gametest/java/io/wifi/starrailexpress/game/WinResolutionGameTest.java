package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.contract.match.GameLifecycleEvents;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import net.exmo.sre.record.MatchRecordStore;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class WinResolutionGameTest implements FabricGameTest {
    private static SREMurderGameMode start(ServerLevel world, ServerPlayer player) {
        var mode = new SREMurderGameMode(SRE.id("settlement_probe"), 100, 1) {
            @Override public void beforeInitializeGame(ServerLevel w, SREGameWorldComponent g, List<ServerPlayer> roster) {}
            @Override public void initializeGame(ServerLevel w, SREGameWorldComponent g, List<ServerPlayer> roster) {
                g.addRole(roster.getFirst(), TMMRoles.CIVILIAN, false);
            }
        };
        GameUtils.setForcedReadyPlayers(List.of(player.getUUID()));
        GameUtils.trueStartGame(world, mode, 100);
        GameUtils.initializeGame(world);
        return mode;
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void recursiveStopsAndThrowingGate(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previous = game.gameMode;
        var round = SREGameRoundEndComponent.KEY.get(world);
        var trace = new ArrayList<String>();
        var checking = new AtomicBoolean();
        var injected = new IllegalStateException("pre-stop rejection");
        var throwsOnce = new AtomicBoolean(true);
        GameLifecycleEvents.ALLOW_STOP.register((level, id) -> {
            if (checking.get()) {
                trace.add("allow");
                GameUtils.stopGame(level);
                GameUtils.finalizeGame(level);
            }
            return true;
        });
        GameLifecycleEvents.BEFORE_STOP.register(level -> {
            if (!checking.get()) return;
            trace.add("before");
            GameUtils.requestEnd(level, RoundOutcome.faction(WinStatus.KILLERS));
            if (throwsOnce.getAndSet(false)) throw injected;
        });
        OnGameEnd.EVENT.register((level, state) -> {
            if (checking.get()) trace.add("end");
        });
        GameLifecycleEvents.AFTER_WIN_STATS.register(level -> {
            if (checking.get()) trace.add("stats");
        });
        GameLifecycleEvents.FINALIZE_ROUND.register((level, scope) -> {
            if (checking.get()) {
                trace.add("finalize");
                GameUtils.finalizeGame(level);
                scope.onFinish(completed -> GameUtils.finalizeGame(level));
            }
            return true;
        });
        try (var actor = new LifecycleGameTest.TestPlayer(world, "recursive_end")) {
            var mode = start(world, actor);
            checking.set(true);
            try {
                GameUtils.requestEnd(world, RoundOutcome.faction(WinStatus.PASSENGERS));
                helper.fail("Pre-stop error lost");
            } catch (RuntimeException actual) {
                if (actual != injected) throw actual;
            }
            helper.assertTrue(trace.equals(List.of("allow", "before")) && game.getGameStatus() == GameStatus.ACTIVE
                    && round.getWinStatus() == WinStatus.NONE && round.players.isEmpty(), "Premature publication");
            trace.clear();
            // Last player eliminated and the clock expired on the same tick. The timeout has precedence.
            actor.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            SREGameTimeComponent.KEY.get(world).setTime(0);
            mode.tickServerGameLoop(world, game);
            GameUtils.stopGame(world);
            GameUtils.stopGame(world);
            helper.assertTrue(game.getGameStatus() == GameStatus.STOPPING && round.getWinStatus() == WinStatus.TIME,
                    "Wrong winner at timeout " + round.getWinStatus());
            GameUtils.finalizeGame(world);
            GameUtils.finalizeGame(world);
            helper.assertTrue(trace.equals(List.of("allow", "before", "finalize", "end", "stats"))
                    && game.getGameStatus() == GameStatus.INACTIVE, "Reentrant settlement " + trace);
        } finally {
            checking.set(false);
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            game.gameMode = previous;
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void recordAndTaskFailuresReleaseTheSession(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previous = game.gameMode;
        var failure = new IllegalStateException("record failure");
        var checking = new AtomicBoolean();
        var attempts = new AtomicInteger();
        // Preserve the real Lottery provider when present. Its persistence is exercised by patchedWinnersDriveStats.
        boolean realStore = Boolean.getBoolean("sre.testLotteryRecords");
        if (!realStore) {
            MatchRecordStore.install(new MatchRecordStore.Provider() {
                @Override public void beforeBuild(ServerLevel level) {
                    if (!checking.get()) return;
                    attempts.incrementAndGet();
                    throw failure;
                }
            });
        }
        try (var actor = new LifecycleGameTest.TestPlayer(world, "record_once")) {
            for (boolean taskFailure : realStore ? List.of(true) : List.of(true, false)) {
                start(world, actor);
                if (taskFailure) {
                    GameUtils.serverAsynTaskLists.add(new ServerTaskInfoClasses.SchedulerTask(50, () -> {}) {
                        @Override public void onCleanup() { throw failure; }
                    });
                } else checking.set(true);
                GameUtils.requestEnd(world, RoundOutcome.faction(WinStatus.PASSENGERS));
                try {
                    GameUtils.finalizeGame(world);
                    helper.fail("Missing failure");
                } catch (RuntimeException actual) {
                    if (actual != failure) throw actual;
                }
                GameUtils.finalizeGame(world);
                helper.assertTrue(game.getGameStatus() == GameStatus.INACTIVE && game.getRoles().isEmpty()
                        && GameLifecycleManager.current() == null && attempts.get() == (taskFailure ? 0 : 1),
                        "Settlement was retried or failed to release");
                checking.set(false);
            }
            start(world, actor);
            helper.assertTrue(game.getGameStatus() == GameStatus.ACTIVE, "Could not start after settlement failure");
        } finally {
            checking.set(false);
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            game.gameMode = previous;
        }
        helper.succeed();
    }
}
