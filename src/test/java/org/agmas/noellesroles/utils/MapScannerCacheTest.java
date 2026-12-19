// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.utils;

import io.wifi.starrailexpress.game.MapContentVersion;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class MapScannerCacheTest {

    @AfterEach
    void tearDown() {
        MapScannerManager.clearMemoryCache();
        MapContentVersion.clearServerCaches();
    }

    private static MapScannerManager.ScanContext context(Path worldRoot, String dim, String mapName, String version) {
        return new MapScannerManager.ScanContext(
                worldRoot.toAbsolutePath().normalize().toString(),
                dim,
                mapName,
                0, 60, 0,
                32, 80, 32,
                0, 100, 0,
                32, 120, 32,
                version);
    }

    @Test
    void emptyMapScansOnceOnColdStartAndZeroTimesOnWarmMemoryOrDiskHit(@TempDir Path worldRoot) {
        var coordinator = new MapScannerManager.CacheCoordinator();
        Path cacheFile = worldRoot.resolve("map_scanner_caches/empty_map.cache.json");
        String version = MapContentVersion.resolveVersion(worldRoot, "empty_map");
        var ctx = context(worldRoot, "minecraft:overworld", "empty_map", version);
        var scans = new AtomicInteger();

        assertEquals(MapScannerManager.ScanState.UNSCANNED,
                coordinator.stateOf(ctx.worldId(), ctx.dimensionId()));

        // Cold start: scans once and persists COMPLETE empty v2 cache
        var first = coordinator.loadOrScan(ctx, cacheFile, () -> {
            scans.incrementAndGet();
            return new MapScannerManager.ScanSnapshot(Map.of(), Set.of(), Set.of());
        });
        assertNotNull(first);
        assertTrue(first.taskBlocks().isEmpty());
        assertEquals(1, scans.get());
        assertEquals(MapScannerManager.ScanState.COMPLETE,
                coordinator.stateOf(ctx.worldId(), ctx.dimensionId()));
        assertTrue(Files.isRegularFile(cacheFile));

        // Warm memory hit (e.g., OnTrainAreaHaveReseted right after FullTrainResetTask): 0 scans
        var second = coordinator.loadOrScan(ctx, cacheFile, () -> {
            scans.incrementAndGet();
            return new MapScannerManager.ScanSnapshot(Map.of(), Set.of(), Set.of());
        });
        assertNotNull(second);
        assertTrue(second.taskBlocks().isEmpty());
        assertEquals(1, scans.get());

        // Simulated restart (clear memory cache): warm v2 disk cache hit for empty map -> 0 scans
        coordinator.clear();
        var third = coordinator.loadOrScan(ctx, cacheFile, () -> {
            scans.incrementAndGet();
            return new MapScannerManager.ScanSnapshot(Map.of(), Set.of(), Set.of());
        });
        assertNotNull(third);
        assertTrue(third.taskBlocks().isEmpty());
        assertEquals(1, scans.get());
    }

    @Test
    void nonEmptyMapRestoresExactEntriesAndRejectsLegacyCache(@TempDir Path worldRoot) throws Exception {
        var coordinator = new MapScannerManager.CacheCoordinator();
        Path cacheFile = worldRoot.resolve("map_scanner_caches/station.cache.json");
        Files.createDirectories(cacheFile.getParent());
        // Legacy v1 cache without schemaVersion / status / context must miss
        Files.writeString(cacheFile, "{\"infos\":[],\"minigameIds\":[],\"sabotageMinigameIds\":[]}", StandardCharsets.UTF_8);

        String version = MapContentVersion.resolveVersion(worldRoot, "station");
        var ctx = context(worldRoot, "minecraft:overworld", "station", version);
        BlockPos p1 = new BlockPos(5, 64, 8);
        BlockPos p2 = new BlockPos(12, 70, 16);
        var expected = new MapScannerManager.ScanSnapshot(
                Map.of(p1, 10, p2, 14),
                Set.of("wiring"),
                Set.of("reactor"));
        var scans = new AtomicInteger();

        var loaded = coordinator.loadOrScan(ctx, cacheFile, () -> {
            scans.incrementAndGet();
            return expected;
        });
        assertEquals(1, scans.get());
        assertEquals(expected, loaded);

        // Reload from upgraded v2 disk cache without rescanning
        coordinator.clear();
        var fromDisk = coordinator.loadOrScan(ctx, cacheFile, () -> {
            scans.incrementAndGet();
            return new MapScannerManager.ScanSnapshot(Map.of(), Set.of(), Set.of());
        });
        assertEquals(1, scans.get());
        assertEquals(expected, fromDisk);
    }

    @Test
    void sameSizeRewriteWithPreservedTimestampChangesOnlyTheContentVersion(@TempDir Path worldRoot) throws Exception {
        Path file = worldRoot.resolve("train_maps/express.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\"map\":\"v1\"}");
        var timestamp = Files.getLastModifiedTime(file);
        long size = Files.size(file);
        String initial = MapContentVersion.resolveVersion(worldRoot, "express");

        Files.writeString(file, "{\"map\":\"v2\"}");
        Files.setLastModifiedTime(file, timestamp);
        assertEquals(size, Files.size(file));
        assertEquals(timestamp, Files.getLastModifiedTime(file));
        String edited = MapContentVersion.resolveVersion(worldRoot, "express");
        assertNotEquals(initial, edited);
        assertEquals(edited, MapContentVersion.resolveVersion(worldRoot, "express.json"));

        Files.writeString(file, "{\"map\":\"v1\"}");
        Files.setLastModifiedTime(file, timestamp);
        assertEquals(initial, MapContentVersion.resolveVersion(worldRoot, "express"));
    }

    @Test
    void sameNameMapEditViaConfigChangeOrEditSignalInvalidatesCache(@TempDir Path worldRoot) throws Exception {
        Path mapFile = worldRoot.resolve("train_maps/express.json");
        Files.createDirectories(mapFile.getParent());
        Files.writeString(mapFile, "{\"map\":\"v1\"}", StandardCharsets.UTF_8);

        String v1 = MapContentVersion.resolveVersion(worldRoot, "express");
        var coordinator = new MapScannerManager.CacheCoordinator();
        Path cacheFile = worldRoot.resolve("map_scanner_caches/express.cache.json");
        var scans = new AtomicInteger();

        var ctx1 = context(worldRoot, "minecraft:overworld", "express", v1);
        coordinator.loadOrScan(ctx1, cacheFile, () -> {
            scans.incrementAndGet();
            return new MapScannerManager.ScanSnapshot(Map.of(new BlockPos(1, 64, 1), 10), Set.of(), Set.of());
        });
        assertEquals(1, scans.get());

        // 1) Modify train_maps/express.json content -> SHA-256 changes -> cache miss -> rescans once
        Files.writeString(mapFile, "{\"map\":\"v2\",\"edited\":true}", StandardCharsets.UTF_8);
        String v2 = MapContentVersion.resolveVersion(worldRoot, "express");
        assertNotEquals(v1, v2);
        var ctx2 = context(worldRoot, "minecraft:overworld", "express", v2);
        var updated = coordinator.loadOrScan(ctx2, cacheFile, () -> {
            scans.incrementAndGet();
            return new MapScannerManager.ScanSnapshot(Map.of(new BlockPos(2, 65, 2), 11), Set.of("m1"), Set.of());
        });
        assertEquals(2, scans.get());
        assertEquals(Map.of(new BlockPos(2, 65, 2), 11), updated.taskBlocks());

        // 2) Same-name in-world block edit / re-save (identical JSON) via markMapEdited persists across restarts
        MapContentVersion.markMapEdited(worldRoot, "express");
        MapContentVersion.clearServerCaches();
        String v3 = MapContentVersion.resolveVersion(worldRoot, "express");
        assertNotEquals(v2, v3);
        coordinator.clear();
        var ctx3 = context(worldRoot, "minecraft:overworld", "express", v3);
        coordinator.loadOrScan(ctx3, cacheFile, () -> {
            scans.incrementAndGet();
            return new MapScannerManager.ScanSnapshot(Map.of(new BlockPos(3, 66, 3), 12), Set.of(), Set.of());
        });
        assertEquals(3, scans.get());

        // Warm hit on v3 scans 0 times
        coordinator.clear();
        var warmV3 = coordinator.loadOrScan(ctx3, cacheFile, () -> {
            scans.incrementAndGet();
            return new MapScannerManager.ScanSnapshot(Map.of(), Set.of(), Set.of());
        });
        assertEquals(3, scans.get());
        assertEquals(Map.of(new BlockPos(3, 66, 3), 12), warmV3.taskBlocks());
    }

    @Test
    void failedScanIsNotCachedAndSubsequentRetrySucceeds(@TempDir Path worldRoot) {
        var coordinator = new MapScannerManager.CacheCoordinator();
        Path cacheFile = worldRoot.resolve("map_scanner_caches/flaky.cache.json");
        var ctx = context(worldRoot, "minecraft:overworld", "flaky", "v2:test:0");
        var scans = new AtomicInteger();

        assertThrows(IllegalStateException.class, () -> coordinator.loadOrScan(ctx, cacheFile, () -> {
            scans.incrementAndGet();
            throw new IllegalStateException("chunk timeout");
        }));
        assertEquals(1, scans.get());
        assertEquals(MapScannerManager.ScanState.FAILED, coordinator.stateOf(ctx.worldId(), ctx.dimensionId()));
        assertFalse(Files.exists(cacheFile));

        // Retry scans cleanly and succeeds
        var ok = coordinator.loadOrScan(ctx, cacheFile, () -> {
            scans.incrementAndGet();
            return new MapScannerManager.ScanSnapshot(Map.of(new BlockPos(4, 64, 4), 6), Set.of(), Set.of());
        });
        assertEquals(2, scans.get());
        assertEquals(MapScannerManager.ScanState.COMPLETE, coordinator.stateOf(ctx.worldId(), ctx.dimensionId()));
        assertEquals(Map.of(new BlockPos(4, 64, 4), 6), ok.taskBlocks());
    }

    @Test
    void inFlightRequestsCoalesceAndDimensionsAreIsolated(@TempDir Path worldRoot) {
        var coordinator = new MapScannerManager.CacheCoordinator();
        Path owCache = worldRoot.resolve("map_scanner_caches/shared.cache.json");
        Path netherCache = worldRoot.resolve("map_scanner_caches/shared__minecraft_the_nether.cache.json");
        var owCtx = context(worldRoot, "minecraft:overworld", "shared", "v2:same:0");
        var netherCtx = context(worldRoot, "minecraft:the_nether", "shared", "v2:same:0");
        var scans = new AtomicInteger();

        coordinator.loadOrScan(owCtx, owCache, () -> {
            scans.incrementAndGet();
            // Nested/in-flight request for the exact same context must coalesce instead of scanning again
            assertNull(coordinator.loadOrScan(owCtx, owCache, () -> {
                scans.incrementAndGet();
                return new MapScannerManager.ScanSnapshot(Map.of(), Set.of(), Set.of());
            }));
            return new MapScannerManager.ScanSnapshot(Map.of(new BlockPos(1, 64, 1), 10), Set.of(), Set.of());
        });
        assertEquals(1, scans.get());

        // Different dimension with same map name cannot reuse overworld cache
        assertTrue(coordinator.tryLoad(netherCtx, owCache).isEmpty());
        var netherResult = coordinator.loadOrScan(netherCtx, netherCache, () -> {
            scans.incrementAndGet();
            return new MapScannerManager.ScanSnapshot(Map.of(new BlockPos(9, 64, 9), 24), Set.of(), Set.of());
        });
        assertEquals(2, scans.get());
        assertEquals(Map.of(new BlockPos(9, 64, 9), 24), netherResult.taskBlocks());
    }

    @Test
    void mapScannerEventListenerDoesNotForceRescanEmptyResults() throws Exception {
        ClassNode node = new ClassNode();
        try (var stream = MapScannerCacheTest.class.getResourceAsStream("/org/agmas/noellesroles/utils/MapScanner.class")) {
            assertNotNull(stream);
            new ClassReader(stream).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        for (var method : node.methods) {
            if (method.name.startsWith("lambda$registerMapScanEvent")) {
                for (var insn : method.instructions) {
                    if (insn instanceof MethodInsnNode call) {
                        assertNotEquals("scanAndSaveScannerArea", call.name,
                                "registerMapScanEvent must not force rescan when taskBlocks is empty");
                    }
                }
            }
        }
    }
}
