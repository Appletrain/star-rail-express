// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.utils.MapScannerManager;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

public class ServerTaskInfoClasses {
    public static abstract class ServerTaskInfo {
        final GameSession.Tasks owner = GameLifecycleManager.taskOwner();
        private final Object server = GameLifecycleManager.serverGeneration();
        private boolean disposed;
        public boolean finished = false;
        public boolean cancelled = false;
        boolean canRun() {
            return !cancelled && !disposed && server == GameLifecycleManager.serverGeneration()
                    && (owner == null || !owner.cancelled());
        }
        String dropReason() {
            if (server != GameLifecycleManager.serverGeneration()) return "previous-server";
            if (owner != null && owner.cancelled()) return "previous-round";
            return disposed ? "disposed" : "cancelled";
        }
        final void dispose() {
            if (disposed) return;
            disposed = true;
            onCleanup();
        }
        public boolean onTick(MinecraftServer server) { return true; }
        public void onFinished() {}
        /** Idempotent resource cleanup hook called on completion, cancellation, failure, or server reset. */
        public void onCleanup() {}
    }

    /** A lease protects memory, not the validity of its contents after an edit. */
    private static final class ResetGuard {
        private final ServerLevel world;
        private final AreasWorldComponent areas;
        private final String name;
        private final String version;
        private final AABB template;
        private final AABB paste;
        private final boolean noReset;
        private long epoch;

        ResetGuard(ServerLevel world, AreasWorldComponent areas) {
            this.world = world;
            this.areas = areas;
            name = areas.mapName;
            version = MapContentVersion.resolveVersion(world, name);
            template = areas.getResetTemplateArea();
            paste = areas.getResetPasteArea();
            noReset = areas.areasSettings.noReset;
            epoch = ChunkSectionPaletteResetEngine.currentInvalidationEpoch();
        }

        private boolean sameMap() {
            return Objects.equals(name, areas.mapName) && noReset == areas.areasSettings.noReset
                    && template.equals(areas.getResetTemplateArea()) && paste.equals(areas.getResetPasteArea());
        }

        boolean current(boolean publishing) {
            if (!sameMap()) return false;
            // All in-world edits bump the epoch. Avoid filesystem stats in the tick loop.
            long now = ChunkSectionPaletteResetEngine.currentInvalidationEpoch();
            if (!publishing && epoch == now) return true;
            if (!version.equals(MapContentVersion.resolveVersion(world, name))) return false;
            epoch = now;
            return true;
        }

        boolean canPublish(ServerTaskInfo task, boolean start, GameMode mode, int time) {
            if (!task.canRun() || (start && !GameUtils.ownsStartTask(task))) return false;
            if (current(true)) return true;
            // A different map/region belongs to a different request. Let the queue cancel
            // this start. An edit to the same map can safely retry under the existing owner.
            if (sameMap() && GameUtils.serverTaskQueue.contains(task)) {
                if (start) {
                    GameUtils.queueResetTask(task, new FullTrainResetTask(areas, world, mode, time));
                } else if (task instanceof FullTrainResetTask) {
                    // Run before a following scan/switch command. A manual partial reset
                    // never grants permission to overwrite the entire paste area.
                    GameUtils.serverTaskQueue.addFirst(new FullTrainResetTask(areas, world, mode, time, false));
                }
            }
            return false;
        }
    }

    public static class FullTrainResetTask extends ServerTaskInfo {
        public ServerLevel resetWorld() { return serverWorld; }
        public int resetProgress() { return progress; }
        public int resetTotal() { return totalProgress; }

        private enum Phase {
            BAKING,
            RESTORING,
            DONE
        }

        private static final int SECTIONS_PER_TICK = 32;
        private static final int MAX_RESTORE_TOTAL_SECTIONS_PER_TICK = 128;
        private static final int MAX_BAKE_NON_AIR_SECTIONS_PER_TICK = 16;
        private static final int MAX_BAKE_TOTAL_SECTIONS_PER_TICK = 128;
        private static final int CHUNK_LOOKAHEAD_STEPS = 16;

