package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.game.GameSession.Phase;
import io.wifi.starrailexpress.util.Scheduler;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

@ApiStatus.Internal
public final class GameLifecycleManager {
    private static volatile GameSession current;
    private static GameSession.Tasks postRoundTasks;
    private static volatile Object generation = new Object();

    static Object serverGeneration() { return generation; }
    static void invalidateServerTasks() { generation = new Object(); }

    private GameLifecycleManager() {}

    static GameSession current() { return current; }

    /** Correlate early record failures even if the storage provider cannot assign its own ID. */
    public static UUID currentRequest(ServerLevel level) {
        GameSession owner = current;
        return owner != null && owner.world == level ? owner.request : null;
    }

    public static GameMode runtime(Level world, GameMode registered) {
        GameSession owner = current;
        return owner != null && owner.world == world && owner.mode == registered && owner.modeSession != null
                ? owner.modeSession.runtime() : registered;
    }

    public static boolean selectionPending(GameMode registered) {
        GameSession owner = current;
        return owner != null && owner.mode == registered && owner.world.getServer().isSameThread()
                && owner.modeSession.runtime() != registered && owner.modeSession.runtime().isRoleSelectionPending();
    }

    public static BooleanSupplier assignmentGuard(Level world) {
        if (!(world instanceof ServerLevel)) return () -> true;
        GameSession owner = current;
        if (owner == null) return () -> current == null;
        Phase phase = owner.phase;
        return () -> current == owner && owner.world == world && owner.phase == phase && phase != Phase.CANCELLED;
    }

    static GameSession.Tasks taskOwner() {
        var round = current;
        return round == null ? null : round.tasks;
    }

    public static void track(Scheduler.ScheduledTask task) {
        var owner = taskOwner();
        if (owner != null) owner.track(task);
    }

    public static void forget(Scheduler.ScheduledTask task) {
        var owner = taskOwner();
        if (owner != null) owner.forget(task);
        if (postRoundTasks != null) postRoundTasks.forget(task);
    }

    static void clearPostRoundTasks() {
        if (postRoundTasks != null) postRoundTasks.cancel();
        postRoundTasks = null;
    }

    static void prepare(ServerLevel world, GameMode mode, int time, Set<UUID> roster) {
        clearPostRoundTasks();
        current = new GameSession(world, mode, time, roster);
        GameUtils.isStartingGame = true;
    }

    static void confirm(GameSession start, GameMode previousMode, int previousTime) {
        start.previousMode = previousMode;
        start.previousTime = previousTime;
        start.task = null;
        start.phase = Phase.STARTING;
    }

    static GameSession beginInitialization(ServerLevel world, SREGameWorldComponent game) {
        if (game.getGameStatus() != GameStatus.STARTING) return null;
        if (current == null) {
            int time = SREGameTimeComponent.KEY.get(world).getResetTime();
            GameUtils.beginStart(world, game.getGameMode(), time);
            confirm(current, game.gameMode, time);
        }
        if (current.world != world || current.phase != Phase.STARTING) return null;
        current.phase = Phase.INITIALIZING;
        return current;
    }

    static void activate(GameSession start) {
        if (current != start || start.phase != Phase.INITIALIZING) return;
        boolean selecting = start.modeSession.runtime().isRoleSelectionPending();
        if (current != start) return;
        start.discardSnapshots();
        start.phase = selecting ? Phase.SELECTING : Phase.ACTIVE;
        GameUtils.isGameStarted = true;
    }

    static void cancel(GameSession start) {
        if (start != current || start.phase == Phase.CANCELLED) return;
        start.phase = Phase.CANCELLED;
        start.cancelTasks();
    }

    static void release() {
        var owner = current;
        try {
            if (owner != null) {
                if (owner.phase == Phase.CLEANING) postRoundTasks = owner.tasks;
                else cancel(owner);
            }
        } finally {
            if (current == owner) {
                current = null;
                GameUtils.isStartingGame = false;
            }
        }
    }

