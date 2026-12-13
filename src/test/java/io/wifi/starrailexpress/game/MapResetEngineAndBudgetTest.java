package io.wifi.starrailexpress.game;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class MapResetEngineAndBudgetTest {
    private static final ResourceKey<Level> OVERWORLD = ResourceKey.create(
            Registries.DIMENSION, ResourceLocation.withDefaultNamespace("overworld"));
    private static final ResourceKey<Level> NETHER = ResourceKey.create(
            Registries.DIMENSION, ResourceLocation.withDefaultNamespace("the_nether"));

    @AfterEach
    void cleanup() {
        ResetTickBudget.resetDefaultsForTesting();
        ChunkSectionPaletteResetEngine.setMaxCacheBytes(ChunkSectionPaletteResetEngine.DEFAULT_MAX_CACHE_BYTES);
        ChunkSectionPaletteResetEngine.invalidateAll();
        ChunkSectionPaletteResetEngine.resetStats();
    }

    @Test
    void destinationChunkBoundarySplittingMatchesNaiveTraversalForPositiveAndNegativeOffsets() {
        int[][] cases = {
                // srcMinX, srcMinY, srcMinZ, srcMaxX, srcMaxY, srcMaxZ, ox, oy, oz
                {0, 64, 0, 15, 79, 15, 0, 0, 0},
                {0, 64, 0, 15, 79, 15, 7, 5, 9},
                {0, 64, 0, 15, 79, 15, -9, -11, -13},
                {-16, -64, -16, -1, -49, -1, 13, -5, 11},
                {3, 10, 5, 12, 20, 14, -20, 7, -18}
        };
        int minBuild = -64;
        int maxBuild = 320;

        for (int[] c : cases) {
            int minX = c[0], minY = c[1], minZ = c[2];
            int maxX = c[3], maxY = c[4], maxZ = c[5];
            int ox = c[6], oy = c[7], oz = c[8];
            int sx = maxX - minX + 1;
            int sz = maxZ - minZ + 1;

            // Build reference naive map: dstPos -> index in states[]
            Map<BlockPos, Integer> naive = new HashMap<>();
            int idx = 0;
            for (int y = minY; y <= maxY; y++) {
                int dy = y + oy;
                if (dy < minBuild || dy >= maxBuild) {
                    idx += sz * sx;
                    continue;
                }
                for (int z = minZ; z <= maxZ; z++) {
                    int dz = z + oz;
                    for (int x = minX; x <= maxX; x++) {
                        int dx = x + ox;
                        naive.put(new BlockPos(dx, dy, dz), idx++);
                    }
                }
            }

            // Simulate chunk/section boundary split traversal
            int rawDstMinX = minX + ox, rawDstMaxX = maxX + ox;
            int rawDstMinY = minY + oy, rawDstMaxY = maxY + oy;
            int rawDstMinZ = minZ + oz, rawDstMaxZ = maxZ + oz;
            int dstMinY = Math.max(minBuild, rawDstMinY);
            int dstMaxY = Math.min(maxBuild - 1, rawDstMaxY);

            Map<BlockPos, Integer> split = new HashMap<>();
            Set<ChunkPos> visitedChunks = new LinkedHashSet<>();
            for (int dcx = rawDstMinX >> 4; dcx <= (rawDstMaxX >> 4); dcx++) {
                int dx0 = Math.max(rawDstMinX, dcx << 4);
                int dx1 = Math.min(rawDstMaxX, (dcx << 4) + 15);
                for (int dcz = rawDstMinZ >> 4; dcz <= (rawDstMaxZ >> 4); dcz++) {
                    int dz0 = Math.max(rawDstMinZ, dcz << 4);
                    int dz1 = Math.min(rawDstMaxZ, (dcz << 4) + 15);
                    visitedChunks.add(new ChunkPos(dcx, dcz));
                    for (int dsy = dstMinY >> 4; dsy <= (dstMaxY >> 4); dsy++) {
                        int dy0 = Math.max(dstMinY, dsy << 4);
                        int dy1 = Math.min(dstMaxY, (dsy << 4) + 15);
                        for (int dy = dy0; dy <= dy1; dy++) {
                            for (int dz = dz0; dz <= dz1; dz++) {
                                for (int dx = dx0; dx <= dx1; dx++) {
                                    BlockPos pos = new BlockPos(dx, dy, dz);
                                    int mappedIdx = ChunkSectionPaletteResetEngine.destinationStateIndex(
                                            dx, dy, dz, rawDstMinX, rawDstMinY, rawDstMinZ, sx, sz);
                                    assertNull(split.put(pos, mappedIdx), "Duplicate visit at " + pos);
                                }
                            }
                        }
                    }
                }
            }

            assertEquals(naive, split, "Chunk/section split mismatch for offset (" + ox + "," + oy + "," + oz + ")");

            var snap = new ChunkSectionPaletteResetEngine.SubBoxSnapshot(
                    minX, minY, minZ, maxX, maxY, maxZ, ox, oy, oz, true, null, List.of(), List.of());
            Set<ChunkPos> collected = new LinkedHashSet<>();
            ChunkSectionPaletteResetEngine.collectDestinationChunks(snap, minBuild, maxBuild, collected);
            assertEquals(visitedChunks, collected, "collectDestinationChunks must match exact chunks touched");
        }
    }

    @Test
    void sharedTickBudgetCapsPhaseDeadlinesAndSignalsExhaustion() {
        AtomicLong clock = new AtomicLong(1_000_000L);
        ResetTickBudget.configureForTesting(clock::get, 5_000_000L, 2_500_000L, 4_000_000L, 2_000_000L);

        ResetTickBudget.beginTick();
        try {
            assertEquals(3_500_000L, ResetTickBudget.phaseDeadlineNs(ResetTickBudget.bakeBudgetNs()));
            assertTrue(ResetTickBudget.hasSharedRemaining());

            // Simulate bake spending 3.0 ms inside the 5.0 ms shared tick.
            clock.addAndGet(3_000_000L);
            // Restore soft budget is 4.0 ms, but shared tick only has 2.0 ms left (deadline 6_000_000L).
            assertEquals(6_000_000L, ResetTickBudget.phaseDeadlineNs(ResetTickBudget.restoreBudgetNs()));
            assertTrue(ResetTickBudget.hasSharedRemaining());

            // Nested tick entry preserves outer shared deadline.
            ResetTickBudget.beginTick();
            try {
                clock.addAndGet(2_100_000L);
                assertFalse(ResetTickBudget.hasSharedRemaining());
            } finally {
                ResetTickBudget.endTick();
            }
            assertNotNull(ResetTickBudget.currentTick());
        } finally {
            ResetTickBudget.endTick();
        }
        assertNull(ResetTickBudget.currentTick());
    }

    @Test
    void chunkLoadWindowEnforcesInFlightLimitPrefetchesReleasesAndRecoversOnTimeout() {
        class FakeChunkBridge implements ResetChunkLoadWindow.ChunkBridge {
            final Set<ChunkPos> loaded = new HashSet<>();
            final Set<ChunkPos> activeTickets = new LinkedHashSet<>();
            final Set<ChunkPos> forcedLoads = new LinkedHashSet<>();
            int maxObservedTickets = 0;
            long tick = 10L;

            @Override
            public Object getLoadedChunk(int cx, int cz) {
                return loaded.contains(new ChunkPos(cx, cz)) ? Boolean.TRUE : null;
            }

            @Override
            public void requestChunk(ChunkPos pos) {
                assertTrue(activeTickets.add(pos), "Duplicate ticket request for " + pos);
                maxObservedTickets = Math.max(maxObservedTickets, activeTickets.size());
            }

            @Override
            public void releaseChunk(ChunkPos pos) {
                assertTrue(activeTickets.remove(pos), "Released unheld ticket " + pos);
            }

            @Override
            public Object forceLoadChunk(int cx, int cz) {
                ChunkPos p = new ChunkPos(cx, cz);
                forcedLoads.add(p);
                loaded.add(p);
                return Boolean.TRUE;
            }

            @Override
            public long currentTick() {
                return tick;
            }
        }

        FakeChunkBridge bridge = new FakeChunkBridge();
        ResetChunkLoadWindow window = new ResetChunkLoadWindow(bridge, 4, 5);

        List<ChunkPos> lookahead = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            lookahead.add(new ChunkPos(i, 0));
        }

        // Required (0,0) + 10 lookahead chunks -> only 4 tickets requested total (0,0 + 1,0 + 2,0 + 3,0).
        assertFalse(window.ensureReady(List.of(new ChunkPos(0, 0)), lookahead));
        assertEquals(4, bridge.activeTickets.size());
        assertEquals(4, bridge.maxObservedTickets);
        assertEquals(1, window.waitTicks());

        // Chunk (0,0) finishes loading -> ensureReady succeeds.
        bridge.loaded.add(new ChunkPos(0, 0));
        assertTrue(window.ensureReady(List.of(new ChunkPos(0, 0)), lookahead));

        // Move window forward to a cross-chunk 2x2 step needing (5,0),(6,0),(5,1),(6,1) while old tickets are held.
        List<ChunkPos> crossChunkReq = List.of(
                new ChunkPos(5, 0), new ChunkPos(6, 0), new ChunkPos(5, 1), new ChunkPos(6, 1));
        assertFalse(window.ensureReady(crossChunkReq, List.of(new ChunkPos(7, 0))));
        assertEquals(Set.copyOf(crossChunkReq), bridge.activeTickets);
        assertEquals(4, bridge.maxObservedTickets);

        // Advance past timeout (5 ticks) -> stalled chunks recover via direct forceLoadChunk.
        bridge.tick += 5;
        assertTrue(window.ensureReady(crossChunkReq, List.of()));
        assertEquals(Set.copyOf(crossChunkReq), bridge.forcedLoads);
        assertEquals(4, window.timeoutFallbacks());

        // Cleanup releases every ticket.
        window.releaseAll();
        assertTrue(bridge.activeTickets.isEmpty());
        assertEquals(0, window.activeTicketCount());
    }

    @Test
    void templateCacheBoundsMemoryProtectsPinnedEntriesAndTracksStats() {
        ChunkSectionPaletteResetEngine.SubBoxSnapshot heavySnap = makeSyntheticSnapshot(4096, 64, 16);
        long singleTemplateBytes = ChunkSectionPaletteResetEngine.estimateTemplateBytes(List.of(heavySnap));
        assertTrue(singleTemplateBytes > 16_384L, "Estimate must include BlockState[] + NBT + resetPoints");

        // Cap cache to fit at most 2 templates.
        long limit = singleTemplateBytes * 2L + 128L;
        ChunkSectionPaletteResetEngine.setMaxCacheBytes(limit);

        var keyA = makeKey(OVERWORLD, "mapA", "v2:h1:0", 0);
        var keyB = makeKey(OVERWORLD, "mapB", "v2:h2:0", 16);
        var keyC = makeKey(OVERWORLD, "mapC", "v2:h3:0", 32);
        var keyD = makeKey(OVERWORLD, "mapD", "v2:h4:0", 48);

        long epoch = ChunkSectionPaletteResetEngine.currentInvalidationEpoch();
        // Publish A and keep it PINNED (simulating active reset in progress).
        var leaseA = ChunkSectionPaletteResetEngine.publishAndPinTemplate(keyA, List.of(heavySnap), epoch, null);
        assertTrue(leaseA.isCached());

        // Publish B and immediately close lease (idle).
        try (var leaseB = ChunkSectionPaletteResetEngine.publishAndPinTemplate(keyB, List.of(heavySnap), epoch, null)) {
            assertTrue(leaseB.isCached());
        }

        // Publish C (idle after close): cache exceeds 2-template cap -> MUST evict idle B, NOT pinned A!
        try (var leaseC = ChunkSectionPaletteResetEngine.publishAndPinTemplate(keyC, List.of(heavySnap), epoch, null)) {
            assertTrue(leaseC.isCached());
            var statsWhilePinned = ChunkSectionPaletteResetEngine.getCacheStats();
            assertEquals(2, statsWhilePinned.pinnedEntries());
            assertEquals(2, statsWhilePinned.currentEntries());
            assertEquals(1, statsWhilePinned.evictions());
        }

        // Verify A is still hot (hit) and B was evicted (miss).
        try (var hitA = ChunkSectionPaletteResetEngine.acquirePinnedTemplate(keyA)) {
            assertNotNull(hitA, "Pinned template A must be protected from eviction");
        }
        assertNull(ChunkSectionPaletteResetEngine.acquirePinnedTemplate(keyB), "Idle LRU template B should be evicted");

        // Publish D while A is still pinned -> C (idle) gets evicted, A survives.
        try (var leaseD = ChunkSectionPaletteResetEngine.publishAndPinTemplate(keyD, List.of(heavySnap), epoch, null)) {
            assertTrue(leaseD.isCached());
        }
        assertNull(ChunkSectionPaletteResetEngine.acquirePinnedTemplate(keyC));

        // Release A, then lower limit below 1 template -> immediate eviction on unpin/limit change.
        leaseA.close();
        var statsBeforeShrink = ChunkSectionPaletteResetEngine.getCacheStats();
        assertEquals(0, statsBeforeShrink.pinnedEntries());
        assertTrue(statsBeforeShrink.currentBytes() <= limit);
        assertTrue(statsBeforeShrink.peakBytes() >= singleTemplateBytes * 2L);
        assertEquals(1L, statsBeforeShrink.hits());
        assertEquals(2L, statsBeforeShrink.misses());
        assertTrue(statsBeforeShrink.hitRate() > 0.3 && statsBeforeShrink.hitRate() < 0.4);

        ChunkSectionPaletteResetEngine.setMaxCacheBytes(singleTemplateBytes);
        var statsAfterShrink = ChunkSectionPaletteResetEngine.getCacheStats();
        assertEquals(1, statsAfterShrink.currentEntries());
        assertTrue(statsAfterShrink.currentBytes() <= singleTemplateBytes);
    }

    @Test
    void templateCacheInvalidatesOnEditAndRejectsStaleInFlightBake() {
        var snap = makeSyntheticSnapshot(128, 8, 4);
        var keyV1 = makeKey(OVERWORLD, "train1", "v2:hashA:0", 0);
        var keyV2 = makeKey(OVERWORLD, "train1", "v2:hashA:1", 0);
        var otherDimKey = makeKey(NETHER, "train_nether", "v2:hashN:0", 0);

        long epochBeforeEdit = ChunkSectionPaletteResetEngine.currentInvalidationEpoch();
        try (var otherDimLease = ChunkSectionPaletteResetEngine.publishAndPinTemplate(
                otherDimKey, List.of(snap), epochBeforeEdit, null)) {
            assertTrue(otherDimLease.isCached());
        }

        // Simulate map edit occurring while a cold bake for keyV1 was in flight.
        ChunkSectionPaletteResetEngine.invalidateDimension(OVERWORLD);
        try (var staleLease = ChunkSectionPaletteResetEngine.publishAndPinTemplate(
                keyV1, List.of(snap), epochBeforeEdit, null)) {
            assertFalse(staleLease.isCached(), "Stale bake started before invalidation must not poison cache");
        }
        assertNull(ChunkSectionPaletteResetEngine.acquirePinnedTemplate(keyV1));

        // Unrelated dimension entry survives OVERWORLD invalidation.
        try (var netherHit = ChunkSectionPaletteResetEngine.acquirePinnedTemplate(otherDimKey)) {
            assertNotNull(netherHit);
        }

        // Fresh bake at new epoch succeeds, and publishing keyV2 replaces unpinned keyV1 of same geometry.
        long epochV1 = ChunkSectionPaletteResetEngine.currentInvalidationEpoch();
        try (var leaseV1 = ChunkSectionPaletteResetEngine.publishAndPinTemplate(keyV1, List.of(snap), epochV1, null)) {
            assertTrue(leaseV1.isCached());
        }
        try (var leaseV2 = ChunkSectionPaletteResetEngine.publishAndPinTemplate(keyV2, List.of(snap), epochV1, null)) {
            assertTrue(leaseV2.isCached());
        }
        assertNull(ChunkSectionPaletteResetEngine.acquirePinnedTemplate(keyV1),
                "Old unpinned version of the same map geometry should be replaced immediately");
        try (var hitV2 = ChunkSectionPaletteResetEngine.acquirePinnedTemplate(keyV2)) {
            assertNotNull(hitV2);
        }
    }

    private static ChunkSectionPaletteResetEngine.TemplateKey makeKey(
            ResourceKey<Level> dim, String mapName, String version, int offsetX) {
        return new ChunkSectionPaletteResetEngine.TemplateKey(
                dim, mapName, version, 0, 64, 0, 15, 79, 15, offsetX, 0, 0);
    }

    private static ChunkSectionPaletteResetEngine.SubBoxSnapshot makeSyntheticSnapshot(
            int stateCount, int nbtEntries, int resetPointCount) {
        BlockState[] states = new BlockState[stateCount];
        CompoundTag tag = new CompoundTag();
        ListTag items = new ListTag();
        for (int i = 0; i < nbtEntries; i++) {
            CompoundTag item = new CompoundTag();
            item.putString("id", "minecraft:paper");
            item.putInt("Slot", i);
            item.put("payload", new IntArrayTag(new int[]{i, i + 1, i + 2, i + 3}));
            items.add(item);
        }
        tag.put("Items", items);
        tag.put("CustomName", StringTag.valueOf("{\"text\":\"Luggage\"}"));
        var bes = List.of(new ChunkSectionPaletteResetEngine.BlockEntitySnapshot(new BlockPos(1, 65, 1), tag));
        List<BlockPos> resetPts = new ArrayList<>(resetPointCount);
        for (int i = 0; i < resetPointCount; i++) {
            resetPts.add(new BlockPos(i, 64, 0));
        }
        return new ChunkSectionPaletteResetEngine.SubBoxSnapshot(
                0, 64, 0, 15, 79, 15, 0, 0, 0, false, states, bes, List.copyOf(resetPts));
    }
}