        // Fields read by habitrain-core's FullTrainResetTaskAccessor — keep exact names and types.
        int progress = 0;
        private final AreasWorldComponent area;
        int count = 0;
        private final ServerLevel serverWorld;
        public boolean shouldStartGame = true;
        private final GameMode gameMode;
        private final int time;
        BlockPos backupMinPos;
        BlockPos backupMaxPos;
        BoundingBox backupTrainBox;
        BlockPos trainMinPos;
        BlockPos trainMaxPos;
        BoundingBox trainBox;
        int totalProgress = 0;
        BlockPos offsetBlockPos;

        private final ResetGuard guard;
        private final ResetChunkLoadWindow chunkWindow;
        private final Set<BlockPos> collectedResetPoints = new LinkedHashSet<>();
        private final Set<ChunkPos> scratchRequiredChunks = new LinkedHashSet<>();
        private final Set<ChunkPos> scratchLookaheadChunks = new LinkedHashSet<>();

        private final int clampedMinY;
        private final int clampedMaxY;
        private final int minChunkX;
        private final int minChunkZ;
        private final int minSecY;
        private final int chunkZSpan;
        private final int secYSpan;
        private final int totalSections;
        private final ChunkSectionPaletteResetEngine.TemplateKey templateKey;
        private final long bakeEpoch;
        private final boolean cacheHit;

        private Phase phase;
        private ChunkSectionPaletteResetEngine.TemplateLease templateLease;
        private List<ChunkSectionPaletteResetEngine.SubBoxSnapshot> sectionSnapshots;
        private List<ChunkSectionPaletteResetEngine.SubBoxSnapshot> bakingSnapshots;
        private int bakeIndex = 0;
        private int restoreIndex = 0;
        private int restoreProgressBase = 0;
        private long maxTickNs = 0L;

        public FullTrainResetTask(AreasWorldComponent areas, ServerLevel world, GameMode gameMode, int gameStartTime, boolean shouldStartGame) {
            this(areas, world, gameMode, gameStartTime);
            this.shouldStartGame = shouldStartGame;
        }

        public FullTrainResetTask(AreasWorldComponent areas, ServerLevel world, GameMode gameMode, int gameStartTime) {
            if (SREConfig.instance().verboseTrainResetLogs) SRE.LOGGER.info("Resetting train {}", areas.mapName);
            GameUtils.resetPoints.clear();
            this.backupMinPos = BlockPos.containing(areas.getResetTemplateArea().getMinPosition());
            this.backupMaxPos = BlockPos.containing(areas.getResetTemplateArea().getMaxPosition());
            this.backupTrainBox = BoundingBox.fromCorners(backupMinPos, backupMaxPos);
            this.trainMinPos = BlockPos.containing(areas.getResetPasteArea().getMinPosition());
            this.trainMaxPos = trainMinPos.offset(backupTrainBox.getLength());
            this.trainBox = BoundingBox.fromCorners(trainMinPos, trainMaxPos);
            this.offsetBlockPos = new BlockPos(
                    trainBox.minX() - backupTrainBox.minX(),
                    trainBox.minY() - backupTrainBox.minY(),
                    trainBox.minZ() - backupTrainBox.minZ());
            this.area = areas;
            this.serverWorld = world;
            this.gameMode = gameMode;
            this.time = gameStartTime;
            this.guard = new ResetGuard(world, areas);
            this.chunkWindow = new ResetChunkLoadWindow(world);

            if (areas.areasSettings.noReset) {
                this.clampedMinY = 1;
                this.clampedMaxY = 0;
                this.minChunkX = 0;
                this.minChunkZ = 0;
                this.minSecY = 0;
                this.chunkZSpan = 0;
                this.secYSpan = 0;
                this.totalSections = 0;
                this.templateKey = null;
                this.bakeEpoch = 0L;
                this.cacheHit = false;
                this.sectionSnapshots = List.of();
                this.totalProgress = 0;
                this.phase = Phase.DONE;
                return;
            }

            this.clampedMinY = Math.max(world.getMinBuildHeight(), backupTrainBox.minY());
            this.clampedMaxY = Math.min(world.getMaxBuildHeight() - 1, backupTrainBox.maxY());
            if (this.clampedMinY > this.clampedMaxY) {
                this.minChunkX = 0;
                this.minChunkZ = 0;
                this.minSecY = 0;
                this.chunkZSpan = 0;
                this.secYSpan = 0;
                this.totalSections = 0;
                this.templateKey = null;
                this.bakeEpoch = 0L;
                this.cacheHit = false;
                this.sectionSnapshots = List.of();
                this.totalProgress = 0;
                this.phase = Phase.DONE;
                return;
            }

            this.minChunkX = backupTrainBox.minX() >> 4;
            int maxChunkX = backupTrainBox.maxX() >> 4;
            this.minChunkZ = backupTrainBox.minZ() >> 4;
            int maxChunkZ = backupTrainBox.maxZ() >> 4;
            this.minSecY = this.clampedMinY >> 4;
            int maxSecY = this.clampedMaxY >> 4;
            this.chunkZSpan = maxChunkZ - this.minChunkZ + 1;
            this.secYSpan = maxSecY - this.minSecY + 1;
            int chunkXSpan = maxChunkX - this.minChunkX + 1;
            this.totalSections = chunkXSpan * this.chunkZSpan * this.secYSpan;

            this.templateKey = ChunkSectionPaletteResetEngine.TemplateKey.of(world, areas.mapName, backupTrainBox, offsetBlockPos);
            ChunkSectionPaletteResetEngine.TemplateLease hit = ChunkSectionPaletteResetEngine.acquirePinnedTemplate(this.templateKey);
            if (hit != null) {
                this.cacheHit = true;
                this.bakeEpoch = 0L;
                this.templateLease = hit;
                this.sectionSnapshots = hit.snapshots();
                this.restoreProgressBase = 0;
                this.totalProgress = this.sectionSnapshots.size();
                this.phase = this.totalProgress == 0 ? Phase.DONE : Phase.RESTORING;
            } else {
                this.cacheHit = false;
                this.bakeEpoch = ChunkSectionPaletteResetEngine.currentInvalidationEpoch();
                this.bakingSnapshots = new ArrayList<>(this.totalSections);
                this.sectionSnapshots = List.of();
                this.restoreProgressBase = this.totalSections;
                // Cold start spans bake [0..N] + restore [N..2N] for strictly monotonic progress.
                this.totalProgress = this.totalSections * 2;
                this.phase = this.totalSections == 0 ? Phase.DONE : Phase.BAKING;
            }
        }