    static boolean canFinish(ServerLevel world) {
        return current == null || (current.world == world && !current.finishing() && current.phase != Phase.CANCELLED);
    }

    private static GameSession activeRound(ServerLevel world, SREGameWorldComponent game) {
        if (current == null) {
            clearPostRoundTasks();
            current = new GameSession(world, game.getGameMode(), 0, null);
            current.phase = Phase.ACTIVE;
        }
        return current;
    }

    static boolean beginStop(ServerLevel world, SREGameWorldComponent game) {
        if (game.getGameStatus() == GameStatus.STOPPING || !canFinish(world)) return false;
        GameSession round = activeRound(world, game);
        if (round.phase != Phase.ACTIVE && round.phase != Phase.SELECTING) return false;
        round.phase = Phase.STOPPING;
        return true;
    }

    static GameSession beginSettlement(ServerLevel world, SREGameWorldComponent game, Cleanup cleanup) {
        if (!canFinish(world)) return null;
        GameSession round = activeRound(world, game);
        if (round.phase != Phase.ACTIVE && round.phase != Phase.SELECTING && round.phase != Phase.STOPPING) return null;
        round.phase = Phase.SETTLING;
        cleanup.run(round.tasks::cancel);
        round.tasks = new GameSession.Tasks();
        return round;
    }

    static void beginCleanup(GameSession round) {
        round.phase = Phase.CLEANING;
        GameUtils.isGameStarted = false;
    }

    public static boolean canPublishReplay(ServerLevel world) {
        GameSession owner = current;
        if (owner == null) return SREGameWorldComponent.KEY.get(world).getGameStatus() == GameStatus.INACTIVE;
        return owner.world == world && owner.phase == Phase.SETTLING && owner.modeSession.runtime().revealFinalRoles();
    }

    static final class Cleanup {
        private Throwable failure;

        void record(Throwable cause) {
            if (failure == null) failure = cause;
            else if (failure != cause) failure.addSuppressed(cause);
        }

        void run(Runnable step) {
            try {
                step.run();
            } catch (RuntimeException | Error cause) {
                record(cause);
            }
        }

        void rethrow() {
            if (failure instanceof RuntimeException exception) throw exception;
            if (failure instanceof Error error) throw error;
        }
    }

    public static final class Selection {
        private final GameSession owner = current;
        private final ServerLevel world;
        private final GameMode mode;
        private boolean committing;
        private boolean completed;

        public Selection(ServerLevel world, GameMode mode) {
            this.world = world;
            this.mode = mode;
        }

        public boolean isCurrent(ServerLevel level) {
            if (world != level || current != owner) return false;
            if (owner != null && (owner.world != level || owner.modeSession.runtime() != mode
                    || owner.phase != (completed ? Phase.ACTIVE : Phase.SELECTING))) return false;
            var game = SREGameWorldComponent.KEY.get(level);
            return runtime(level, game.getGameMode()) == mode && game.getGameStatus() == GameStatus.ACTIVE;
        }

        public boolean accepts(ServerLevel level) { return !committing && isCurrent(level); }

        public void commit(ServerLevel level, Consumer<ServerLevel> assign) {
            if (!accepts(level)) return;
            committing = true;
            try {
                assign.accept(level);
            } catch (RuntimeException | Error failure) {
                if (isCurrent(level)) {
                    try {
                        GameUtils.finalizeGame(level);
                    } catch (RuntimeException | Error cleanupFailure) {
                        if (cleanupFailure != failure) failure.addSuppressed(cleanupFailure);
                    }
                }
                throw failure;
            }
        }

        public boolean complete(List<ServerPlayer> participants) {
            if (!committing || completed || !isCurrent(world)) return false;
            completed = true;
            if (owner != null) {
                owner.setParticipants(participants);
                owner.phase = Phase.ACTIVE;
            }
            return true;
        }
    }
}
