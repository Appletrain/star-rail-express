package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.game.ServerTaskInfoClasses.SchedulerTask;
import io.wifi.starrailexpress.game.ServerTaskInfoClasses.ServerTaskInfo;
import net.minecraft.server.MinecraftServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class GameStartRollbackTest {
    private final UUID participant = UUID.randomUUID();

    @AfterEach
    void reset() {
        GameUtils.resetServerState();
    }

    private void start(ServerTaskInfo first) {
        GameUtils.setForcedReadyPlayers(List.of(participant));
        GameUtils.beginStart(null, null, 100);
        GameUtils.queueResetTask(null, first);
    }

    private static void assertReleased() {
        assertFalse(GameUtils.isStartingGame);
        assertNull(GameUtils.forcedReadyPlayers());
        assertTrue(GameUtils.serverTaskQueue.isEmpty());
    }

    @Test
    void timeoutDisposesOnceAndLateCancellationDoesNotAffectAnIdenticalRetry() {
        var cleanups = new AtomicInteger();
        start(new SchedulerTask(Integer.MAX_VALUE, () -> fail("stalled task fired")) {
            @Override public void onCleanup() { cleanups.incrementAndGet(); }
        });
        var old = GameLifecycleManager.current();
        old.preparingTicks = GameUtils.MAX_PREPARING_TICKS;
        GameUtils.tickResetQueue(null);
        assertReleased();
        assertEquals(1, cleanups.get());
        var replacement = new SchedulerTask(2, () -> fail("early continuation"));
        start(replacement);
        GameUtils.cancelPendingStart(old, null);
        GameUtils.cancelPendingStart(old, new IllegalStateException("late"));
        assertEquals(1, cleanups.get());
        assertTrue(GameUtils.isStartingGame);
        assertTrue(GameUtils.ownsStartTask(replacement));
        assertEquals(List.of(replacement), GameUtils.serverTaskQueue);
    }

    @Test
    void cancellingNonHeadStartLeavesUnrelatedTasksAloneAndAllowsRetry() throws Exception {
        var manual = new SchedulerTask(3, () -> fail("manual reset completed early"));
        GameUtils.serverTaskQueue.add(manual);
        var cancelled = new SchedulerTask(0, () -> fail("cancelled start ran"));
        start(cancelled);
        GameUtils.setForcedReadyPlayers(List.of(UUID.randomUUID()));
        assertEquals(Set.of(participant), GameUtils.forcedReadyPlayers());
        cancelled.cancelled = true;
        GameUtils.tickResetQueue(null);
        assertFalse(GameUtils.isStartingGame);
        assertNull(GameUtils.forcedReadyPlayers());
        assertEquals(List.of(manual), GameUtils.serverTaskQueue);
        assertEquals(2, manual.timeleft);
        start(new SchedulerTask(0, () -> fail("removed start ran")));
        GameUtils.serverTaskQueue.clear();
        GameUtils.tickResetQueue(null);
        assertReleased();
    }

    @Test
    void cancellationFollowsBothHandoffsThroughTheFinalDelay() throws Exception {
        var delay = new SchedulerTask(5, () -> fail("cancelled confirmation ran"));
        var partial = new ServerTaskInfo() {
            @Override public void onFinished() { GameUtils.queueResetTask(this, delay); }
        };
        start(new ServerTaskInfo() {
            @Override public void onFinished() { GameUtils.queueResetTask(this, partial); }
        });
        GameUtils.tickResetQueue(null);
        assertEquals(List.of(partial), GameUtils.serverTaskQueue);
        GameUtils.tickResetQueue(null);
        assertTrue(GameUtils.isStartingGame);
        assertEquals(Set.of(participant), GameUtils.forcedReadyPlayers());
        delay.cancelled = true;
        GameUtils.tickResetQueue(null);
        assertEquals(5, delay.timeleft);
        assertReleased();
    }

    @Test
    void failingResetOrHandoffReleasesStartWithoutSwallowingFailure() throws Exception {
        var failure = new IllegalStateException("reset failed");
        start(new ServerTaskInfo() {
            @Override public boolean onTick(MinecraftServer server) { throw failure; }
        });
        assertSame(failure, assertThrows(IllegalStateException.class, () -> GameUtils.tickResetQueue(null)));
        assertReleased();
        start(new ServerTaskInfo() {
            @Override public void onFinished() {
                GameUtils.queueResetTask(this, new SchedulerTask(0, () -> fail("orphaned continuation ran")));
                throw failure;
            }
        });
        assertSame(failure, assertThrows(IllegalStateException.class, () -> GameUtils.tickResetQueue(null)));
        assertReleased();
    }

    @Test
    void staleContinuationCannotJoinAnotherStartEvenWithIdenticalParameters() throws Exception {
        var previous = new ServerTaskInfo() {};
        start(previous);
        previous.cancelled = true;
        GameUtils.tickResetQueue(null);
        assertReleased();
        var current = new SchedulerTask(4, () -> fail("new start ran early"));
        start(current);
        var stale = new SchedulerTask(0, () -> fail("previous start resumed"));
        GameUtils.queueResetTask(previous, stale);
        GameUtils.tickResetQueue(null);
        assertEquals(List.of(current), GameUtils.serverTaskQueue);
        assertEquals(3, current.timeleft);
        assertEquals(Set.of(participant), GameUtils.forcedReadyPlayers());
    }

    @Test
    void delayedConfirmationFromCancelledRoundCannotClaimTheNextRound() {
        GameUtils.beginStart(null, null, 100);
        var old = GameUtils.startConfirmationTask();
        GameUtils.queueResetTask(null, old);
        old.cancelled = true;
        GameUtils.tickResetQueue(null);
        assertReleased();
        old.onFinished();
        assertReleased();
        start(new ServerTaskInfo() {
            @Override public void onFinished() {
                old.onFinished();
                assertTrue(GameUtils.isStartingGame);
                GameUtils.queueResetTask(this, GameUtils.startConfirmationTask());
            }
        });
        GameUtils.tickResetQueue(null);
        assertEquals(Set.of(participant), GameUtils.forcedReadyPlayers());
        assertEquals(1, GameUtils.serverTaskQueue.size());
        assertEquals(5, ((SchedulerTask) GameUtils.serverTaskQueue.getFirst()).timeleft);
    }

    @Test
    void serverStopDropsWorldDataAndWorkButKeepsAddonRegistrations() throws Exception {
        var calls = new AtomicInteger();
        start(new SchedulerTask(0, calls::incrementAndGet));
        GameUtils.serverAsynTaskLists.add(new SchedulerTask(0, calls::incrementAndGet));
        GameUtils.isGameStarted = true;
        GameUtils.roomToPlayer.put(participant, 2);
        GameUtils.startTime = 12;
        GameUtils.chunksToClearEntitiesDeadline = 13;
        MapManager.last_start_map = "previous";
        int registered = GameUtils.CustomWinnersPredicates.size();
        GameUtils.CustomWinnersPredicates.add(entry -> false);
        try {
            GameUtils.resetServerState();
            GameUtils.tickResetQueue(null);
            assertReleased();
            assertFalse(GameUtils.isGameStarted);
            assertTrue(GameUtils.serverAsynTaskLists.isEmpty());
            assertTrue(GameUtils.roomToPlayer.isEmpty());
            assertEquals(0, GameUtils.startTime);
            assertEquals(0, GameUtils.chunksToClearEntitiesDeadline);
            assertEquals("", MapManager.last_start_map);
            assertEquals(0, calls.get());
            assertEquals(registered + 1, GameUtils.CustomWinnersPredicates.size());
        } finally {
            if (GameUtils.CustomWinnersPredicates.size() > registered) GameUtils.CustomWinnersPredicates.removeLast();
        }
    }
}