        public void resetBlock() {
            ResetTickBudget.beginTick();
            try {
                if (guard.current(false)) stepBudgeted();
            } finally {
                ResetTickBudget.endTick();
            }
        }

        private void stepBudgeted() {
            long startNs = ResetTickBudget.nanoTime();
            boolean madeProgress = false;
            if (this.phase == Phase.BAKING) {
                madeProgress = stepBake();
            }
            if (this.phase == Phase.RESTORING) {
                if (!madeProgress || ResetTickBudget.hasSharedRemaining()) {
                    stepRestore(!madeProgress);
                }
            }
            long elapsedNs = Math.max(0L, ResetTickBudget.nanoTime() - startNs);
            if (elapsedNs > this.maxTickNs) {
                this.maxTickNs = elapsedNs;
            }
        }

        private boolean stepBake() {
            long deadlineNs = ResetTickBudget.phaseDeadlineNs(ResetTickBudget.bakeBudgetNs());
            int bakedNonAir = 0;
            int bakedTotal = 0;
            int ox = offsetBlockPos.getX();
            int oy = offsetBlockPos.getY();
            int oz = offsetBlockPos.getZ();
            int perChunkX = this.chunkZSpan * this.secYSpan;

            while (this.bakeIndex < this.totalSections
                    && bakedNonAir < MAX_BAKE_NON_AIR_SECTIONS_PER_TICK
                    && bakedTotal < MAX_BAKE_TOTAL_SECTIONS_PER_TICK) {
                if (bakedTotal > 0 && ResetTickBudget.nanoTime() >= deadlineNs) {
                    break;
                }
                int cxOffset = this.bakeIndex / perChunkX;
                int rem = this.bakeIndex - cxOffset * perChunkX;
                int czOffset = rem / this.secYSpan;
                int syOffset = rem - czOffset * this.secYSpan;
                int cx = this.minChunkX + cxOffset;
                int cz = this.minChunkZ + czOffset;
                int sy = this.minSecY + syOffset;

                LevelChunk srcChunk = serverWorld.getChunkSource().getChunkNow(cx, cz);
                if (srcChunk == null || chunkWindow.activeTicketCount() > 0) {
                    scratchRequiredChunks.clear();
                    scratchRequiredChunks.add(new ChunkPos(cx, cz));
                    populateBakeLookahead(this.bakeIndex + 1, perChunkX);
                    if (!chunkWindow.ensureReady(scratchRequiredChunks, scratchLookaheadChunks)) {
                        break;
                    }
                    srcChunk = serverWorld.getChunkSource().getChunkNow(cx, cz);
                    if (srcChunk == null) {
                        break;
                    }
                }

                int bx0 = Math.max(backupTrainBox.minX(), cx << 4);
                int bx1 = Math.min(backupTrainBox.maxX(), (cx << 4) + 15);
                int bz0 = Math.max(backupTrainBox.minZ(), cz << 4);
                int bz1 = Math.min(backupTrainBox.maxZ(), (cz << 4) + 15);
                int by0 = Math.max(this.clampedMinY, sy << 4);
                int by1 = Math.min(this.clampedMaxY, (sy << 4) + 15);

                ChunkSectionPaletteResetEngine.SubBoxSnapshot snap = ChunkSectionPaletteResetEngine.captureSectionFromChunk(
                        serverWorld, srcChunk, bx0, by0, bz0, bx1, by1, bz1, ox, oy, oz);
                this.bakingSnapshots.add(snap);
                this.bakeIndex++;
                this.progress = this.bakeIndex;
                bakedTotal++;
                if (!snap.allAir) {
                    bakedNonAir++;
                }
            }

            if (this.bakeIndex >= this.totalSections && guard.current(false)) {
                chunkWindow.releaseAll();
                this.templateLease = ChunkSectionPaletteResetEngine.publishAndPinTemplate(
                        this.templateKey, this.bakingSnapshots, this.bakeEpoch, this.serverWorld);
                this.sectionSnapshots = this.templateLease.snapshots();
                this.bakingSnapshots = null;
                this.restoreIndex = 0;
                this.phase = this.sectionSnapshots.isEmpty() ? Phase.DONE : Phase.RESTORING;
            }
            return bakedTotal > 0;
        }

