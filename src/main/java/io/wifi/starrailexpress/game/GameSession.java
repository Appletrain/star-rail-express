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
    Set<UUID> forcedReadyPlayers;
    Set<UUID> participants;
    ServerTaskInfo task;
    volatile Tasks tasks = new Tasks();
    RoundSettlementService settlement;
    GameMode previousMode;
    int previousTime;
    Phase phase = Phase.PREPARING;
    private Set<ServerTaskInfo> existingTasks;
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
        return preparing() && world == level && mode == requestedMode && time == duration
                && (task == null || (task.finished && !task.cancelled));
    }

    void snapshotTasks() {
        existingTasks = Collections.newSetFromMap(new IdentityHashMap<>());
        existingTasks.addAll(GameUtils.serverTaskQueue);
        existingTasks.addAll(GameUtils.serverAsynTaskLists);
    }

    void discardSnapshots() {
        existingTasks = null;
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
        tasks.cancel();
        if (task != null) {
            task.cancelled = true;
            task.onCleanup();
            GameUtils.serverTaskQueue.remove(task);
            task = null;
        }
        if (existingTasks != null) {
            GameUtils.serverTaskQueue.removeIf(this::cancelNewTask);
            GameUtils.serverAsynTaskLists.removeIf(this::cancelNewTask);
            existingTasks = null;
        }
    }

    private boolean cancelNewTask(ServerTaskInfo candidate) {
        if (existingTasks.contains(candidate)) return false;
        candidate.cancelled = true;
        candidate.onCleanup();
        return true;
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
            scheduled.forEach(Scheduler.ScheduledTask::cancel);
            scheduled.clear();
            GameUtils.serverTaskQueue.removeIf(this::cancelOwned);
            GameUtils.serverAsynTaskLists.removeIf(this::cancelOwned);
        }

        private boolean cancelOwned(ServerTaskInfo task) {
            if (task.owner != this) return false;
            task.cancelled = true;
            task.onCleanup();
            return true;
        }

        boolean cancelled() { return cancelled; }
    }
}
