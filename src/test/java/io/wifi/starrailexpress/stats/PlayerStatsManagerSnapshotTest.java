// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.stats;

import io.wifi.starrailexpress.client.data.ClientPlayerDataCache;
import io.wifi.starrailexpress.client.stats.ClientPlayerStatsCache;
import io.wifi.starrailexpress.game.data.PlayerStatsData;
import io.wifi.starrailexpress.util.PlayerStatsSerializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class PlayerStatsManagerSnapshotTest {

    @Test
    void malformedStatsSurviveDisconnectAndDirtyFlushUntilSuccessfulReload(@TempDir Path dir) throws Exception {
        UUID id = UUID.randomUUID();
        Path file = dir.resolve(id + ".json");
        PlayerStatsManager.pathResolver = ignored -> file;
        var profile = new PlayerStats(id);
        profile.setTotalGamesPlayed(37);
        String json = PlayerStatsSerializer.toJson(profile, 23L);
        String truncated = json.substring(0, json.length() - 1);
        Files.writeString(file, truncated);
        var entry = PlayerStatsManager.entryForTest(id);
        PlayerStatsManager.loadLocal(entry);
        assertFalse(entry.localLoaded);
        assertTrue(entry.localLoadFailed);
        PlayerStatsManager.saveLocalBlocking(entry);
        assertEquals(truncated, Files.readString(file));
        entry.stats.incrementTotalGamesPlayed();
        PlayerStatsManager.flushAllLocalBlocking(null);
        PlayerStatsManager.writeLocal(entry, "{}", Long.MAX_VALUE, 1);
        assertEquals(truncated, Files.readString(file));

        Files.writeString(file, json);
        PlayerStatsManager.loadLocal(entry);
        assertTrue(entry.localLoaded);
        assertFalse(entry.localLoadFailed);
        assertEquals(37, entry.stats.getTotalGamesPlayed());
        entry.stats.incrementTotalGamesPlayed();
        PlayerStatsManager.saveLocalBlocking(entry);
        assertEquals(38, PlayerStatsSerializer.fromJson(Files.readString(file)).getTotalGamesPlayed());
    }

    @AfterEach
    void tearDown() {
        PlayerStatsManager.resetForTest();
        ClientPlayerStatsCache.clear();
        ClientPlayerDataCache.clear();
    }

    @Test
    void reconnectBeforeQueuedDisconnectRetainsDirtyStats(@TempDir Path dir) {
        PlayerStatsManager.pathResolver = id -> dir.resolve(id + ".json");
        var id = UUID.randomUUID();
        var entry = PlayerStatsManager.entryForTest(id);
        PlayerStatsManager.loadLocal(entry);
        entry.stats.incrementTotalGamesPlayed();
        PlayerStatsManager.saveLocalBlocking(entry);
        entry.stats.incrementTotalGamesPlayed();
        var returning = PlayerStatsManager.entryForTest(id);
        assertSame(entry, returning);
        PlayerStatsManager.loadLocal(returning);
        assertTrue(returning.localDirty);
        assertEquals(2, returning.stats.getTotalGamesPlayed());
        PlayerStatsManager.saveLocalBlocking(returning);
        PlayerStatsManager.resetForTest();
        PlayerStatsManager.pathResolver = key -> dir.resolve(key + ".json");
        var loaded = PlayerStatsManager.entryForTest(id);
        PlayerStatsManager.loadLocal(loaded);
        assertEquals(2, loaded.stats.getTotalGamesPlayed());
    }

    @Test
    void sameVersionSerializesOnceAcrossSaveAndSyncAndUpdatesBothClientCaches(@TempDir Path tempDir) {
        var now = new AtomicLong(10_000L);
        var serializeCalls = new AtomicInteger();
        PlayerStatsManager.clock = now::get;
        PlayerStatsManager.pathResolver = uuid -> tempDir.resolve(uuid + ".json");
        PlayerStatsManager.serializer = (stats, updatedAt) -> {
            serializeCalls.incrementAndGet();
            return PlayerStatsSerializer.toJson(stats, updatedAt);
        };

        UUID id = UUID.fromString("11111111-2222-3333-4444-555555555555");
        PlayerStatsManager.Entry entry = PlayerStatsManager.entryForTest(id);
        entry.stats.incrementTotalGamesPlayed();
        entry.stats.incrementTotalWins();
        entry.stats.addPlayTime(120L);

        // 1) Snapshot built once for save, reused for network sync and viewer syncTo
        var saveSnap = PlayerStatsManager.getOrBuildSnapshot(entry);
        var syncSnap = PlayerStatsManager.getOrBuildSnapshot(entry);
        var viewerSnap = PlayerStatsManager.getOrBuildSnapshot(entry);
        assertEquals(1, serializeCalls.get(), "Same stats version must serialize only once");
        assertSame(saveSnap.json(), syncSnap.json());
        assertSame(saveSnap.json(), viewerSnap.json());

        // 2) Both client caches stay consistent when receiving the shared JSON
        ClientPlayerStatsCache.update(id, syncSnap.json());
        ClientPlayerDataCache.update(id, "stats", syncSnap.json(), syncSnap.updatedAt());
        assertEquals(1, ClientPlayerStatsCache.getOrEmpty(id).getTotalGamesPlayed());
        assertEquals(1, ClientPlayerStatsCache.getOrEmpty(id).getTotalWins());
        assertEquals(120L, ClientPlayerStatsCache.getOrEmpty(id).getTotalPlayTime());

        // 3) Blocking save reuses the same snapshot and writes atomically
        PlayerStatsManager.saveLocalBlocking(entry);
        assertEquals(1, serializeCalls.get(), "Blocking save for same version must reuse cached snapshot");
        assertTrue(Files.isRegularFile(tempDir.resolve(id + ".json")));

        // 4) Subsequent disconnect / server stop flush without new mutations must NOT re-serialize
        PlayerStatsManager.saveLocalBlocking(entry);
        PlayerStatsManager.flushAllLocalBlocking(null);
        assertEquals(1, serializeCalls.get(), "Unchanged persisted stats must not re-serialize on stop/disconnect");

        // 5) New mutation invalidates cache and serializes once for the new version
        now.addAndGet(5_000L);
        entry.stats.incrementTotalKills();
        var nextSnap = PlayerStatsManager.getOrBuildSnapshot(entry);
        assertEquals(2, serializeCalls.get());
        assertNotEquals(saveSnap.json(), nextSnap.json());

        // 6) replaceWith (used by downstream mods / reload) also invalidates cache
        PlayerStatsData replaced = PlayerStatsSerializer.fromJson(saveSnap.json());
        replaced.setTotalKills(9);
        entry.stats.replaceWith(replaced);
        var replacedSnap = PlayerStatsManager.getOrBuildSnapshot(entry);
        assertEquals(3, serializeCalls.get());
        assertEquals(9, PlayerStatsSerializer.fromJson(replacedSnap.json()).getTotalKills());
    }

    @Test
    void disconnectReconnectAndServerStopPreservePersistedData(@TempDir Path tempDir) {
        var now = new AtomicLong(50_000L);
        PlayerStatsManager.clock = now::get;
        PlayerStatsManager.pathResolver = uuid -> tempDir.resolve(uuid + ".json");

        UUID id = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
        PlayerStatsManager.Entry first = PlayerStatsManager.entryForTest(id);
        first.stats.incrementTotalGamesPlayed();
        first.stats.incrementTotalKillerWins();
        first.stats.addPlayTime(600L);

        // Simulate server stop flush
        PlayerStatsManager.flushAllLocalBlocking(null);
        PlayerStatsManager.resetForTest();
        PlayerStatsManager.clock = now::get;
        PlayerStatsManager.pathResolver = uuid -> tempDir.resolve(uuid + ".json");

        // Simulate reconnect loading persisted file
        PlayerStatsManager.Entry reconnected = PlayerStatsManager.entryForTest(id);
        PlayerStatsManager.loadLocal(reconnected);
        assertEquals(1, reconnected.stats.getTotalGamesPlayed());
        assertEquals(1, reconnected.stats.getTotalKillerWins());
        assertEquals(600L, reconnected.stats.getTotalPlayTime());
        assertFalse(reconnected.localDirty);
        assertTrue(reconnected.persistedOnDisk);

        // Mutate after reconnect, flush on disconnect, verify persisted
        now.addAndGet(1_000L);
        reconnected.stats.incrementTotalDeaths();
        assertTrue(reconnected.localDirty);
        PlayerStatsManager.saveLocalBlocking(reconnected);
        assertFalse(reconnected.localDirty);

        PlayerStatsManager.resetForTest();
        PlayerStatsManager.pathResolver = uuid -> tempDir.resolve(uuid + ".json");
        PlayerStatsManager.Entry third = PlayerStatsManager.entryForTest(id);
        PlayerStatsManager.loadLocal(third);
        assertEquals(1, third.stats.getTotalDeaths());
        assertEquals(1, third.stats.getTotalKillerWins());
    }

    @Test
    void staggerOffsetsSpreadPlayersAcrossIntervalAndAlignSaveWithSync() {
        Set<Long> offsets = new HashSet<>();
        for (int i = 0; i < 40; i++) {
            UUID id = new UUID(0x12345678L * (i + 1), 0x9E3779B97F4A7C15L * (i + 7));
            long offset = PlayerStatsManager.staggerOffsetMs(id);
            assertTrue(offset >= 0L && offset < PlayerStatsManager.SAVE_INTERVAL_MS);
            offsets.add(offset);
            PlayerStatsManager.Entry entry = PlayerStatsManager.entryForTest(id);
            assertEquals(entry.nextLocalSaveTime, entry.nextClientSyncTime,
                    "Save and client sync for the same player should share the same staggered slot");
        }
        assertTrue(offsets.size() >= 15, "40 players should spread across multiple stagger buckets: " + offsets.size());
    }
}