        private void populateBakeLookahead(int startIndex, int perChunkX) {
            scratchLookaheadChunks.clear();
            int end = Math.min(this.totalSections, startIndex + CHUNK_LOOKAHEAD_STEPS * Math.max(1, this.secYSpan));
            for (int i = startIndex; i < end && scratchLookaheadChunks.size() < ResetChunkLoadWindow.DEFAULT_MAX_IN_FLIGHT; i++) {
                int cxOffset = i / perChunkX;
                int rem = i - cxOffset * perChunkX;
                int czOffset = rem / this.secYSpan;
                scratchLookaheadChunks.add(new ChunkPos(this.minChunkX + cxOffset, this.minChunkZ + czOffset));
            }
        }

        private void stepRestore(boolean guaranteeOneStep) {
            long deadlineNs = ResetTickBudget.phaseDeadlineNs(ResetTickBudget.restoreBudgetNs());
            int restoredNonAir = 0;
            int restoredTotal = 0;
            int minBuildHeight = serverWorld.getMinBuildHeight();
            int maxBuildHeight = serverWorld.getMaxBuildHeight();
            int totalSnaps = this.sectionSnapshots.size();

            while (this.restoreIndex < totalSnaps
                    && restoredNonAir < SECTIONS_PER_TICK
                    && restoredTotal < MAX_RESTORE_TOTAL_SECTIONS_PER_TICK) {
                if ((restoredTotal > 0 || !guaranteeOneStep) && ResetTickBudget.nanoTime() >= deadlineNs) {
                    break;
                }
                ChunkSectionPaletteResetEngine.SubBoxSnapshot snap = this.sectionSnapshots.get(this.restoreIndex);
                scratchRequiredChunks.clear();
                ChunkSectionPaletteResetEngine.collectDestinationChunks(snap, minBuildHeight, maxBuildHeight, scratchRequiredChunks);

                if (!areAllChunksLoadedNow(scratchRequiredChunks) || chunkWindow.activeTicketCount() > 0) {
                    populateRestoreLookahead(this.restoreIndex + 1, minBuildHeight, maxBuildHeight);
                    if (!chunkWindow.ensureReady(scratchRequiredChunks, scratchLookaheadChunks)) {
                        break;
                    }
                    if (!areAllChunksLoadedNow(scratchRequiredChunks)) {
                        break;
                    }
                }

                ChunkSectionPaletteResetEngine.applySubBoxDiff(serverWorld, snap);
                if (!snap.resetPoints.isEmpty()) {
                    collectedResetPoints.addAll(snap.resetPoints);
                }
                this.restoreIndex++;
                this.progress = this.restoreProgressBase + this.restoreIndex;
                restoredTotal++;
                if (!snap.allAir) {
                    restoredNonAir++;
                }
            }

            if (this.restoreIndex >= totalSnaps) {
                chunkWindow.releaseAll();
                this.phase = Phase.DONE;
            }
        }

