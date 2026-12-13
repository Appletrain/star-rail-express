// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.replay;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.wifi.starrailexpress.api.replay.event.ReplayEventsSavedCallback;
import io.wifi.starrailexpress.api.replay.event.ReplayEventsSavingCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;

public final class ReplayStorage {
    private static final Logger LOGGER = LoggerFactory.getLogger(ReplayStorage.class);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String REPLAY_FILE_NAME = "game_replay.json";
    private static final long[] DEFAULT_RETRY_DELAYS_MS = new long[]{100L, 300L};

    @FunctionalInterface
    interface AtomicFileWriter {
        void writeAtomic(Path targetPath, String json) throws IOException;
    }

    interface CallbackHooks {
        void onSaving(List<ReplayTimelineEvent> events);
        void onSaved(Path path, List<ReplayTimelineEvent> events);
    }

    public record Metrics(
            long enqueuedCount,
            long savedCount,
            long failedCount,
            long retryCount,
            long supersededCount,
            long lastPersistedSequence,
            long lastMainThreadSnapshotNanos,
            long lastSerializeNanos,
            long lastDiskWriteNanos,
            long lastTotalBackgroundNanos,
            long totalMainThreadSnapshotNanos,
            long totalSerializeNanos,
            long totalDiskWriteNanos
    ) {}

    public static final class SupersededSaveException extends IOException {
        private final long sequence;
        private final long newerSequence;

        SupersededSaveException(long sequence, long newerSequence) {
            super("Replay save seq=" + sequence + " was superseded by seq=" + newerSequence);
            this.sequence = sequence;
            this.newerSequence = newerSequence;
        }

        SupersededSaveException(long sequence, long newerSequence, Throwable cause) {
            super("Replay save seq=" + sequence + " failed and was superseded by seq=" + newerSequence, cause);
            this.sequence = sequence;
            this.newerSequence = newerSequence;
        }

        public long sequence() { return sequence; }
        public long newerSequence() { return newerSequence; }
    }

    private static final CallbackHooks DEFAULT_CALLBACKS = new CallbackHooks() {
        @Override
        public void onSaving(List<ReplayTimelineEvent> events) {
            ReplayEventsSavingCallback.EVENT.invoker().onReplayEventsSaving(events);
        }

        @Override
        public void onSaved(Path path, List<ReplayTimelineEvent> events) {
            ReplayEventsSavedCallback.EVENT.invoker().onReplayEventsSaved(path, events);
        }
    };

    private final @Nullable MinecraftServer server;
    private final @Nullable Path explicitPath;
    private final AtomicFileWriter fileWriter;
    private final CallbackHooks callbacks;
    private final @Nullable Executor callbackExecutor;
    private final long[] retryDelaysMs;

    private final Object queueLock = new Object();
    private @Nullable ExecutorService worker;
    private boolean shuttingDown;
    private @Nullable CompletableFuture<Path> lastSubmittedFuture;

    private final AtomicLong nextSequence = new AtomicLong(0L);
    private final AtomicLong latestSubmittedSequence = new AtomicLong(0L);
    private final AtomicLong lastPersistedSequence = new AtomicLong(0L);
    private final Object diskWriteLock = new Object();
    private final Object callbackDrainLock = new Object();
    private final ConcurrentLinkedQueue<Runnable> pendingSavedCallbacks = new ConcurrentLinkedQueue<>();

    private final AtomicLong enqueuedCount = new AtomicLong(0L);
    private final AtomicLong savedCount = new AtomicLong(0L);
    private final AtomicLong failedCount = new AtomicLong(0L);
    private final AtomicLong retryCount = new AtomicLong(0L);
    private final AtomicLong supersededCount = new AtomicLong(0L);
    private final AtomicLong totalMainThreadSnapshotNanos = new AtomicLong(0L);
    private final AtomicLong totalSerializeNanos = new AtomicLong(0L);
    private final AtomicLong totalDiskWriteNanos = new AtomicLong(0L);
    private volatile long lastMainThreadSnapshotNanos;
    private volatile long lastSerializeNanos;
    private volatile long lastDiskWriteNanos;
    private volatile long lastTotalBackgroundNanos;

