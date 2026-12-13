package io.wifi.starrailexpress.api.replay;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class ReplayStorageAsyncTest {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    @BeforeAll
    static void bootstrapRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static GameReplayData sampleReplay(String team, int playerCount, UUID playerId, boolean won) {
        GameReplayData data = new GameReplayData();
        data.setPlayerCount(playerCount);
        data.setWinningTeam(team);
        data.setWinningPlayer(playerId);
        data.setCivilianPlayers(new ArrayList<>(List.of(playerId)));
        Map<UUID, String> roles = new HashMap<>();
        roles.put(playerId, "starrailexpress:civilian");
        data.setPlayerRoles(roles);
        data.setPlayerResults(Map.of(playerId, won));
        data.addEvent(new GameReplayData.ReplayEvent(
                GameReplayData.EventType.GAME_START, playerId, null, null, "start-" + team));
        return data;
    }

    private static List<ReplayTimelineEvent> sampleEvents(String tag) {
        return List.of(new ReplayTimelineEvent(
                UUID.randomUUID(),
                ReplayEventTypes.EventType.GAME_END,
                1000L,
                100L,
                null,
                null,
                Component.literal(tag),
                false,
                Map.of("tag", tag)
        ));
    }

    private static GameReplayData readJson(Path path) throws IOException {
        return GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), GameReplayData.class);
    }

    private static List<Path> listTempFiles(Path dir) throws IOException {
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.getFileName().toString().endsWith(".tmp")).toList();
        }
    }

    @Test
    void snapshotIsolatesQueuedSerializationFromImmediateMutations(@TempDir Path dir) throws Exception {
        Path replayFile = dir.resolve("game_replay.json");
        CountDownLatch writerStarted = new CountDownLatch(1);
        CountDownLatch releaseWriter = new CountDownLatch(1);
        List<String> callbackOrder = Collections.synchronizedList(new ArrayList<>());

        ReplayStorage storage = new ReplayStorage(
                replayFile,
                null,
                (target, json) -> {
                    writerStarted.countDown();
                    try {
                        assertTrue(releaseWriter.await(5, TimeUnit.SECONDS));
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new IOException(e);
                    }
                    ReplayStorage.writeAtomicDefault(target, json);
                },
                new ReplayStorage.CallbackHooks() {
                    @Override public void onSaving(List<ReplayTimelineEvent> events) {
                        callbackOrder.add("saving:" + events.getFirst().data().get("tag"));
                    }
                    @Override public void onSaved(Path path, List<ReplayTimelineEvent> events) {
                        callbackOrder.add("saved:" + events.getFirst().data().get("tag"));
                    }
                },
                null,
                new long[]{5L, 10L}
        );

        UUID p1 = UUID.randomUUID();
        GameReplayData mutable = sampleReplay("PASSENGERS", 10, p1, true);
        List<ReplayTimelineEvent> mutableEvents = new ArrayList<>(sampleEvents("round-1"));

        CompletableFuture<Path> future = storage.saveAsync(mutable, mutableEvents);
        assertTrue(writerStarted.await(5, TimeUnit.SECONDS));

        // Mutate original objects aggressively while background write is still in flight
        mutable.setWinningTeam("CORRUPTED_MUTATION");
        mutable.setPlayerCount(999);
        mutable.getCivilianPlayers().clear();
        mutable.getPlayerRoles().clear();
        mutable.setPlayerResults(Map.of());
        mutable.addEvent(new GameReplayData.ReplayEvent(GameReplayData.EventType.GAME_END, null, null, null, "mutated"));
        mutableEvents.clear();

        releaseWriter.countDown();
        assertEquals(replayFile.toAbsolutePath().normalize(), future.get(5, TimeUnit.SECONDS));

        GameReplayData onDisk = readJson(replayFile);
        assertEquals("PASSENGERS", onDisk.getWinningTeam());
        assertEquals(10, onDisk.getPlayerCount());
        assertEquals(List.of(p1), onDisk.getCivilianPlayers());
        assertEquals(Map.of(p1, true), onDisk.getPlayerResults());
        assertEquals(1, onDisk.getTimeline().size());
        assertEquals(List.of("saving:round-1", "saved:round-1"), callbackOrder);
        assertTrue(listTempFiles(dir).isEmpty(), "No temporary files may remain after atomic replace");

        ReplayStorage.Metrics metrics = storage.metrics();
        assertEquals(1, metrics.enqueuedCount());
        assertEquals(1, metrics.savedCount());
        assertEquals(0, metrics.failedCount());
        assertEquals(0, metrics.retryCount());
        assertEquals(1, metrics.lastPersistedSequence());
        assertTrue(metrics.lastMainThreadSnapshotNanos() >= 0);
        assertTrue(metrics.lastSerializeNanos() >= 0);
        assertTrue(metrics.lastDiskWriteNanos() >= 0);
        assertTrue(storage.flushAndShutdown(5, TimeUnit.SECONDS));
    }

    @Test
    void fastBackToBackRoundsPreserveOrderingAndNewerRoundWinsOnDisk(@TempDir Path dir) throws Exception {
        Path replayFile = dir.resolve("game_replay.json");
        CountDownLatch round1Writing = new CountDownLatch(1);
        CountDownLatch releaseRound1 = new CountDownLatch(1);
        AtomicInteger writes = new AtomicInteger();
        List<String> callbackOrder = Collections.synchronizedList(new ArrayList<>());

        ReplayStorage storage = new ReplayStorage(
                replayFile,
                null,
                (target, json) -> {
                    int call = writes.incrementAndGet();
                    if (call == 1) {
                        round1Writing.countDown();
                        try {
                            assertTrue(releaseRound1.await(5, TimeUnit.SECONDS));
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            throw new IOException(e);
                        }
                    }
                    ReplayStorage.writeAtomicDefault(target, json);
                },
                new ReplayStorage.CallbackHooks() {
                    @Override public void onSaving(List<ReplayTimelineEvent> events) {
                        callbackOrder.add("saving:" + events.getFirst().data().get("tag"));
                    }
                    @Override public void onSaved(Path path, List<ReplayTimelineEvent> events) {
                        callbackOrder.add("saved:" + events.getFirst().data().get("tag"));
                    }
                },
                null,
                new long[]{5L, 10L}
        );

        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        CompletableFuture<Path> f1 = storage.saveAsync(sampleReplay("ROUND_1", 12, p1, true), sampleEvents("r1"));
        assertTrue(round1Writing.await(5, TimeUnit.SECONDS));
        CompletableFuture<Path> f2 = storage.saveAsync(sampleReplay("ROUND_2", 24, p2, false), sampleEvents("r2"));
        CompletableFuture<Path> f3 = storage.saveAsync(sampleReplay("ROUND_3", 40, p2, true), sampleEvents("r3"));

        releaseRound1.countDown();
        f1.get(5, TimeUnit.SECONDS);
        f2.get(5, TimeUnit.SECONDS);
        f3.get(5, TimeUnit.SECONDS);

        GameReplayData finalDisk = readJson(replayFile);
        assertEquals("ROUND_3", finalDisk.getWinningTeam());
        assertEquals(40, finalDisk.getPlayerCount());
        assertEquals(List.of("saving:r1", "saving:r2", "saving:r3", "saved:r1", "saved:r2", "saved:r3"), callbackOrder);
        assertEquals(3, storage.metrics().savedCount());
        assertEquals(3, storage.metrics().lastPersistedSequence());
        assertTrue(storage.flushAndShutdown(5, TimeUnit.SECONDS));
    }

    @Test
    void transientWriteFailureRetriesAndRecoversWithoutDuplicateCallbacks(@TempDir Path dir) throws Exception {
        Path replayFile = dir.resolve("game_replay.json");
        AtomicInteger attempts = new AtomicInteger();
        List<String> callbackOrder = Collections.synchronizedList(new ArrayList<>());

        ReplayStorage storage = new ReplayStorage(
                replayFile,
                null,
                (target, json) -> {
                    if (attempts.incrementAndGet() < 3) {
                        throw new IOException("simulated transient disk failure #" + attempts.get());
                    }
                    ReplayStorage.writeAtomicDefault(target, json);
                },
                new ReplayStorage.CallbackHooks() {
                    @Override public void onSaving(List<ReplayTimelineEvent> events) {
                        callbackOrder.add("saving:" + events.getFirst().data().get("tag"));
                    }
                    @Override public void onSaved(Path path, List<ReplayTimelineEvent> events) {
                        callbackOrder.add("saved:" + events.getFirst().data().get("tag"));
                    }
                },
                null,
                new long[]{5L, 5L}
        );

        UUID p = UUID.randomUUID();
        Path savedPath = storage.saveAsync(sampleReplay("RETRY_WIN", 16, p, true), sampleEvents("retry")).get(5, TimeUnit.SECONDS);
        assertEquals(replayFile.toAbsolutePath().normalize(), savedPath);
        assertEquals(3, attempts.get());
        assertEquals("RETRY_WIN", readJson(replayFile).getWinningTeam());
        assertEquals(List.of("saving:retry", "saved:retry"), callbackOrder);
        assertEquals(1, storage.metrics().savedCount());
        assertEquals(2, storage.metrics().retryCount());
        assertEquals(0, storage.metrics().failedCount());
        assertTrue(storage.flushAndShutdown(5, TimeUnit.SECONDS));
    }

    @Test
    void permanentWriteFailureSkipsSavedCallbackAndCleansTempFiles(@TempDir Path dir) throws Exception {
        Path replayFile = dir.resolve("game_replay.json");
        AtomicInteger attempts = new AtomicInteger();
        List<String> callbackOrder = Collections.synchronizedList(new ArrayList<>());

        ReplayStorage storage = new ReplayStorage(
                replayFile,
                null,
                (target, json) -> {
                    attempts.incrementAndGet();
                    throw new IOException("disk full");
                },
                new ReplayStorage.CallbackHooks() {
                    @Override public void onSaving(List<ReplayTimelineEvent> events) {
                        callbackOrder.add("saving");
                    }
                    @Override public void onSaved(Path path, List<ReplayTimelineEvent> events) {
                        callbackOrder.add("saved");
                    }
                },
                null,
                new long[]{5L, 5L}
        );

        ExecutionException thrown = assertThrows(ExecutionException.class,
                () -> storage.saveAsync(sampleReplay("FAIL_TEAM", 8, UUID.randomUUID(), false), sampleEvents("fail"))
                        .get(5, TimeUnit.SECONDS));
        assertInstanceOf(IOException.class, thrown.getCause());
        assertEquals(3, attempts.get());
        assertFalse(Files.exists(replayFile));
        assertTrue(listTempFiles(dir).isEmpty());
        assertEquals(List.of("saving"), callbackOrder, "Saved callback must NOT fire after permanent failure");
        assertEquals(0, storage.metrics().savedCount());
        assertEquals(1, storage.metrics().failedCount());
        assertEquals(2, storage.metrics().retryCount());
        assertTrue(storage.flushAndShutdown(5, TimeUnit.SECONDS));
    }

    @Test
    void failedOlderRoundDropsRetryWhenSupersededAndNeverOverwritesNewerRound(@TempDir Path dir) throws Exception {
        Path replayFile = dir.resolve("game_replay.json");
        CountDownLatch round1InAttempt1 = new CountDownLatch(1);
        CountDownLatch failRound1Now = new CountDownLatch(1);
        AtomicInteger round1Attempts = new AtomicInteger();
        List<String> callbackOrder = Collections.synchronizedList(new ArrayList<>());

        ReplayStorage storage = new ReplayStorage(
                replayFile,
                null,
                (target, json) -> {
                    if (json.contains("OLD_ROUND")) {
                        round1Attempts.incrementAndGet();
                        round1InAttempt1.countDown();
                        try {
                            assertTrue(failRound1Now.await(5, TimeUnit.SECONDS));
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                        throw new IOException("transient failure on old round");
                    }
                    ReplayStorage.writeAtomicDefault(target, json);
                },
                new ReplayStorage.CallbackHooks() {
                    @Override public void onSaving(List<ReplayTimelineEvent> events) {
                        callbackOrder.add("saving:" + events.getFirst().data().get("tag"));
                    }
                    @Override public void onSaved(Path path, List<ReplayTimelineEvent> events) {
                        callbackOrder.add("saved:" + events.getFirst().data().get("tag"));
                    }
                },
                null,
                new long[]{20L, 20L}
        );

        UUID p = UUID.randomUUID();
        CompletableFuture<Path> oldFuture = storage.saveAsync(sampleReplay("OLD_ROUND", 10, p, false), sampleEvents("old"));
        assertTrue(round1InAttempt1.await(5, TimeUnit.SECONDS));

        // Enqueue newer round while older round is mid-attempt
        CompletableFuture<Path> newFuture = storage.saveAsync(sampleReplay("NEW_ROUND", 20, p, true), sampleEvents("new"));
        failRound1Now.countDown();

        ExecutionException oldFailure = assertThrows(ExecutionException.class, () -> oldFuture.get(5, TimeUnit.SECONDS));
        assertInstanceOf(ReplayStorage.SupersededSaveException.class, oldFailure.getCause());
        assertEquals(replayFile.toAbsolutePath().normalize(), newFuture.get(5, TimeUnit.SECONDS));

        assertEquals(1, round1Attempts.get(), "Superseded old round must abort retry immediately");
        assertEquals("NEW_ROUND", readJson(replayFile).getWinningTeam(), "Newer round must persist on disk");
        assertEquals(List.of("saving:old", "saving:new", "saved:new"), callbackOrder);
        assertEquals(1, storage.metrics().supersededCount());
        assertEquals(1, storage.metrics().savedCount());
        assertEquals(0, storage.metrics().retryCount());
        assertTrue(storage.flushAndShutdown(5, TimeUnit.SECONDS));
    }

    @Test
    void shutdownFlushesQueuedWritesAndDrainsDeferredMainThreadCallbacks(@TempDir Path dir) throws Exception {
        Path replayFile = dir.resolve("game_replay.json");
        Queue<Runnable> serverMainQueue = new ConcurrentLinkedQueue<>();
        List<String> callbackOrder = Collections.synchronizedList(new ArrayList<>());

        ReplayStorage storage = new ReplayStorage(
                replayFile,
                null,
                (target, json) -> {
                    try {
                        Thread.sleep(30L);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    ReplayStorage.writeAtomicDefault(target, json);
                },
                new ReplayStorage.CallbackHooks() {
                    @Override public void onSaving(List<ReplayTimelineEvent> events) {
                        callbackOrder.add("saving:" + events.getFirst().data().get("tag"));
                    }
                    @Override public void onSaved(Path path, List<ReplayTimelineEvent> events) {
                        callbackOrder.add("saved:" + events.getFirst().data().get("tag"));
                    }
                },
                serverMainQueue::add,
                new long[]{5L}
        );

        UUID p = UUID.randomUUID();
        storage.saveAsync(sampleReplay("SHUTDOWN_R1", 10, p, true), sampleEvents("s1"));
        storage.saveAsync(sampleReplay("SHUTDOWN_R2", 20, p, false), sampleEvents("s2"));

        // Simulate SERVER_STOPPING before server tick loop drains serverMainQueue
        assertTrue(storage.flushAndShutdown(5, TimeUnit.SECONDS));
        assertEquals("SHUTDOWN_R2", readJson(replayFile).getWinningTeam());
        assertEquals(List.of("saving:s1", "saving:s2", "saved:s1", "saved:s2"), callbackOrder);

        // If any stale task left in serverMainQueue executes afterwards, callbacks must NOT fire twice
        Runnable queued;
        while ((queued = serverMainQueue.poll()) != null) {
            queued.run();
        }
        assertEquals(List.of("saving:s1", "saving:s2", "saved:s1", "saved:s2"), callbackOrder);
    }

    @Test
    void saveSyncAndFlushPendingKeepReadYourOwnWritesConsistency(@TempDir Path dir) throws Exception {
        Path replayFile = dir.resolve("game_replay.json");
        ReplayStorage storage = new ReplayStorage(replayFile, null, null, new ReplayStorage.CallbackHooks() {
            @Override public void onSaving(List<ReplayTimelineEvent> events) {}
            @Override public void onSaved(Path path, List<ReplayTimelineEvent> events) {}
        }, null, new long[]{5L});

        UUID p = UUID.randomUUID();
        Path saved = storage.save(sampleReplay("SYNC_TEAM", 14, p, true), sampleEvents("sync"));
        assertEquals(replayFile.toAbsolutePath().normalize(), saved);
        assertEquals("SYNC_TEAM", readJson(replayFile).getWinningTeam());

        // Async followed immediately by flushPending (the GameReplayManager.loadReplay contract)
        storage.saveAsync(sampleReplay("ASYNC_THEN_LOAD", 18, p, false), sampleEvents("async"));
        assertTrue(storage.flushPending(5, TimeUnit.SECONDS));
        assertEquals("ASYNC_THEN_LOAD", readJson(replayFile).getWinningTeam());
        assertTrue(storage.flushAndShutdown(5, TimeUnit.SECONDS));
    }
}