        private boolean areAllChunksLoadedNow(Set<ChunkPos> chunks) {
            var source = serverWorld.getChunkSource();
            for (ChunkPos pos : chunks) {
                if (source.getChunkNow(pos.x, pos.z) == null) {
                    return false;
                }
            }
            return true;
        }

        private void populateRestoreLookahead(int startIndex, int minBuildHeight, int maxBuildHeight) {
            scratchLookaheadChunks.clear();
            int totalSnaps = this.sectionSnapshots.size();
            int end = Math.min(totalSnaps, startIndex + CHUNK_LOOKAHEAD_STEPS);
            for (int i = startIndex; i < end && scratchLookaheadChunks.size() < ResetChunkLoadWindow.DEFAULT_MAX_IN_FLIGHT; i++) {
                ChunkSectionPaletteResetEngine.collectDestinationChunks(
                        this.sectionSnapshots.get(i), minBuildHeight, maxBuildHeight, scratchLookaheadChunks);
            }
        }

        public long maxTickNanos() {
            return this.maxTickNs;
        }

        public boolean wasTemplateCacheHit() {
            return this.cacheHit;
        }

        public int chunkWaitTicks() {
            return this.chunkWindow.waitTicks();
        }

        @Override
        public boolean onTick(MinecraftServer server) {
            if (!canRun()) {
                onCleanup();
                return true;
            }
            if (!guard.current(false)) return true;
            count++;
            if (area.areasSettings.noReset || this.phase == Phase.DONE || this.progress >= this.totalProgress) {
                return true;
            }
            if (count % 10 == 1) {
                int pct = Math.round((this.progress / (float) Math.max(1, this.totalProgress)) * 100f);
                Component msg = Component.translatable("message.sre.reseting", Integer.toString(pct)).withStyle(ChatFormatting.YELLOW);
                for (var p : this.serverWorld.players()) p.displayClientMessage(msg, true);
            }
            stepBudgeted();
            return this.phase == Phase.DONE || this.progress >= this.totalProgress;
        }

        @Override
        public void onFinished() {
            try {
                if (!guard.canPublish(this, shouldStartGame, gameMode, time)) return;
                GameUtils.resetPoints = new ArrayList<>(collectedResetPoints);
                Component doneMsg = Component.translatable("message.sre.reseting", "100").withStyle(ChatFormatting.YELLOW);
                for (var p : this.serverWorld.players()) p.displayClientMessage(doneMsg, true);
                MapScannerManager.loadOrScanAndSaveScannerArea(serverWorld, area);
                if (shouldStartGame) {
                    GameUtils.queueResetTask(this, new OnlySomeBlockResetTask(GameUtils.resetPoints, serverWorld, gameMode, time, this.area));
                }
                MapResetManager.saveArea(serverWorld);
                if (SREConfig.instance().verboseTrainResetLogs) {
                    ChunkSectionPaletteResetEngine.CacheStats stats = ChunkSectionPaletteResetEngine.getCacheStats();
                    SRE.LOGGER.info(
                            "Train reset finished map={} hit={} ticks={} maxTickMs={} waitTicks={} cache={}/{}MiB peak={}MiB entries={} hitRate={}%",
                            area.mapName,
                            cacheHit,
                            count,
                            String.format(Locale.ROOT, "%.2f", maxTickNs / 1_000_000.0),
                            chunkWindow.waitTicks(),
                            String.format(Locale.ROOT, "%.2f", stats.currentMiB()),
                            String.format(Locale.ROOT, "%.2f", stats.maxCacheBytes() / (1024.0 * 1024.0)),
                            String.format(Locale.ROOT, "%.2f", stats.peakMiB()),
                            stats.currentEntries(),
                            String.format(Locale.ROOT, "%.1f", stats.hitRate() * 100.0));
                }
            } finally {
                onCleanup();
            }
        }