    public ReplayStorage(MinecraftServer server) {
        this(null, server, ReplayStorage::writeAtomicDefault, DEFAULT_CALLBACKS, null, DEFAULT_RETRY_DELAYS_MS);
    }

    ReplayStorage(
            @Nullable Path explicitPath,
            @Nullable MinecraftServer server,
            @Nullable AtomicFileWriter fileWriter,
            @Nullable CallbackHooks callbacks,
            @Nullable Executor callbackExecutor,
            @Nullable long[] retryDelaysMs
    ) {
        this.explicitPath = explicitPath == null ? null : explicitPath.toAbsolutePath().normalize();
        this.server = server;
        this.fileWriter = fileWriter == null ? ReplayStorage::writeAtomicDefault : fileWriter;
        this.callbacks = callbacks == null ? DEFAULT_CALLBACKS : callbacks;
        this.callbackExecutor = callbackExecutor;
        this.retryDelaysMs = retryDelaysMs == null ? DEFAULT_RETRY_DELAYS_MS : retryDelaysMs.clone();
    }

    public Path replayPath() {
        if (explicitPath != null) {
            return explicitPath;
        }
        Path baseDir = (server != null ? server.getServerDirectory() : FabricLoader.getInstance().getGameDir())
                .toAbsolutePath().normalize();
        return baseDir.resolve(REPLAY_FILE_NAME);
    }

    public Metrics metrics() {
        return new Metrics(
                enqueuedCount.get(),
                savedCount.get(),
                failedCount.get(),
                retryCount.get(),
                supersededCount.get(),
                lastPersistedSequence.get(),
                lastMainThreadSnapshotNanos,
                lastSerializeNanos,
                lastDiskWriteNanos,
                lastTotalBackgroundNanos,
                totalMainThreadSnapshotNanos.get(),
                totalSerializeNanos.get(),
                totalDiskWriteNanos.get()
        );
    }

    /**
     * Snapshots {@code data} and {@code events} on the calling thread, fires
     * {@link ReplayEventsSavingCallback}, and enqueues ordered off-thread JSON serialization and
     * atomic file replacement.
     */
    public CompletableFuture<Path> saveAsync(GameReplayData data, List<ReplayTimelineEvent> events) {
        if (data == null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Replay data must not be null"));
        }
        long mainStart = System.nanoTime();
        Path targetPath = replayPath();
        GameReplayData snapshot = data.snapshot();
        List<ReplayTimelineEvent> immutableEvents = copyEvents(events);
        callbacks.onSaving(immutableEvents);

        CompletableFuture<Path> future = new CompletableFuture<>();
        long sequence;
        ExecutorService exec;
        boolean runSynchronously;
        synchronized (queueLock) {
            sequence = nextSequence.incrementAndGet();
            latestSubmittedSequence.set(sequence);
            lastSubmittedFuture = future;
            runSynchronously = shuttingDown;
            exec = runSynchronously ? null : ensureWorkerLocked();
        }
        enqueuedCount.incrementAndGet();
        long mainElapsed = System.nanoTime() - mainStart;
        lastMainThreadSnapshotNanos = mainElapsed;
        totalMainThreadSnapshotNanos.addAndGet(mainElapsed);

        long enqueuedAtNanos = System.nanoTime();
        if (runSynchronously) {
            executeSaveTask(sequence, targetPath, snapshot, immutableEvents, enqueuedAtNanos, future);
            drainSavedCallbacks();
            return future;
        }
        try {
            exec.execute(() -> {
                try {
                    executeSaveTask(sequence, targetPath, snapshot, immutableEvents, enqueuedAtNanos, future);
                } catch (Throwable fatal) {
                    failedCount.incrementAndGet();
                    future.completeExceptionally(fatal);
                    if (fatal instanceof Error error) {
                        throw error;
                    }
                }
            });
        } catch (RejectedExecutionException rejected) {
            executeSaveTask(sequence, targetPath, snapshot, immutableEvents, enqueuedAtNanos, future);
            drainSavedCallbacks();
        }
        return future;
    }

