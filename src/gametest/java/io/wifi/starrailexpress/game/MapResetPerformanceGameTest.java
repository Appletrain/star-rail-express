package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.content.block.VentHatchBlock;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.index.TMMBlocks;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class MapResetPerformanceGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void coldWarmAndCrossChunkOffsetResetParity(GameTestHelper helper) {
        ServerLevel world = helper.getLevel();
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(world);
        AreasWorldComponent savedAreas = new AreasWorldComponent(world);
        savedAreas.copyMapFrom(areas);
        boolean savedNoReset = areas.areasSettings.noReset;

        // Source template: 32 x 20 x 16 spanning 2 chunks in X and 2 Y-sections (4 sections total).
        BlockPos srcMin = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos srcMax = srcMin.offset(31, 19, 15);
        // Paste area 1: aligned offset (0, +32, 0) inside loaded test chunks.
        BlockPos dstAlignedMin = srcMin.offset(0, 32, 0);
        // Paste area 2: cross-chunk & cross-section offset (+7, +69, +9) crossing X, Y, and Z boundaries.
        BlockPos dstCrossMin = srcMin.offset(7, 69, 9);

        BlockPos chestRel = new BlockPos(15, 14, 15); // sits right on chunk & section boundary in template
        BlockPos ventRel = new BlockPos(16, 15, 7);   // crosses into second source chunk & second Y section
        BlockPos glowRel = new BlockPos(3, 4, 5);     // light-emitting block

        try {
            ChunkSectionPaletteResetEngine.invalidateAll();
            ChunkSectionPaletteResetEngine.resetStats();

            clearBox(world, srcMin, srcMax);
            clearBox(world, dstAlignedMin, dstAlignedMin.offset(31, 19, 15));
            clearBox(world, dstCrossMin, dstCrossMin.offset(31, 19, 15));

            // Populate template blocks, BE NBT, and stateful resettable block.
            for (int x = 0; x <= 31; x++) {
                for (int z = 0; z <= 15; z++) {
                    world.setBlockAndUpdate(srcMin.offset(x, 0, z), Blocks.STONE.defaultBlockState());
                    if ((x + z) % 5 == 0) {
                        world.setBlockAndUpdate(srcMin.offset(x, 16, z), Blocks.OAK_PLANKS.defaultBlockState());
                    }
                }
            }
            BlockPos srcChestPos = srcMin.offset(chestRel);
            world.setBlockAndUpdate(srcChestPos, Blocks.CHEST.defaultBlockState());
            ChestBlockEntity srcChest = (ChestBlockEntity) world.getBlockEntity(srcChestPos);
            helper.assertTrue(srcChest != null, "Template chest missing");
            srcChest.setItem(0, new ItemStack(Items.GOLDEN_APPLE, 7));
            srcChest.setItem(5, new ItemStack(Items.COMPASS, 1));
            srcChest.setChanged();

            BlockPos srcVentPos = srcMin.offset(ventRel);
            world.setBlockAndUpdate(srcVentPos, TMMBlocks.STAINLESS_STEEL_VENT_HATCH.defaultBlockState().setValue(VentHatchBlock.OPEN, true));
            BlockPos srcGlowPos = srcMin.offset(glowRel);
            world.setBlockAndUpdate(srcGlowPos, Blocks.SEA_LANTERN.defaultBlockState());

            // Configure areas for aligned reset.
            areas.mapName = "s2_parity_test";
            areas.areasSettings.noReset = false;
            areas.setResetTemplateArea(new AABB(srcMin.getX(), srcMin.getY(), srcMin.getZ(), srcMax.getX(), srcMax.getY(), srcMax.getZ()));
            areas.setResetPasteArea(new AABB(dstAlignedMin.getX(), dstAlignedMin.getY(), dstAlignedMin.getZ(),
                    dstAlignedMin.getX() + 31, dstAlignedMin.getY() + 19, dstAlignedMin.getZ() + 15));

            // 1) Cold reset: verify constructor does NOT synchronously bake.
            var mode = new SREMurderGameMode(SRE.id("s2_parity"), 100, 0);
            var coldTask = new ServerTaskInfoClasses.FullTrainResetTask(areas, world, mode, 100, false);
            helper.assertTrue(!coldTask.wasTemplateCacheHit(), "Cold start must miss template cache");
            helper.assertTrue(coldTask.progress == 0 && coldTask.totalProgress > 0, "Cold start must defer bake to ticks");
            int prevProgress = 0;
            int coldTicks = 0;
            while (!coldTask.onTick(world.getServer()) && coldTicks < 200) {
                helper.assertTrue(coldTask.progress >= prevProgress, "Cold progress regressed");
                prevProgress = coldTask.progress;
                coldTicks++;
            }
            coldTicks++;
            coldTask.finished = true;
            coldTask.onFinished();
            helper.assertTrue(coldTask.progress == coldTask.totalProgress, "Cold reset did not finish");
            verifyDestinationParity(helper, world, dstAlignedMin, chestRel, ventRel, glowRel);
            helper.assertTrue(GameUtils.resetPoints.contains(dstAlignedMin.offset(ventRel)),
                    "Reset points missing vent hatch after cold reset");

            // 2) Warm reset (same map): mutate destination, verify cache hit and exact restore.
            BlockPos alignedChestPos = dstAlignedMin.offset(chestRel);
            ChestBlockEntity alignedChest = (ChestBlockEntity) world.getBlockEntity(alignedChestPos);
            helper.assertTrue(alignedChest != null, "Aligned chest missing");
            alignedChest.clearContent();
            world.setBlockAndUpdate(dstAlignedMin.offset(glowRel), Blocks.DIRT.defaultBlockState());
            world.setBlockAndUpdate(dstAlignedMin.offset(0, 0, 0), Blocks.AIR.defaultBlockState());

            var warmTask = new ServerTaskInfoClasses.FullTrainResetTask(areas, world, mode, 100, false);
            helper.assertTrue(warmTask.wasTemplateCacheHit(), "Second run on same map must hit template cache");
            int warmTicks = 0;
            while (!warmTask.onTick(world.getServer()) && warmTicks < 200) {
                warmTicks++;
            }
            warmTicks++;
            warmTask.finished = true;
            warmTask.onFinished();
            verifyDestinationParity(helper, world, dstAlignedMin, chestRel, ventRel, glowRel);

            // 3) Cross-chunk & cross-section offset reset: verify every boundary block + BE NBT + resetPoints.
            areas.setResetPasteArea(new AABB(dstCrossMin.getX(), dstCrossMin.getY(), dstCrossMin.getZ(),
                    dstCrossMin.getX() + 31, dstCrossMin.getY() + 19, dstCrossMin.getZ() + 15));
            var crossTask = new ServerTaskInfoClasses.FullTrainResetTask(areas, world, mode, 100, false);
            helper.assertTrue(!crossTask.wasTemplateCacheHit(), "Different offset must not alias previous template");
            int crossTicks = 0;
            while (!crossTask.onTick(world.getServer()) && crossTicks < 200) {
                crossTicks++;
            }
            crossTicks++;
            crossTask.finished = true;
            crossTask.onFinished();
            verifyDestinationParity(helper, world, dstCrossMin, chestRel, ventRel, glowRel);
            helper.assertTrue(GameUtils.resetPoints.contains(dstCrossMin.offset(ventRel)),
                    "Reset points missing vent hatch after cross-chunk offset reset");

            // Run stateful reset on the cross-chunk vent hatch and verify OPEN resets to false.
            var partial = new ServerTaskInfoClasses.OnlySomeBlockResetTask(GameUtils.resetPoints, world, mode, 100, areas);
            partial.shouldStartGame = false;
            int partialTicks = 0;
            while (!partial.onTick(world.getServer()) && partialTicks < 50) {
                partialTicks++;
            }
            partial.finished = true;
            partial.onFinished();
            helper.assertTrue(!world.getBlockState(dstCrossMin.offset(ventRel)).getValue(VentHatchBlock.OPEN),
                    "OnlySomeBlockResetTask must reset vent hatch OPEN=false");

            // Measure naive single-tick baseline vs time-sliced cold reset on the same volume for benchmark record.
            long syncStart = System.nanoTime();
            ChunkSectionPaletteResetEngine.invalidateAll();
            ChunkSectionPaletteResetEngine.getOrBakeTemplate(world, BoundingBox.fromCorners(srcMin, srcMax),
                    new BlockPos(dstCrossMin.getX() - srcMin.getX(), dstCrossMin.getY() - srcMin.getY(), dstCrossMin.getZ() - srcMin.getZ()));
            long syncBakeNs = System.nanoTime() - syncStart;
            SRE.LOGGER.info("[S2-01 BENCH] parity coldTicks={} coldMaxTickMs={} warmTicks={} warmMaxTickMs={} crossTicks={} syncBakeMs={}",
                    coldTicks, fmtMs(coldTask.maxTickNanos()), warmTicks, fmtMs(warmTask.maxTickNanos()),
                    crossTicks, fmtMs(syncBakeNs));
        } finally {
            clearBox(world, srcMin, srcMax);
            clearBox(world, dstAlignedMin, dstAlignedMin.offset(31, 19, 15));
            clearBox(world, dstCrossMin, dstCrossMin.offset(31, 19, 15));
            areas.copyMapFrom(savedAreas);
            areas.areasSettings.noReset = savedNoReset;
            GameUtils.resetServerState();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void mapEditInvalidatesTemplateAndMidResetCancelAllowsCleanRetry(GameTestHelper helper) {
        ServerLevel world = helper.getLevel();
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(world);
        AreasWorldComponent savedAreas = new AreasWorldComponent(world);
        savedAreas.copyMapFrom(areas);
        boolean savedNoReset = areas.areasSettings.noReset;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(world);

        BlockPos origin = helper.absolutePos(new BlockPos(0, 0, 0));
        BlockPos srcMin = new BlockPos((origin.getX() >> 4) << 4, 0, (origin.getZ() >> 4) << 4);
        BlockPos srcMax = srcMin.offset(31, 31, 15); // exact 2x1x2 = 4 sections
        BlockPos dstMin = srcMin.offset(0, 48, 0);
        BlockPos markerRel = new BlockPos(1, 1, 1);

        try {
            ChunkSectionPaletteResetEngine.invalidateAll();
            ChunkSectionPaletteResetEngine.resetStats();

            clearBox(world, srcMin, srcMax);
            clearBox(world, dstMin, dstMin.offset(31, 31, 15));
            world.setBlockAndUpdate(srcMin.offset(markerRel), Blocks.GOLD_BLOCK.defaultBlockState());
            world.setBlockAndUpdate(srcMin.offset(20, 20, 5), Blocks.IRON_BLOCK.defaultBlockState());

            areas.mapName = "s2_edit_cancel_test";
            areas.areasSettings.noReset = false;
            areas.setResetTemplateArea(new AABB(srcMin.getX(), srcMin.getY(), srcMin.getZ(), srcMax.getX(), srcMax.getY(), srcMax.getZ()));
            areas.setResetPasteArea(new AABB(dstMin.getX(), dstMin.getY(), dstMin.getZ(),
                    dstMin.getX() + 31, dstMin.getY() + 31, dstMin.getZ() + 15));

            var mode = new SREMurderGameMode(SRE.id("s2_cancel_retry"), 100, 0);

            // Force 1 section per tick via synthetic clock advancing past soft budget after 1st section.
            AtomicLong fakeClock = new AtomicLong(1_000_000L);
            ResetTickBudget.configureForTesting(() -> fakeClock.addAndGet(10_000_000L), 5_000_000L, 2_500_000L, 4_000_000L, 2_000_000L);

            // 1) Cancel MID-BAKE: must NOT poison cache or leak start lock.
            GameUtils.setForcedReadyPlayers(List.of(UUID.randomUUID()));
            GameUtils.beginStart(world, mode, 100);
            var midBakeTask = new ServerTaskInfoClasses.FullTrainResetTask(areas, world, mode, 100);
            GameUtils.queueResetTask(null, midBakeTask);
            GameUtils.tickResetQueue(world.getServer()); // bakes 1 section out of 4
            helper.assertTrue(midBakeTask.progress == 1 && !midBakeTask.finished,
                    "Expected mid-bake pause at progress=1, got " + midBakeTask.progress);
            midBakeTask.cancelled = true;
            GameUtils.tickResetQueue(world.getServer());
            helper.assertTrue(!GameUtils.isStartingGame && GameUtils.serverTaskQueue.isEmpty(),
                    "Mid-bake cancel must release start lock and queue");
            helper.assertTrue(ChunkSectionPaletteResetEngine.getCacheStats().currentEntries() == 0,
                    "Cancelled partial bake must not populate template cache");
            midBakeTask.onFinished();
            helper.assertTrue(game.getGameStatus() == GameStatus.INACTIVE && GameUtils.serverTaskQueue.isEmpty(),
                    "Stale mid-bake callback must not start game");

            // 2) Let bake complete, then cancel MID-RESTORE: template pinned during restore, unpinned after cancel.
            GameUtils.setForcedReadyPlayers(List.of(UUID.randomUUID()));
            GameUtils.beginStart(world, mode, 100);
            var midRestoreTask = new ServerTaskInfoClasses.FullTrainResetTask(areas, world, mode, 100);
            GameUtils.queueResetTask(null, midRestoreTask);
            for (int i = 0; i < 4; i++) {
                GameUtils.tickResetQueue(world.getServer()); // finishes 4 bake steps
            }
            helper.assertTrue(ChunkSectionPaletteResetEngine.getCacheStats().currentEntries() == 1
                    && ChunkSectionPaletteResetEngine.getCacheStats().pinnedEntries() == 1,
                    "Completed template must be cached and pinned while restoring");
            GameUtils.tickResetQueue(world.getServer()); // 1 restore step
            helper.assertTrue(!midRestoreTask.finished, "Expected mid-restore pause");
            midRestoreTask.cancelled = true;
            GameUtils.tickResetQueue(world.getServer());
            helper.assertTrue(!GameUtils.isStartingGame && ChunkSectionPaletteResetEngine.getCacheStats().pinnedEntries() == 0,
                    "Mid-restore cancel must unpin template and release start lock");

            // 3) Retry hits cache and completes full startup -> STARTING.
            ResetTickBudget.resetDefaultsForTesting();
            GameUtils.setForcedReadyPlayers(List.of(UUID.randomUUID()));
            GameUtils.beginStart(world, mode, 100);
            var retryTask = new ServerTaskInfoClasses.FullTrainResetTask(areas, world, mode, 100);
            helper.assertTrue(retryTask.wasTemplateCacheHit(), "Retry after completed bake should hit cache");
            GameUtils.queueResetTask(null, retryTask);
            for (int tick = 0; tick < 30 && game.getGameStatus() != GameStatus.STARTING; tick++) {
                GameUtils.tickResetQueue(world.getServer());
            }
            helper.assertTrue(game.getGameStatus() == GameStatus.STARTING, "Retry failed to enter STARTING");
            helper.assertTrue(world.getBlockState(dstMin.offset(markerRel)).is(Blocks.GOLD_BLOCK),
                    "Retry did not restore template marker block");
            GameUtils.stopGame(world);

            // 4) Edit template block + MapContentVersion.markMapEdited -> cache invalidates and new block copies.
            world.setBlockAndUpdate(srcMin.offset(markerRel), Blocks.DIAMOND_BLOCK.defaultBlockState());
            MapContentVersion.markMapEdited(world, areas.mapName);
            helper.assertTrue(ChunkSectionPaletteResetEngine.getCacheStats().currentEntries() == 0,
                    "Map edit must invalidate cached templates in dimension");

            var postEditTask = new ServerTaskInfoClasses.FullTrainResetTask(areas, world, mode, 100, false);
            helper.assertTrue(!postEditTask.wasTemplateCacheHit(), "Post-edit reset must miss invalidated cache");
            int editGuard = 0;
            while (!postEditTask.onTick(world.getServer()) && editGuard++ < 200) {}
            helper.assertTrue(editGuard < 200, "Post-edit reset did not finish");
            postEditTask.finished = true;
            postEditTask.onFinished();
            helper.assertTrue(world.getBlockState(dstMin.offset(markerRel)).is(Blocks.DIAMOND_BLOCK),
                    "Post-edit reset must copy updated template block");
        } finally {
            ResetTickBudget.resetDefaultsForTesting();
            GameUtils.stopGame(world);
            clearBox(world, srcMin, srcMax);
            clearBox(world, dstMin, dstMin.offset(31, 31, 15));
            areas.copyMapFrom(savedAreas);
            areas.areasSettings.noReset = savedNoReset;
            GameUtils.resetServerState();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void continuousMapSwitchingBoundsCachePeakBytes(GameTestHelper helper) {
        ServerLevel world = helper.getLevel();
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(world);
        AreasWorldComponent savedAreas = new AreasWorldComponent(world);
        savedAreas.copyMapFrom(areas);
        boolean savedNoReset = areas.areasSettings.noReset;

        BlockPos srcMin = helper.absolutePos(new BlockPos(0, 2, 0));
        BlockPos srcMax = srcMin.offset(31, 31, 31); // 2x2x2 = 8 non-air sections (~132 KiB per template)

        try {
            ChunkSectionPaletteResetEngine.invalidateAll();
            ChunkSectionPaletteResetEngine.resetStats();

            for (int sy = 0; sy < 2; sy++) {
                for (int cx = 0; cx < 2; cx++) {
                    for (int cz = 0; cz < 2; cz++) {
                        world.setBlockAndUpdate(srcMin.offset(cx * 16 + 1, sy * 16 + 1, cz * 16 + 1),
                                Blocks.STONE.defaultBlockState());
                    }
                }
            }

            // Cap cache at 120 KiB (fits at most 2 templates of ~55 KiB each) while switching across 6 distinct maps.
            long capBytes = 120L * 1024L;
            ChunkSectionPaletteResetEngine.setMaxCacheBytes(capBytes);
            areas.areasSettings.noReset = false;
            areas.setResetTemplateArea(new AABB(srcMin.getX(), srcMin.getY(), srcMin.getZ(), srcMax.getX(), srcMax.getY(), srcMax.getZ()));

            long singleTemplateBytes = 0L;
            var mode = new SREMurderGameMode(SRE.id("s2_switch"), 100, 0);
            for (int mapIdx = 0; mapIdx < 6; mapIdx++) {
                areas.mapName = "s2_switch_map_" + mapIdx;
                BlockPos dstMin = srcMin.offset(0, 32, mapIdx);
                areas.setResetPasteArea(new AABB(dstMin.getX(), dstMin.getY(), dstMin.getZ(),
                        dstMin.getX() + 31, dstMin.getY() + 31, dstMin.getZ() + 31));
                var task = new ServerTaskInfoClasses.FullTrainResetTask(areas, world, mode, 100, false);
                int guard = 0;
                while (!task.onTick(world.getServer()) && guard++ < 200) {}
                helper.assertTrue(guard < 200, "Map switch reset did not finish within 200 ticks for mapIdx=" + mapIdx);
                task.finished = true;
                task.onFinished();
                if (mapIdx == 0) {
                    singleTemplateBytes = ChunkSectionPaletteResetEngine.getCacheStats().currentBytes();
                }
            }

            var stats = ChunkSectionPaletteResetEngine.getCacheStats();
            helper.assertTrue(stats.evictions() >= 4, "Continuous map switching must evict idle templates; evictions=" + stats.evictions());
            helper.assertTrue(stats.peakBytes() <= capBytes,
                    "Peak cache bytes exceeded cap: " + stats.peakBytes() + " > " + capBytes);
            helper.assertTrue(stats.currentBytes() <= capBytes,
                    "Current cache bytes exceeded cap: " + stats.currentBytes() + " > " + capBytes);
            helper.assertTrue(stats.pinnedEntries() == 0, "All template pins must be released after completion");
            long unboundedBytes = singleTemplateBytes * 6L;
            SRE.LOGGER.info("[S2-01 BENCH] switch6 singleKiB={} unboundedKiB={} peakKiB={} currentKiB={} evictions={}",
                    String.format(Locale.ROOT, "%.1f", singleTemplateBytes / 1024.0),
                    String.format(Locale.ROOT, "%.1f", unboundedBytes / 1024.0),
                    String.format(Locale.ROOT, "%.1f", stats.peakBytes() / 1024.0),
                    String.format(Locale.ROOT, "%.1f", stats.currentBytes() / 1024.0),
                    stats.evictions());
        } finally {
            ChunkSectionPaletteResetEngine.setMaxCacheBytes(ChunkSectionPaletteResetEngine.DEFAULT_MAX_CACHE_BYTES);
            clearBox(world, srcMin, srcMax);
            for (int mapIdx = 0; mapIdx < 6; mapIdx++) {
                BlockPos dstMin = srcMin.offset(0, 32, mapIdx);
                clearBox(world, dstMin, dstMin.offset(31, 31, 31));
            }
            areas.copyMapFrom(savedAreas);
            areas.areasSettings.noReset = savedNoReset;
            GameUtils.resetServerState();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void thirtyTwoSectionColdVsWarmBenchmark(GameTestHelper helper) {
        ServerLevel world = helper.getLevel();
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(world);
        AreasWorldComponent savedAreas = new AreasWorldComponent(world);
        savedAreas.copyMapFrom(areas);
        boolean savedNoReset = areas.areasSettings.noReset;

        // 4 x 2 x 4 chunks/sections = 64 x 64 x 32 = 32 full non-air sections (131,072 blocks).
        BlockPos origin = helper.absolutePos(new BlockPos(0, 0, 0));
        BlockPos srcMin = new BlockPos((origin.getX() >> 4) << 4, 0, (origin.getZ() >> 4) << 4);
        BlockPos srcMax = srcMin.offset(63, 63, 31);
        BlockPos dstMin = srcMin.offset(0, 80, 0);

        try {
            ChunkSectionPaletteResetEngine.invalidateAll();
            ChunkSectionPaletteResetEngine.resetStats();

            // Populate all 32 sections (every chunk loaded in spawn/test vicinity) with non-air blocks & BEs.
            for (int cx = 0; cx < 4; cx++) {
                for (int cz = 0; cz < 2; cz++) {
                    world.getChunk((srcMin.getX() >> 4) + cx, (srcMin.getZ() >> 4) + cz);
                    for (int sy = 0; sy < 4; sy++) {
                        BlockPos base = srcMin.offset(cx * 16, sy * 16, cz * 16);
                        for (int x = 0; x < 16; x += 2) {
                            for (int z = 0; z < 16; z += 2) {
                                world.setBlock(base.offset(x, 0, z), Blocks.STONE.defaultBlockState(), 2 | 16 | 32);
                            }
                        }
                        world.setBlock(base.offset(1, 1, 1), Blocks.CHEST.defaultBlockState(), 2 | 16 | 32);
                    }
                }
            }

            areas.mapName = "s2_bench_32sec";
            areas.areasSettings.noReset = false;
            areas.setResetTemplateArea(new AABB(srcMin.getX(), srcMin.getY(), srcMin.getZ(), srcMax.getX(), srcMax.getY(), srcMax.getZ()));
            areas.setResetPasteArea(new AABB(dstMin.getX(), dstMin.getY(), dstMin.getZ(),
                    dstMin.getX() + 63, dstMin.getY() + 63, dstMin.getZ() + 31));
            var mode = new SREMurderGameMode(SRE.id("s2_bench"), 100, 0);

            // Baseline: single-tick synchronous bake + apply (approximating pre-S2 constructor + 1-tick burst).
            clearBox(world, dstMin, dstMin.offset(63, 63, 31));
            long baselineBakeStart = System.nanoTime();
            List<ChunkSectionPaletteResetEngine.SubBoxSnapshot> snaps = ChunkSectionPaletteResetEngine.getOrBakeTemplate(
                    world, BoundingBox.fromCorners(srcMin, srcMax), new BlockPos(0, 80, 0));
            long baselineBakeNs = System.nanoTime() - baselineBakeStart;
            long baselineApplyStart = System.nanoTime();
            for (var s : snaps) {
                ChunkSectionPaletteResetEngine.applySubBoxDiff(world, s);
            }
            long baselineApplyNs = System.nanoTime() - baselineApplyStart;

            // S2-01 Cold start: constructor must stay near-zero; baking + restoring spread across ticks.
            ChunkSectionPaletteResetEngine.invalidateAll();
            ChunkSectionPaletteResetEngine.resetStats();
            clearBox(world, dstMin, dstMin.offset(63, 63, 31));

            long ctorStart = System.nanoTime();
            var coldTask = new ServerTaskInfoClasses.FullTrainResetTask(areas, world, mode, 100, false);
            long ctorNs = System.nanoTime() - ctorStart;
            int coldTicks = 0;
            long coldTotalNs = 0L;
            while (!coldTask.onTick(world.getServer()) && coldTicks < 400) {
                coldTicks++;
            }
            coldTicks++;
            coldTask.finished = true;
            coldTask.onFinished();
            coldTotalNs = coldTicks * 50_000_000L; // simulated 20 TPS wall duration

            // S2-01 Warm start: same map re-run (cache hit, diff-only restore).
            world.setBlock(dstMin.offset(0, 0, 0), Blocks.AIR.defaultBlockState(), 2 | 16 | 32);
            long warmStart = System.nanoTime();
            var warmTask = new ServerTaskInfoClasses.FullTrainResetTask(areas, world, mode, 100, false);
            helper.assertTrue(warmTask.wasTemplateCacheHit(), "32-section warm run must hit template cache");
            int warmTicks = 0;
            while (!warmTask.onTick(world.getServer()) && warmTicks < 400) {
                warmTicks++;
            }
            warmTicks++;
            warmTask.finished = true;
            warmTask.onFinished();
            long warmTotalNs = System.nanoTime() - warmStart;

            helper.assertTrue(world.getBlockState(dstMin.offset(0, 0, 0)).is(Blocks.STONE),
                    "32-section warm restore missed mutated corner block");
            var stats = ChunkSectionPaletteResetEngine.getCacheStats();
            SRE.LOGGER.info(
                    "[S2-01 BENCH-32SEC] baselineSyncBakeMs={} baselineSyncApplyMs={} s2CtorMs={} s2ColdTicks={} s2ColdMaxTickMs={} s2ColdWallSec={} s2WarmTicks={} s2WarmMaxTickMs={} s2WarmCpuMs={} cachePeakKiB={}",
                    fmtMs(baselineBakeNs), fmtMs(baselineApplyNs), fmtMs(ctorNs),
                    coldTicks, fmtMs(coldTask.maxTickNanos()), String.format(Locale.ROOT, "%.2f", coldTotalNs / 1_000_000_000.0),
                    warmTicks, fmtMs(warmTask.maxTickNanos()), fmtMs(warmTotalNs),
                    String.format(Locale.ROOT, "%.1f", stats.peakBytes() / 1024.0));
        } finally {
            clearBox(world, srcMin, srcMax);
            clearBox(world, dstMin, dstMin.offset(63, 63, 31));
            areas.copyMapFrom(savedAreas);
            areas.areasSettings.noReset = savedNoReset;
            GameUtils.resetServerState();
        }
        helper.succeed();
    }

    // Other fixtures explicitly reset the whole server generation. Do not share it while tickets are pending.
    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 120, batch = "unloaded_chunk_tickets")
    public void partialResetLoadsUnloadedChunksIncrementallyWithoutSyncBurst(GameTestHelper helper) {
        ServerLevel world = helper.getLevel();
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(world);
        AreasWorldComponent savedAreas = new AreasWorldComponent(world);
        savedAreas.copyMapFrom(areas);
        boolean savedNoReset = areas.areasSettings.noReset;

        // Distant coordinates guaranteed not pre-loaded around the GameTest origin.
        BlockPos distantMin = new BlockPos(16_000, 64, 16_000);
        BlockPos distantMax = distantMin.offset(31, 4, 15); // 2 unloaded chunks: (1000,1000) and (1001,1000)
        ChunkPos c0 = new ChunkPos(distantMin.getX() >> 4, distantMin.getZ() >> 4);
        ChunkPos c1 = new ChunkPos(distantMax.getX() >> 4, distantMax.getZ() >> 4);

        areas.mapName = "s2_unloaded_partial";
        areas.areasSettings.noReset = false;
        areas.setResetTemplateArea(new AABB(distantMin.getX(), distantMin.getY(), distantMin.getZ(),
                distantMax.getX(), distantMax.getY(), distantMax.getZ()));
        areas.setResetPasteArea(new AABB(distantMin.getX(), distantMin.getY(), distantMin.getZ(),
                distantMax.getX(), distantMax.getY(), distantMax.getZ()));

        var mode = new SREMurderGameMode(SRE.id("s2_partial_async"), 100, 0);
        var task = new ServerTaskInfoClasses.OnlySomeBlockResetTask(new ArrayList<>(), world, mode, 100, areas);
        task.shouldStartGame = false;

        // Constructor must NOT synchronously force-load distant chunks.
        helper.assertTrue(world.getChunkSource().getChunkNow(c0.x, c0.z) == null,
                "OnlySomeBlockResetTask constructor must not synchronously load distant chunks");
        helper.assertTrue(task.totalProgress == 2,
                "Expected 2 unloaded chunks tracked in totalProgress, got " + task.totalProgress);

        AtomicInteger prevProgress = new AtomicInteger(0);
        // GameTest runs ticks back-to-back. Give the real chunk workers the same time
        // between polls as a 20 TPS server, retaining the production 100-tick timeout.
        long[] nextPoll = { System.nanoTime() };
        helper.onEachTick(() -> {
            if (task.finished) {
                return;
            }
            // Dedicated servers drain chunk completions between ticks. Sleeping on the
            // GameTest thread alone can starve that queue even when the I/O is done.
            long remaining;
            while ((remaining = nextPoll[0] - System.nanoTime()) > 0) {
                if (!world.getChunkSource().pollTask()) {
                    java.util.concurrent.locks.LockSupport.parkNanos(Math.min(remaining, 1_000_000L));
                }
            }
            nextPoll[0] = System.nanoTime() + 50_000_000L;
            boolean done = task.onTick(world.getServer());
            helper.assertTrue(task.progress >= prevProgress.get(), "Partial reset progress regressed");
            prevProgress.set(task.progress);
            if (done) {
                task.finished = true;
                task.onFinished();
                try {
                    helper.assertTrue(world.getChunkSource().getChunkNow(c0.x, c0.z) != null
                            && world.getChunkSource().getChunkNow(c1.x, c1.z) != null,
                            "Distant chunks should be loaded asynchronously before completion");
                    helper.assertTrue(task.chunkTimeoutFallbacks() == 0,
                            "Async region tickets should load distant chunks without timeout fallback; fallbacks="
                                    + task.chunkTimeoutFallbacks());
                    helper.assertTrue(GameUtils.chunksToClearEntities.contains(c0)
                            && GameUtils.chunksToClearEntities.contains(c1),
                            "Loaded distant chunks must be tracked in chunksToClearEntities");
                } finally {
                    areas.copyMapFrom(savedAreas);
                    GameUtils.resetServerState();
                }
                helper.succeed();
            }
        });
    }

    private static void verifyDestinationParity(
            GameTestHelper helper, ServerLevel world, BlockPos dstMin,
            BlockPos chestRel, BlockPos ventRel, BlockPos glowRel) {
        helper.assertTrue(world.getBlockState(dstMin.offset(0, 0, 0)).is(Blocks.STONE), "Floor stone missing");
        helper.assertTrue(world.getBlockState(dstMin.offset(31, 0, 15)).is(Blocks.STONE), "Far corner stone missing");
        helper.assertTrue(world.getBlockState(dstMin.offset(25, 16, 10)).is(Blocks.OAK_PLANKS), "Upper section plank missing");
        helper.assertTrue(world.getBlockState(dstMin.offset(glowRel)).is(Blocks.SEA_LANTERN), "Light block missing");
        helper.assertTrue(world.getBlockState(dstMin.offset(ventRel)).is(TMMBlocks.STAINLESS_STEEL_VENT_HATCH), "Vent hatch missing");
        helper.assertTrue(world.getBlockState(dstMin.offset(ventRel)).getValue(VentHatchBlock.OPEN), "Vent hatch state mismatch");

        BlockPos dstChestPos = dstMin.offset(chestRel);
        helper.assertTrue(world.getBlockState(dstChestPos).is(Blocks.CHEST), "Destination chest missing");
        ChestBlockEntity dstChest = (ChestBlockEntity) world.getBlockEntity(dstChestPos);
        helper.assertTrue(dstChest != null, "Destination chest BE missing");
        helper.assertTrue(dstChest.getItem(0).is(Items.GOLDEN_APPLE) && dstChest.getItem(0).getCount() == 7,
                "Chest slot 0 NBT mismatch");
        helper.assertTrue(dstChest.getItem(5).is(Items.COMPASS) && dstChest.getItem(5).getCount() == 1,
                "Chest slot 5 NBT mismatch");
    }

    private static void clearBox(ServerLevel world, BlockPos min, BlockPos max) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = min.getY(); y <= max.getY(); y++) {
            for (int z = min.getZ(); z <= max.getZ(); z++) {
                for (int x = min.getX(); x <= max.getX(); x++) {
                    pos.set(x, y, z);
                    if (!world.getBlockState(pos).isAir()) {
                        world.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16 | 32);
                    }
                }
            }
        }
    }

    private static String fmtMs(long nanos) {
        return String.format(Locale.ROOT, "%.3f", nanos / 1_000_000.0);
    }
}