        @Override
        public void onCleanup() {
            chunkWindow.releaseAll();
            ChunkSectionPaletteResetEngine.TemplateLease lease = this.templateLease;
            this.templateLease = null;
            if (lease != null) {
                lease.close();
            }
            this.bakingSnapshots = null;
            this.sectionSnapshots = List.of();
            this.collectedResetPoints.clear();
        }
    }

    public static class OnlySomeBlockResetTask extends ServerTaskInfo {
        public ServerLevel resetWorld() { return world; }
        public int resetProgress() { return progress; }
        public int resetTotal() { return totalProgress; }

        private static final int MAX_RESET_PER = 2048;
        private static final int MAX_ENTITY_CLEAR_CHUNKS_PER_TICK = 16;
        private static final int CHUNK_LOOKAHEAD_STEPS = 16;

        ArrayList<BlockPos> blocks;
        // Fields read by habitrain-core's OnlySomeBlockResetTaskAccessor — keep exact names and types.
        int progress = 0;
        int totalProgress = 0;
        int count = 0;
        private final ServerLevel world;
        private final GameMode gameMode;
        private final int time;
        public boolean shouldStartGame = true;
        BlockPos backupMinPos;
        BlockPos backupMaxPos;
        BoundingBox backupTrainBox;
        BlockPos trainMinPos;
        BlockPos trainMaxPos;
        BoundingBox trainBox;
        BlockPos offsetBlockPos;

        private final ResetGuard guard;
        private final ResetChunkLoadWindow chunkWindow;
        private final List<ChunkPos> pendingEntityClearChunks = new ArrayList<>();
        private final Set<ChunkPos> trackedEntityClearChunks = new LinkedHashSet<>();
        private final Set<ChunkPos> scratchRequiredChunks = new LinkedHashSet<>();
        private final Set<ChunkPos> scratchLookaheadChunks = new LinkedHashSet<>();
        private int blockIndex = 0;
        private int clearChunkIndex = 0;
        private long maxTickNs = 0L;

        public OnlySomeBlockResetTask(ArrayList<BlockPos> points, ServerLevel world, GameMode gameMode, int gameStartTime, AreasWorldComponent areas) {
            this.blocks = new ArrayList<>(points);
            if (this.blocks.size() > 1) {
                this.blocks.sort(Comparator.comparingLong(pos -> ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4)));
            }
            this.world = world;
            this.gameMode = gameMode;
            this.time = gameStartTime;
            this.guard = new ResetGuard(world, areas);
            this.chunkWindow = new ResetChunkLoadWindow(world);
            this.backupMinPos = BlockPos.containing(areas.getResetTemplateArea().getMinPosition());
            this.backupMaxPos = BlockPos.containing(areas.getResetTemplateArea().getMaxPosition());
            this.backupTrainBox = BoundingBox.fromCorners(backupMinPos, backupMaxPos);
            this.trainMinPos = BlockPos.containing(areas.getResetPasteArea().getMinPosition());
            this.trainMaxPos = trainMinPos.offset(backupTrainBox.getLength());
            this.trainBox = BoundingBox.fromCorners(trainMinPos, trainMaxPos);
            this.offsetBlockPos = new BlockPos(
                    trainBox.minX() - backupTrainBox.minX(),
                    trainBox.minY() - backupTrainBox.minY(),
                    trainBox.minZ() - backupTrainBox.minZ());

            // Non-blocking scan for unloaded train chunks so entity cleanup avoids a sync getChunk burst in onFinished().
            int cMinX = trainMinPos.getX() >> 4;
            int cMaxX = trainMaxPos.getX() >> 4;
            int cMinZ = trainMinPos.getZ() >> 4;
            int cMaxZ = trainMaxPos.getZ() >> 4;
            var chunkSource = world.getChunkSource();
            for (int cx = cMinX; cx <= cMaxX; cx++) {
                for (int cz = cMinZ; cz <= cMaxZ; cz++) {
                    if (chunkSource.getChunkNow(cx, cz) == null) {
                        this.pendingEntityClearChunks.add(new ChunkPos(cx, cz));
                    }
                }
            }
            this.totalProgress = this.blocks.size() + this.pendingEntityClearChunks.size();
        }