    /**
     * Synchronous compatibility entry point: enqueues through the same monotonic sequence guard and
     * awaits completion.
     */
    public Path save(GameReplayData data, List<ReplayTimelineEvent> events) throws IOException {
        CompletableFuture<Path> future = saveAsync(data, events);
        try {
            Path saved = future.get();
            if (shouldDrainInline()) {
                drainSavedCallbacks();
            }
            return saved;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while waiting for replay save", interrupted);
        } catch (ExecutionException execution) {
            Throwable cause = execution.getCause();
            if (cause instanceof IOException io) {
                throw io;
            }
            throw new IOException("Failed to save game replay", cause);
        }
    }

    /** Waits for any currently enqueued save to complete and drains pending saved callbacks if on the caller/main thread. */
    public boolean flushPending(long timeout, TimeUnit unit) {
        CompletableFuture<Path> pending;
        synchronized (queueLock) {
            pending = lastSubmittedFuture;
        }
        boolean completed = true;
        if (pending != null && !pending.isDone()) {
            try {
                pending.get(Math.max(1L, timeout), unit);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                completed = false;
            } catch (TimeoutException timeoutException) {
                LOGGER.warn("Timed out waiting for pending game replay save after {} {}", timeout, unit);
                completed = false;
            } catch (ExecutionException ignored) {
                // Already logged inside executeSaveTask.
            }
        }
        if (shouldDrainInline()) {
            drainSavedCallbacks();
        }
        return completed;
    }

    /** Drains all queued writes, shuts down the background worker, and runs any remaining saved callbacks. */
    public boolean flushAndShutdown(long timeout, TimeUnit unit) {
        ExecutorService exec;
        synchronized (queueLock) {
            shuttingDown = true;
            exec = worker;
            if (exec != null) {
                exec.shutdown();
            }
        }
        boolean terminated = true;
        if (exec != null) {
            try {
                if (!exec.awaitTermination(Math.max(1L, timeout), unit)) {
                    LOGGER.warn("Game replay storage worker did not terminate within {} {}; forcing stop", timeout, unit);
                    exec.shutdownNow();
                    terminated = false;
                }
            } catch (InterruptedException interrupted) {
                exec.shutdownNow();
                Thread.currentThread().interrupt();
                terminated = false;
            }
        }
        drainSavedCallbacks();
        return terminated;
    }

    void drainSavedCallbacks() {
        synchronized (callbackDrainLock) {
            Runnable task;
            while ((task = pendingSavedCallbacks.poll()) != null) {
                try {
                    task.run();
                } catch (RuntimeException callbackFailure) {
                    LOGGER.error("ReplayEventsSavedCallback listener failed", callbackFailure);
                }
            }
        }
    }

