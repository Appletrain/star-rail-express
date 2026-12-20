package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.game.ServerTaskInfoClasses.ServerTaskInfo;
import io.wifi.starrailexpress.util.Scheduler;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

final class GameSession {
    enum Phase { PREPARING, STARTING, INITIALIZING, SELECTING, ACTIVE, STOPPING, SETTLING, CLEANING, CANCELLED }

    final ServerLevel world;
    final GameMode mode;
    final GameModeSession modeSession;
    final int time;
    final UUID request = UUID.randomUUID();
    final ShopRound shop = new ShopRound();
    boolean checkingStart;
    boolean startResolved;
    int preparingTicks;
    Set<UUID> forcedReadyPlayers;
    Set<UUID> participants;
    ServerTaskInfo task;
    volatile Tasks tasks = new Tasks();
    RoundSettlementService settlement;
    GameMode previousMode;
    int previousTime;
    volatile Phase phase = Phase.PREPARING;
    private final Map<ServerPlayer, GameType> previousPlayerModes = new LinkedHashMap<>();

    GameSession(ServerLevel world, GameMode mode, int time, Set<UUID> forcedReadyPlayers) {
        this.world = world;
        this.mode = mode;
        this.modeSession = mode == null ? null : new GameModeSession(mode.definition());
        this.time = time;
        this.forcedReadyPlayers = forcedReadyPlayers;
    }

    boolean preparing() { return phase == Phase.PREPARING; }
    boolean awaitingInitialization() { return phase == Phase.STARTING || phase == Phase.INITIALIZING; }
    boolean finishing() { return phase == Phase.SETTLING || phase == Phase.CLEANING; }

    void setParticipants(List<ServerPlayer> players) {
        participants = players.stream().map(ServerPlayer::getUUID).collect(Collectors.toUnmodifiableSet());
    }

    boolean acceptsConfirmation(ServerLevel level, GameMode requestedMode, int duration) {
        return preparing() && !checkingStart && world == level && mode == requestedMode && time == duration
                && (task == null || (task.finished && !task.cancelled));
    }

    void discardSnapshots() {
        previousMode = null;
        previousPlayerModes.clear();
    }

    void rememberPlayerMode(ServerPlayer player) {
        previousPlayerModes.put(player, player.gameMode.getGameModeForPlayer());
    }

    void restorePlayerModes(GameLifecycleManager.Cleanup cleanup) {
        previousPlayerModes.forEach((player, mode) -> cleanup.run(() -> player.setGameMode(mode)));
        previousPlayerModes.clear();
    }

    void cancelTasks() {
        var cleanup = new GameLifecycleManager.Cleanup();
        if (task != null) {
            var pending = task;
            task = null;
            GameUtils.serverTaskQueue.remove(pending);
            pending.cancelled = true;
            cleanup.run(pending::dispose);
        }
        cleanup.run(tasks::cancel);
        cleanup.rethrow();
    }

    static final class Tasks {
        private final Set<Scheduler.ScheduledTask> scheduled = Collections.newSetFromMap(new IdentityHashMap<>());
        private volatile boolean cancelled;

        synchronized void track(Scheduler.ScheduledTask task) {
            if (cancelled) task.cancel();
            else scheduled.add(task);
        }

        synchronized void forget(Scheduler.ScheduledTask task) {
            scheduled.remove(task);
        }

        synchronized void cancel() {
            if (cancelled) return;
            cancelled = true;
            var cleanup = new GameLifecycleManager.Cleanup();
            for (var task : List.copyOf(scheduled)) cleanup.run(task::cancel);
            scheduled.clear();
            cancelOwned(GameUtils.serverTaskQueue, cleanup);
            cancelOwned(GameUtils.serverAsynTaskLists, cleanup);
            cleanup.rethrow();
        }

        private void cancelOwned(List<ServerTaskInfo> queue, GameLifecycleManager.Cleanup cleanup) {
            for (var task : List.copyOf(queue)) {
                if (task.owner != this || !queue.remove(task)) continue;
                task.cancelled = true;
                cleanup.run(task::dispose);
            }
        }

        boolean cancelled() { return cancelled; }
    }
}