        public void resetBlock() {
            ResetTickBudget.beginTick();
            try {
                if (guard.current(false)) stepBudgeted();
            } finally {
                ResetTickBudget.endTick();
            }
        }

        private void stepBudgeted() {
            long startNs = ResetTickBudget.nanoTime();
            long deadlineNs = ResetTickBudget.phaseDeadlineNs(ResetTickBudget.statefulResetBudgetNs());
            int processedBlocks = 0;

            if (this.blockIndex < this.blocks.size()) {
                int lastCx = Integer.MIN_VALUE;
                int lastCz = Integer.MIN_VALUE;
                LevelChunk lastChunk = null;
                var chunkSource = this.world.getChunkSource();

                while (this.blockIndex < this.blocks.size() && processedBlocks < MAX_RESET_PER) {
                    if (processedBlocks > 0 && (processedBlocks & 15) == 0 && ResetTickBudget.nanoTime() >= deadlineNs) {
                        break;
                    }
                    BlockPos pos = this.blocks.get(this.blockIndex);
                    int cx = pos.getX() >> 4;
                    int cz = pos.getZ() >> 4;
                    LevelChunk chunk = (lastChunk != null && cx == lastCx && cz == lastCz)
                            ? lastChunk
                            : chunkSource.getChunkNow(cx, cz);
                    if (chunk == null || (chunkWindow.activeTicketCount() > 0 && (cx != lastCx || cz != lastCz))) {
                        ChunkPos needed = new ChunkPos(cx, cz);
                        if (chunk == null) {
                            trackEntityClearChunk(needed);
                        }
                        scratchRequiredChunks.clear();
                        scratchRequiredChunks.add(needed);
                        populateBlockLookahead(this.blockIndex + 1);
                        if (!chunkWindow.ensureReady(scratchRequiredChunks, scratchLookaheadChunks)) {
                            break;
                        }
                        chunk = chunkSource.getChunkNow(cx, cz);
                        if (chunk == null) {
                            break;
                        }
                    }
                    lastChunk = chunk;
                    lastCx = cx;
                    lastCz = cz;
                    ChunkSectionPaletteResetEngine.resetStatefulPointInLoadedChunk(this.world, chunk, pos);
                    this.blockIndex++;
                    this.progress = this.blockIndex + this.clearChunkIndex;
                    processedBlocks++;
                }
            }

            if (this.blockIndex >= this.blocks.size() && this.clearChunkIndex < this.pendingEntityClearChunks.size()) {
                int processedChunks = 0;
                var chunkSource = this.world.getChunkSource();
                while (this.clearChunkIndex < this.pendingEntityClearChunks.size()
                        && processedChunks < MAX_ENTITY_CLEAR_CHUNKS_PER_TICK) {
                    if ((processedBlocks > 0 || processedChunks > 0) && ResetTickBudget.nanoTime() >= deadlineNs) {
                        break;
                    }
                    ChunkPos cp = this.pendingEntityClearChunks.get(this.clearChunkIndex);
                    trackEntityClearChunk(cp);
                    if (chunkSource.getChunkNow(cp.x, cp.z) == null || chunkWindow.activeTicketCount() > 0) {
                        scratchRequiredChunks.clear();
                        scratchRequiredChunks.add(cp);
                        populateClearChunkLookahead(this.clearChunkIndex + 1);
                        if (!chunkWindow.ensureReady(scratchRequiredChunks, scratchLookaheadChunks)) {
                            break;
                        }
                        if (chunkSource.getChunkNow(cp.x, cp.z) == null) {
                            break;
                        }
                    }
                    this.clearChunkIndex++;
                    this.progress = this.blockIndex + this.clearChunkIndex;
                    processedChunks++;
                }
            }

            if (this.progress >= this.totalProgress) {
                chunkWindow.releaseAll();
            }

            long elapsedNs = Math.max(0L, ResetTickBudget.nanoTime() - startNs);
            if (elapsedNs > this.maxTickNs) {
                this.maxTickNs = elapsedNs;
            }
        }