    private ExecutorService ensureWorkerLocked() {
        if (worker == null) {
            worker = Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(runnable, "sre-replay-storage");
                thread.setDaemon(true);
                return thread;
            });
        }
        return worker;
    }

    private boolean shouldDrainInline() {
        if (callbackExecutor != null) {
            return false;
        }
        return server == null || server.isSameThread();
    }

    private void enqueueSavedCallback(Path targetPath, List<ReplayTimelineEvent> immutableEvents) {
        pendingSavedCallbacks.add(() -> callbacks.onSaved(targetPath, immutableEvents));
        if (callbackExecutor != null) {
            callbackExecutor.execute(this::drainSavedCallbacks);
            return;
        }
        if (server != null) {
            if (server.isSameThread()) {
                drainSavedCallbacks();
            } else {
                server.execute(this::drainSavedCallbacks);
            }
            return;
        }
        drainSavedCallbacks();
    }

    private void executeSaveTask(
            long sequence,
            Path targetPath,
            GameReplayData snapshot,
            List<ReplayTimelineEvent> immutableEvents,
            long enqueuedAtNanos,
            CompletableFuture<Path> future
    ) {
        long persisted = lastPersistedSequence.get();
        if (sequence <= persisted) {
            supersededCount.incrementAndGet();
            future.completeExceptionally(new SupersededSaveException(sequence, persisted));
            return;
        }

        long serializeStart = System.nanoTime();
        String json;
        try {
            json = GSON.toJson(snapshot);
        } catch (RuntimeException failure) {
            failedCount.incrementAndGet();
            LOGGER.error("Failed to serialize game replay seq={}", sequence, failure);
            future.completeExceptionally(new IOException("Failed to serialize game replay", failure));
            return;
        }
        long serializeElapsed = System.nanoTime() - serializeStart;

        int maxAttempts = 1 + retryDelaysMs.length;
        IOException lastError = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            persisted = lastPersistedSequence.get();
            if (sequence <= persisted) {
                supersededCount.incrementAndGet();
                future.completeExceptionally(new SupersededSaveException(sequence, persisted));
                return;
            }
            long latest = latestSubmittedSequence.get();
            if (attempt > 1 && latest > sequence) {
                supersededCount.incrementAndGet();
                LOGGER.warn("Skipping retry #{} for superseded game replay seq={} (latest seq={})",
                        attempt - 1, sequence, latest);
                future.completeExceptionally(new SupersededSaveException(sequence, latest, lastError));
                return;
            }

            long diskStart = System.nanoTime();
            try {
                synchronized (diskWriteLock) {
                    persisted = lastPersistedSequence.get();
                    if (sequence <= persisted) {
                        supersededCount.incrementAndGet();
                        future.completeExceptionally(new SupersededSaveException(sequence, persisted));
                        return;
                    }
                    fileWriter.writeAtomic(targetPath, json);
                    lastPersistedSequence.set(sequence);
                }
                long diskElapsed = System.nanoTime() - diskStart;
                long totalBackgroundElapsed = System.nanoTime() - enqueuedAtNanos;
                lastSerializeNanos = serializeElapsed;
                lastDiskWriteNanos = diskElapsed;
                lastTotalBackgroundNanos = totalBackgroundElapsed;
                totalSerializeNanos.addAndGet(serializeElapsed);
                totalDiskWriteNanos.addAndGet(diskElapsed);
                savedCount.incrementAndGet();
                enqueueSavedCallback(targetPath, immutableEvents);
                LOGGER.info("Game replay saved to {} (seq={}, attempts={}, serialize={}ms, disk={}ms)",
                        targetPath, sequence, attempt,
                        String.format(Locale.ROOT, "%.2f", serializeElapsed / 1_000_000.0),
                        String.format(Locale.ROOT, "%.2f", diskElapsed / 1_000_000.0));
                future.complete(targetPath);
                return;
            } catch (IOException ioError) {
                lastError = ioError;
                if (attempt < maxAttempts) {
                    latest = latestSubmittedSequence.get();
                    if (latest > sequence) {
                        supersededCount.incrementAndGet();
                        LOGGER.warn("Game replay seq={} failed on attempt {} and was superseded by seq={}; dropping retry",
                                sequence, attempt, latest, ioError);
                        future.completeExceptionally(new SupersededSaveException(sequence, latest, ioError));
                        return;
                    }
                    retryCount.incrementAndGet();
                    long delayMs = retryDelaysMs[attempt - 1];
                    LOGGER.warn("Failed to save game replay seq={} on attempt {}/{}; retrying in {}ms",
                            sequence, attempt, maxAttempts, delayMs, ioError);
                    if (delayMs > 0L) {
                        try {
                            Thread.sleep(delayMs);
                        } catch (InterruptedException interrupted) {
                            Thread.currentThread().interrupt();
                            break;
                        }
                    }
                }
            }
        }

        failedCount.incrementAndGet();
        LOGGER.error("Failed to save game replay seq={} after {} attempt(s)", sequence, maxAttempts, lastError);
        future.completeExceptionally(lastError != null ? lastError : new IOException("Failed to save game replay"));
    }

    static void writeAtomicDefault(Path targetPath, String json) throws IOException {
        Path normalized = targetPath.toAbsolutePath().normalize();
        Path parent = normalized.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path tempDir = parent != null ? parent : Path.of(".").toAbsolutePath().normalize();
        Path tempFile = Files.createTempFile(tempDir, normalized.getFileName().toString() + ".", ".tmp");
        try {
            try (BufferedWriter writer = Files.newBufferedWriter(tempFile, StandardCharsets.UTF_8)) {
                writer.write(json);
            }
            try {
                Files.move(tempFile, normalized, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(tempFile, normalized, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tempFile);
        }
    }

    private static List<ReplayTimelineEvent> copyEvents(@Nullable List<ReplayTimelineEvent> events) {
        if (events == null || events.isEmpty()) {
            return List.of();
        }
        return Collections.unmodifiableList(new ArrayList<>(events));
    }
}