        private void trackEntityClearChunk(ChunkPos pos) {
            if (trackedEntityClearChunks.add(pos)) {
                GameUtils.chunksToClearEntities.add(pos);
            }
            GameUtils.chunksToClearEntitiesDeadline = Math.max(
                    GameUtils.chunksToClearEntitiesDeadline,
                    this.world.getGameTime() + 100);
        }

        private void populateBlockLookahead(int startIdx) {
            scratchLookaheadChunks.clear();
            int end = Math.min(this.blocks.size(), startIdx + CHUNK_LOOKAHEAD_STEPS * 32);
            for (int i = startIdx; i < end && scratchLookaheadChunks.size() < ResetChunkLoadWindow.DEFAULT_MAX_IN_FLIGHT; i++) {
                BlockPos p = this.blocks.get(i);
                ChunkPos cp = new ChunkPos(p.getX() >> 4, p.getZ() >> 4);
                if (scratchLookaheadChunks.add(cp) && this.world.getChunkSource().getChunkNow(cp.x, cp.z) == null) {
                    trackEntityClearChunk(cp);
                }
            }
        }

        private void populateClearChunkLookahead(int startIdx) {
            scratchLookaheadChunks.clear();
            int end = Math.min(this.pendingEntityClearChunks.size(), startIdx + ResetChunkLoadWindow.DEFAULT_MAX_IN_FLIGHT);
            for (int i = startIdx; i < end; i++) {
                ChunkPos cp = this.pendingEntityClearChunks.get(i);
                trackEntityClearChunk(cp);
                scratchLookaheadChunks.add(cp);
            }
        }

        public long maxTickNanos() {
            return this.maxTickNs;
        }

        public int chunkWaitTicks() {
            return this.chunkWindow.waitTicks();
        }

        public int chunkTimeoutFallbacks() {
            return this.chunkWindow.timeoutFallbacks();
        }

        @Override
        public boolean onTick(MinecraftServer server) {
            if (!canRun()) {
                onCleanup();
                return true;
            }
            if (!guard.current(false)) return true;
            count++;
            if (this.progress >= this.totalProgress) {
                return true;
            }
            stepBudgeted();
            if (count % 10 == 1) {
                int pct = Math.round((this.progress / (float) Math.max(1, this.totalProgress)) * 100f);
                Component msg = Component.translatable("message.sre.reseting", Integer.toString(pct)).withStyle(ChatFormatting.GOLD);
                for (var p : this.world.players()) p.displayClientMessage(msg, true);
            }
            return this.progress >= this.totalProgress;
        }

        @Override
        public void onFinished() {
            try {
                if (!guard.canPublish(this, shouldStartGame, gameMode, time)) return;
                GameUtils.chunksToClearEntities.clear();
                if (!trackedEntityClearChunks.isEmpty()) {
                    GameUtils.chunksToClearEntities.addAll(trackedEntityClearChunks);
                    GameUtils.chunksToClearEntitiesDeadline = world.getGameTime() + 100;
                }
                GameUtils.resetEntities(world);
                if (shouldStartGame) {
                    SREWorldBlackoutComponent.KEY.get(this.world).reset();
                    GameUtils.queueResetTask(this, GameUtils.startConfirmationTask());
                    Component startingMsg = Component.translatable("message.sre.starting").withStyle(ChatFormatting.GREEN);
                    for (var p : this.world.players()) p.displayClientMessage(startingMsg, true);
                } else {
                    Component doneMsg = Component.translatable("message.sre.reseting", "100").withStyle(ChatFormatting.GOLD);
                    for (var p : this.world.players()) p.displayClientMessage(doneMsg, true);
                }
            } finally {
                onCleanup();
            }
        }

        @Override
        public void onCleanup() {
            chunkWindow.releaseAll();
            if ((!finished || !guard.current(false)) && !trackedEntityClearChunks.isEmpty()) {
                GameUtils.chunksToClearEntities.removeAll(trackedEntityClearChunks);
                trackedEntityClearChunks.clear();
            }
        }
    }

    public static class SchedulerTask extends ServerTaskInfo {
        public int timeleft;
        public Runnable func;
        public SchedulerTask(int time, Runnable task) {
            this.timeleft = time;
            this.func = task;
        }
        @Override public boolean onTick(MinecraftServer server) {
            if (timeleft > 0) { timeleft--; return false; }
            return true;
        }
        @Override public void onFinished() { if (canRun()) func.run(); }
    }
}
