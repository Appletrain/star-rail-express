// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.content.block.*;
import io.wifi.starrailexpress.content.block.api.AutoResetBlockInterface;
import io.wifi.starrailexpress.content.block.api.LightBlockInterface;
import io.wifi.starrailexpress.content.block_entity.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicLong;

public final class ChunkSectionPaletteResetEngine {
    public static final long DEFAULT_MAX_CACHE_BYTES = 64L * 1024L * 1024L;
    private static final int WRITE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private static final long SNAPSHOT_OBJECT_BYTES = 80L;
    private static final long REFERENCE_BYTES = 4L;
    private static final long ARRAY_HEADER_BYTES = 16L;
    private static final long LIST_OVERHEAD_BYTES = 32L;
    private static final long BLOCK_POS_ENTRY_BYTES = 32L;
    private static final long BLOCK_ENTITY_WRAPPER_BYTES = 48L;
    private static final long TEMPLATE_ENTRY_OVERHEAD_BYTES = 128L;
    private static final int MAX_NBT_ESTIMATE_DEPTH = 32;

    public record TemplateKey(
            ResourceKey<Level> dimension,
            String mapName,
            String contentVersion,
            int srcMinX, int srcMinY, int srcMinZ,
            int srcMaxX, int srcMaxY, int srcMaxZ,
            int offsetX, int offsetY, int offsetZ) {

        public static TemplateKey of(ServerLevel level, @Nullable String mapName, BoundingBox srcArea, BlockPos offset) {
            String normalizedMap = MapContentVersion.normalizeMapKey(mapName);
            String version = MapContentVersion.resolveVersion(level, normalizedMap);
            return new TemplateKey(
                    level.dimension(),
                    normalizedMap,
                    version,
                    srcArea.minX(), srcArea.minY(), srcArea.minZ(),
                    srcArea.maxX(), srcArea.maxY(), srcArea.maxZ(),
                    offset.getX(), offset.getY(), offset.getZ());
        }

        boolean sameGeometry(TemplateKey other) {
            return dimension.equals(other.dimension)
                    && mapName.equals(other.mapName)
                    && srcMinX == other.srcMinX && srcMinY == other.srcMinY && srcMinZ == other.srcMinZ
                    && srcMaxX == other.srcMaxX && srcMaxY == other.srcMaxY && srcMaxZ == other.srcMaxZ
                    && offsetX == other.offsetX && offsetY == other.offsetY && offsetZ == other.offsetZ;
        }
    }

    public record BlockEntitySnapshot(BlockPos dstPos, CompoundTag fullMetadata) {}

    public static final class SubBoxSnapshot {
        public final int minX, minY, minZ, maxX, maxY, maxZ;
        public final int offsetX, offsetY, offsetZ;
        public final boolean allAir;
        public final BlockState[] states;
        public final List<BlockEntitySnapshot> blockEntities;
        public final List<BlockPos> resetPoints;
        public final long estimatedBytes;

        SubBoxSnapshot(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int offsetX, int offsetY, int offsetZ,
                boolean allAir, BlockState[] states, List<BlockEntitySnapshot> blockEntities, List<BlockPos> resetPoints) {
            this.minX = minX;
            this.minY = minY;
            this.minZ = minZ;
            this.maxX = maxX;
            this.maxY = maxY;
            this.maxZ = maxZ;
            this.offsetX = offsetX;
            this.offsetY = offsetY;
            this.offsetZ = offsetZ;
            this.allAir = allAir;
            this.states = states;
            this.blockEntities = blockEntities;
            this.resetPoints = resetPoints;
            this.estimatedBytes = estimateSubBoxBytes(allAir, states, blockEntities, resetPoints);
        }
    }

    public record CacheStats(
            long hits,
            long misses,
            long evictions,
            long invalidations,
            int currentEntries,
            int pinnedEntries,
            long currentBytes,
            long peakBytes,
            long maxCacheBytes) {

        public double hitRate() {
            long total = hits + misses;
            return total == 0L ? 0.0 : (double) hits / (double) total;
        }

        public double currentMiB() {
            return currentBytes / (1024.0 * 1024.0);
        }

        public double peakMiB() {
            return peakBytes / (1024.0 * 1024.0);
        }
    }

    public static final class TemplateLease implements AutoCloseable {
        private final TemplateKey key;
        private final List<SubBoxSnapshot> snapshots;
        private final long estimatedBytes;
        private final @Nullable TemplateEntry entry;
        private volatile boolean closed;

        TemplateLease(TemplateKey key, List<SubBoxSnapshot> snapshots, long estimatedBytes, @Nullable TemplateEntry entry) {
            this.key = key;
            this.snapshots = snapshots;
            this.estimatedBytes = estimatedBytes;
            this.entry = entry;
        }

        public TemplateKey key() {
            return key;
        }

        public List<SubBoxSnapshot> snapshots() {
            return snapshots;
        }

        public long estimatedBytes() {
            return estimatedBytes;
        }

        public boolean isCached() {
            return entry != null;
        }

        @Override
        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            if (entry != null) {
                synchronized (CACHE_LOCK) {
                    entry.activeLeases.remove(this);
                    evictIfNeededLocked();
                }
            }
        }
    }

    private static final class TemplateEntry {
        final TemplateKey key;
        final List<SubBoxSnapshot> snapshots;
        final long estimatedBytes;
        final Set<TemplateLease> activeLeases = Collections.newSetFromMap(new WeakHashMap<>());

        TemplateEntry(TemplateKey key, List<SubBoxSnapshot> snapshots, long estimatedBytes) {
            this.key = key;
            this.snapshots = snapshots;
            this.estimatedBytes = estimatedBytes;
        }

        boolean isPinned() {
            return !activeLeases.isEmpty();
        }
    }

    private static final Object CACHE_LOCK = new Object();
    private static final LinkedHashMap<TemplateKey, TemplateEntry> TEMPLATE_CACHE = new LinkedHashMap<>(16, 0.75f, true);
    private static final AtomicLong INVALIDATION_EPOCH = new AtomicLong(1L);
    private static volatile long maxCacheBytes = DEFAULT_MAX_CACHE_BYTES;
    private static long currentCacheBytes = 0L;
    private static long peakCacheBytes = 0L;
    private static long cacheHits = 0L;
    private static long cacheMisses = 0L;
    private static long cacheEvictions = 0L;
    private static long cacheInvalidations = 0L;

    private ChunkSectionPaletteResetEngine() {}

    private static BlockState air() {
        return Blocks.AIR.defaultBlockState();
    }

    public static long getMaxCacheBytes() {
        return maxCacheBytes;
    }

    public static void setMaxCacheBytes(long bytes) {
        long clamped = Math.max(0L, bytes);
        synchronized (CACHE_LOCK) {
            maxCacheBytes = clamped;
            evictIfNeededLocked();
        }
    }

    public static long currentInvalidationEpoch() {
        return INVALIDATION_EPOCH.get();
    }

    public static CacheStats getCacheStats() {
        synchronized (CACHE_LOCK) {
            int pinned = 0;
            for (TemplateEntry entry : TEMPLATE_CACHE.values()) {
                if (entry.isPinned()) {
                    pinned++;
                }
            }
            return new CacheStats(
                    cacheHits,
                    cacheMisses,
                    cacheEvictions,
                    cacheInvalidations,
                    TEMPLATE_CACHE.size(),
                    pinned,
                    currentCacheBytes,
                    peakCacheBytes,
                    maxCacheBytes);
        }
    }

    public static void resetStats() {
        synchronized (CACHE_LOCK) {
            cacheHits = 0L;
            cacheMisses = 0L;
            cacheEvictions = 0L;
            cacheInvalidations = 0L;
            peakCacheBytes = currentCacheBytes;
        }
    }

    public static void invalidateAll() {
        INVALIDATION_EPOCH.incrementAndGet();
        synchronized (CACHE_LOCK) {
            int removed = TEMPLATE_CACHE.size();
            if (removed > 0) {
                cacheInvalidations += removed;
                TEMPLATE_CACHE.clear();
                currentCacheBytes = 0L;
            }
        }
    }

    public static void invalidateDimension(ResourceKey<Level> dimension) {
        if (dimension == null) {
            return;
        }
        INVALIDATION_EPOCH.incrementAndGet();
        synchronized (CACHE_LOCK) {
            Iterator<Map.Entry<TemplateKey, TemplateEntry>> it = TEMPLATE_CACHE.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<TemplateKey, TemplateEntry> mapEntry = it.next();
                if (dimension.equals(mapEntry.getKey().dimension())) {
                    currentCacheBytes = Math.max(0L, currentCacheBytes - mapEntry.getValue().estimatedBytes);
                    cacheInvalidations++;
                    it.remove();
                }
            }
        }
    }

    public static void invalidateMap(ResourceKey<Level> dimension, @Nullable String mapName) {
        if (dimension == null) {
            return;
        }
        String normalized = MapContentVersion.normalizeMapKey(mapName);
        INVALIDATION_EPOCH.incrementAndGet();
        synchronized (CACHE_LOCK) {
            Iterator<Map.Entry<TemplateKey, TemplateEntry>> it = TEMPLATE_CACHE.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<TemplateKey, TemplateEntry> mapEntry = it.next();
                if (dimension.equals(mapEntry.getKey().dimension()) && normalized.equals(mapEntry.getKey().mapName())) {
                    currentCacheBytes = Math.max(0L, currentCacheBytes - mapEntry.getValue().estimatedBytes);
                    cacheInvalidations++;
                    it.remove();
                }
            }
        }
    }

    public static @Nullable TemplateLease acquirePinnedTemplate(TemplateKey key) {
        if (key == null) {
            return null;
        }
        synchronized (CACHE_LOCK) {
            TemplateEntry entry = TEMPLATE_CACHE.get(key);
            if (entry == null) {
                cacheMisses++;
                return null;
            }
            cacheHits++;
            return pinEntryLocked(entry);
        }
    }

    public static TemplateLease publishAndPinTemplate(
            TemplateKey key,
            List<SubBoxSnapshot> snapshots,
            long expectedEpoch,
            @Nullable ServerLevel level) {
        List<SubBoxSnapshot> frozen = List.copyOf(snapshots);
        long bytes = estimateTemplateBytes(frozen);
        boolean stillValid = expectedEpoch == INVALIDATION_EPOCH.get();
        if (stillValid && level != null) {
            String currentVersion = MapContentVersion.resolveVersion(level, key.mapName());
            stillValid = currentVersion.equals(key.contentVersion());
        }
        if (!stillValid) {
            return new TemplateLease(key, frozen, bytes, null);
        }
        synchronized (CACHE_LOCK) {
            if (expectedEpoch != INVALIDATION_EPOCH.get()) {
                return new TemplateLease(key, frozen, bytes, null);
            }
            TemplateEntry existing = TEMPLATE_CACHE.get(key);
            if (existing != null) {
                return pinEntryLocked(existing);
            }
            // Drop older unpinned versions of the same map geometry immediately so stale versions do not linger.
            Iterator<Map.Entry<TemplateKey, TemplateEntry>> it = TEMPLATE_CACHE.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<TemplateKey, TemplateEntry> candidate = it.next();
                if (candidate.getKey().sameGeometry(key) && !candidate.getValue().isPinned()) {
                    currentCacheBytes = Math.max(0L, currentCacheBytes - candidate.getValue().estimatedBytes);
                    cacheInvalidations++;
                    it.remove();
                }
            }
            evictForIncomingLocked(bytes);
            TemplateEntry entry = new TemplateEntry(key, frozen, bytes);
            TEMPLATE_CACHE.put(key, entry);
            currentCacheBytes += bytes;
            if (currentCacheBytes > peakCacheBytes) {
                peakCacheBytes = currentCacheBytes;
            }
            TemplateLease lease = pinEntryLocked(entry);
            evictIfNeededLocked();
            return lease;
        }
    }

    private static TemplateLease pinEntryLocked(TemplateEntry entry) {
        TemplateLease lease = new TemplateLease(entry.key, entry.snapshots, entry.estimatedBytes, entry);
        entry.activeLeases.add(lease);
        return lease;
    }

    private static void evictForIncomingLocked(long incomingBytes) {
        long limit = maxCacheBytes;
        if (currentCacheBytes + incomingBytes <= limit) {
            return;
        }
        Iterator<Map.Entry<TemplateKey, TemplateEntry>> it = TEMPLATE_CACHE.entrySet().iterator();
        while (it.hasNext() && currentCacheBytes + incomingBytes > limit) {
            Map.Entry<TemplateKey, TemplateEntry> eldest = it.next();
            TemplateEntry entry = eldest.getValue();
            if (entry.isPinned()) {
                continue;
            }
            currentCacheBytes = Math.max(0L, currentCacheBytes - entry.estimatedBytes);
            cacheEvictions++;
            it.remove();
        }
    }

    private static void evictIfNeededLocked() {
        long limit = maxCacheBytes;
        if (currentCacheBytes <= limit) {
            return;
        }
        Iterator<Map.Entry<TemplateKey, TemplateEntry>> it = TEMPLATE_CACHE.entrySet().iterator();
        while (it.hasNext() && currentCacheBytes > limit) {
            Map.Entry<TemplateKey, TemplateEntry> eldest = it.next();
            TemplateEntry entry = eldest.getValue();
            if (entry.isPinned()) {
                continue;
            }
            currentCacheBytes = Math.max(0L, currentCacheBytes - entry.estimatedBytes);
            cacheEvictions++;
            it.remove();
        }
    }

    public static long estimateTemplateBytes(List<SubBoxSnapshot> snapshots) {
        if (snapshots == null || snapshots.isEmpty()) {
            return TEMPLATE_ENTRY_OVERHEAD_BYTES;
        }
        long total = TEMPLATE_ENTRY_OVERHEAD_BYTES + LIST_OVERHEAD_BYTES + snapshots.size() * REFERENCE_BYTES;
        for (int i = 0, n = snapshots.size(); i < n; i++) {
            SubBoxSnapshot snap = snapshots.get(i);
            if (snap != null) {
                total += snap.estimatedBytes;
            }
        }
        return total;
    }

    static long estimateSubBoxBytes(
            boolean allAir,
            @Nullable BlockState[] states,
            @Nullable List<BlockEntitySnapshot> blockEntities,
            @Nullable List<BlockPos> resetPoints) {
        long total = SNAPSHOT_OBJECT_BYTES;
        if (!allAir && states != null) {
            total += ARRAY_HEADER_BYTES + states.length * REFERENCE_BYTES;
        }
        if (blockEntities != null && !blockEntities.isEmpty()) {
            total += LIST_OVERHEAD_BYTES + blockEntities.size() * REFERENCE_BYTES;
            for (int i = 0, n = blockEntities.size(); i < n; i++) {
                BlockEntitySnapshot be = blockEntities.get(i);
                total += BLOCK_ENTITY_WRAPPER_BYTES;
                if (be != null && be.fullMetadata() != null) {
                    total += estimateTagBytes(be.fullMetadata(), 0);
                }
            }
        }
        if (resetPoints != null && !resetPoints.isEmpty()) {
            total += LIST_OVERHEAD_BYTES + resetPoints.size() * BLOCK_POS_ENTRY_BYTES;
        }
        return total;
    }

    static long estimateTagBytes(@Nullable Tag tag, int depth) {
        if (tag == null) {
            return 0L;
        }
        if (depth >= MAX_NBT_ESTIMATE_DEPTH) {
            return 32L;
        }
        if (tag instanceof CompoundTag compound) {
            long bytes = 64L;
            for (String key : compound.getAllKeys()) {
                bytes += 48L + (long) key.length() * 2L + 32L;
                bytes += estimateTagBytes(compound.get(key), depth + 1);
            }
            return bytes;
        }
        if (tag instanceof ListTag list) {
            long bytes = 48L + list.size() * REFERENCE_BYTES;
            for (int i = 0, n = list.size(); i < n; i++) {
                bytes += estimateTagBytes(list.get(i), depth + 1);
            }
            return bytes;
        }
        if (tag instanceof StringTag str) {
            return 48L + (long) str.getAsString().length() * 2L;
        }
        if (tag instanceof ByteArrayTag arr) {
            return 24L + arr.getAsByteArray().length;
        }
        if (tag instanceof IntArrayTag arr) {
            return 24L + (long) arr.getAsIntArray().length * 4L;
        }
        if (tag instanceof LongArrayTag arr) {
            return 24L + (long) arr.getAsLongArray().length * 8L;
        }
        return 24L;
    }

    /**
     * Collects all destination chunk positions touched by {@code snap} (up to 4 chunks when an
     * offset crosses both X and Z chunk boundaries).
     */
    static void collectDestinationChunks(
            SubBoxSnapshot snap,
            int minBuildHeight,
            int maxBuildHeight,
            Collection<ChunkPos> out) {
        int rawDstMinY = snap.minY + snap.offsetY;
        int rawDstMaxY = snap.maxY + snap.offsetY;
        int dstMinY = Math.max(minBuildHeight, rawDstMinY);
        int dstMaxY = Math.min(maxBuildHeight - 1, rawDstMaxY);
        if (dstMinY > dstMaxY) {
            return;
        }
        int minDcx = (snap.minX + snap.offsetX) >> 4;
        int maxDcx = (snap.maxX + snap.offsetX) >> 4;
        int minDcz = (snap.minZ + snap.offsetZ) >> 4;
        int maxDcz = (snap.maxZ + snap.offsetZ) >> 4;
        for (int dcx = minDcx; dcx <= maxDcx; dcx++) {
            for (int dcz = minDcz; dcz <= maxDcz; dcz++) {
                out.add(new ChunkPos(dcx, dcz));
            }
        }
    }

    public static int copyDiffSubBox(ServerLevel level, BoundingBox srcBox, BlockPos offset, List<BlockPos> outResetPoints) {
        SubBoxSnapshot snap = captureSubBox(level, srcBox, offset.getX(), offset.getY(), offset.getZ());
        if (outResetPoints != null && !snap.resetPoints.isEmpty()) {
            outResetPoints.addAll(snap.resetPoints);
        }
        return applySubBoxDiff(level, snap);
    }

    public static List<SubBoxSnapshot> getOrBakeTemplate(ServerLevel level, BoundingBox srcArea, BlockPos offset) {
        String mapName = null;
        try {
            AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
            if (areas != null) {
                mapName = areas.mapName;
            }
        } catch (RuntimeException ignored) {
            mapName = null;
        }
        TemplateKey key = TemplateKey.of(level, mapName, srcArea, offset);
        TemplateLease existing = acquirePinnedTemplate(key);
        if (existing != null) {
            try (existing) {
                return existing.snapshots();
            }
        }
        long epoch = currentInvalidationEpoch();
        List<SubBoxSnapshot> baked = bakeVolume(level, srcArea, offset.getX(), offset.getY(), offset.getZ());
        try (TemplateLease published = publishAndPinTemplate(key, baked, epoch, level)) {
            return published.snapshots();
        }
    }

    private static List<SubBoxSnapshot> bakeVolume(ServerLevel level, BoundingBox area, int ox, int oy, int oz) {
        List<SubBoxSnapshot> result = new ArrayList<>();
        int clampedMinY = Math.max(level.getMinBuildHeight(), area.minY());
        int clampedMaxY = Math.min(level.getMaxBuildHeight() - 1, area.maxY());
        if (clampedMinY > clampedMaxY) {
            return result;
        }
        int minSecY = clampedMinY >> 4;
        int maxSecY = clampedMaxY >> 4;
        int minChunkX = area.minX() >> 4;
        int maxChunkX = area.maxX() >> 4;
        int minChunkZ = area.minZ() >> 4;
        int maxChunkZ = area.maxZ() >> 4;
        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            int bx0 = Math.max(area.minX(), cx << 4);
            int bx1 = Math.min(area.maxX(), (cx << 4) + 15);
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                int bz0 = Math.max(area.minZ(), cz << 4);
                int bz1 = Math.min(area.maxZ(), (cz << 4) + 15);
                LevelChunk srcChunk = resolveChunk(level, cx, cz);
                for (int sy = minSecY; sy <= maxSecY; sy++) {
                    int by0 = Math.max(clampedMinY, sy << 4);
                    int by1 = Math.min(clampedMaxY, (sy << 4) + 15);
                    result.add(captureSectionFromChunk(level, srcChunk, bx0, by0, bz0, bx1, by1, bz1, ox, oy, oz));
                }
            }
        }
        return result;
    }

    /**
     * Captures a sub-box guaranteed to reside inside a single source chunk and a single Y-section,
     * reading directly from the supplied {@link LevelChunk} without repeating chunk lookups.
     */
    static SubBoxSnapshot captureSectionFromChunk(
            ServerLevel level,
            LevelChunk srcChunk,
            int bx0, int by0, int bz0,
            int bx1, int by1, int bz1,
            int ox, int oy, int oz) {
        int minY = Math.max(level.getMinBuildHeight(), by0);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, by1);
        if (minY > maxY) {
            return new SubBoxSnapshot(bx0, by0, bz0, bx1, by1, bz1, ox, oy, oz, true, null, List.of(), List.of());
        }
        int secIdx = srcChunk.getSectionIndex(minY);
        LevelChunkSection[] sections = srcChunk.getSections();
        if (secIdx < 0 || secIdx >= sections.length) {
            return new SubBoxSnapshot(bx0, minY, bz0, bx1, maxY, bz1, ox, oy, oz, true, null, List.of(), List.of());
        }
        LevelChunkSection sec = sections[secIdx];
        if (sec == null || sec.hasOnlyAir()) {
            return new SubBoxSnapshot(bx0, minY, bz0, bx1, maxY, bz1, ox, oy, oz, true, null, List.of(), List.of());
        }

        int sx = bx1 - bx0 + 1;
        int sy = maxY - minY + 1;
        int sz = bz1 - bz0 + 1;
        BlockState[] states = new BlockState[sx * sy * sz];
        List<BlockEntitySnapshot> bes = null;
        List<BlockPos> resetPts = null;
        boolean nonAirSeen = false;
        BlockPos.MutableBlockPos mPos = new BlockPos.MutableBlockPos();
        int idx = 0;
        for (int y = minY; y <= maxY; y++) {
            int ly = y & 15;
            for (int z = bz0; z <= bz1; z++) {
                int lz = z & 15;
                for (int x = bx0; x <= bx1; x++) {
                    BlockState st = sec.getBlockState(x & 15, ly, lz);
                    states[idx++] = st;
                    if (!st.isAir()) {
                        nonAirSeen = true;
                        BlockEntity be = null;
                        BlockPos dstImmutable = null;
                        if (st.hasBlockEntity()) {
                            mPos.set(x, y, z);
                            be = srcChunk.getBlockEntity(mPos, LevelChunk.EntityCreationType.IMMEDIATE);
                            if (be != null) {
                                dstImmutable = new BlockPos(x + ox, y + oy, z + oz);
                                if (bes == null) {
                                    bes = new ArrayList<>();
                                }
                                bes.add(new BlockEntitySnapshot(dstImmutable, be.saveWithFullMetadata(level.registryAccess())));
                            }
                        }
                        if (isResettableBlock(level, st, be)) {
                            if (dstImmutable == null) {
                                dstImmutable = new BlockPos(x + ox, y + oy, z + oz);
                            }
                            if (resetPts == null) {
                                resetPts = new ArrayList<>();
                            }
                            resetPts.add(dstImmutable);
                        }
                    }
                }
            }
        }
        if (!nonAirSeen) {
            return new SubBoxSnapshot(bx0, minY, bz0, bx1, maxY, bz1, ox, oy, oz, true, null, List.of(), List.of());
        }
        return new SubBoxSnapshot(
                bx0, minY, bz0, bx1, maxY, bz1,
                ox, oy, oz,
                false,
                states,
                bes == null ? List.of() : List.copyOf(bes),
                resetPts == null ? List.of() : List.copyOf(resetPts));
    }

    public static SubBoxSnapshot captureSubBox(ServerLevel level, BoundingBox sub, int ox, int oy, int oz) {
        int minY = Math.max(level.getMinBuildHeight(), sub.minY());
        int maxY = Math.min(level.getMaxBuildHeight() - 1, sub.maxY());
        if (minY > maxY) {
            return new SubBoxSnapshot(sub.minX(), sub.minY(), sub.minZ(), sub.maxX(), sub.maxY(), sub.maxZ(),
                    ox, oy, oz, true, null, List.of(), List.of());
        }
        int minCx = sub.minX() >> 4;
        int maxCx = sub.maxX() >> 4;
        int minCz = sub.minZ() >> 4;
        int maxCz = sub.maxZ() >> 4;
        int minSy = minY >> 4;
        int maxSy = maxY >> 4;
        if (minCx == maxCx && minCz == maxCz && minSy == maxSy) {
            LevelChunk srcChunk = resolveChunk(level, minCx, minCz);
            return captureSectionFromChunk(level, srcChunk, sub.minX(), minY, sub.minZ(),
                    sub.maxX(), maxY, sub.maxZ(), ox, oy, oz);
        }

        BlockState airState = air();
        int sx = sub.maxX() - sub.minX() + 1;
        int sy = maxY - minY + 1;
        int sz = sub.maxZ() - sub.minZ() + 1;
        BlockState[] states = new BlockState[sx * sy * sz];
        List<BlockEntitySnapshot> bes = null;
        List<BlockPos> resetPts = null;
        boolean nonAirSeen = false;
        BlockPos.MutableBlockPos mPos = new BlockPos.MutableBlockPos();

        for (int cx = minCx; cx <= maxCx; cx++) {
            int x0 = Math.max(sub.minX(), cx << 4);
            int x1 = Math.min(sub.maxX(), (cx << 4) + 15);
            int runLen = x1 - x0 + 1;
            int relX0 = x0 - sub.minX();
            for (int cz = minCz; cz <= maxCz; cz++) {
                int z0 = Math.max(sub.minZ(), cz << 4);
                int z1 = Math.min(sub.maxZ(), (cz << 4) + 15);
                LevelChunk chunk = resolveChunk(level, cx, cz);
                LevelChunkSection[] sections = chunk.getSections();
                for (int secY = minSy; secY <= maxSy; secY++) {
                    int y0 = Math.max(minY, secY << 4);
                    int y1 = Math.min(maxY, (secY << 4) + 15);
                    int sIdx = chunk.getSectionIndex(y0);
                    LevelChunkSection sec = (sIdx >= 0 && sIdx < sections.length) ? sections[sIdx] : null;
                    if (sec == null || sec.hasOnlyAir()) {
                        for (int y = y0; y <= y1; y++) {
                            int yOff = (y - minY) * sz;
                            for (int z = z0; z <= z1; z++) {
                                int rowStart = (yOff + (z - sub.minZ())) * sx + relX0;
                                Arrays.fill(states, rowStart, rowStart + runLen, airState);
                            }
                        }
                        continue;
                    }
                    for (int y = y0; y <= y1; y++) {
                        int ly = y & 15;
                        int yOff = (y - minY) * sz;
                        for (int z = z0; z <= z1; z++) {
                            int lz = z & 15;
                            int idx = (yOff + (z - sub.minZ())) * sx + relX0;
                            for (int x = x0; x <= x1; x++, idx++) {
                                BlockState st = sec.getBlockState(x & 15, ly, lz);
                                states[idx] = st;
                                if (!st.isAir()) {
                                    nonAirSeen = true;
                                    BlockEntity be = null;
                                    BlockPos dstImmutable = null;
                                    if (st.hasBlockEntity()) {
                                        mPos.set(x, y, z);
                                        be = chunk.getBlockEntity(mPos, LevelChunk.EntityCreationType.IMMEDIATE);
                                        if (be != null) {
                                            dstImmutable = new BlockPos(x + ox, y + oy, z + oz);
                                            if (bes == null) {
                                                bes = new ArrayList<>();
                                            }
                                            bes.add(new BlockEntitySnapshot(dstImmutable, be.saveWithFullMetadata(level.registryAccess())));
                                        }
                                    }
                                    if (isResettableBlock(level, st, be)) {
                                        if (dstImmutable == null) {
                                            dstImmutable = new BlockPos(x + ox, y + oy, z + oz);
                                        }
                                        if (resetPts == null) {
                                            resetPts = new ArrayList<>();
                                        }
                                        resetPts.add(dstImmutable);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (!nonAirSeen) {
            return new SubBoxSnapshot(sub.minX(), minY, sub.minZ(), sub.maxX(), maxY, sub.maxZ(),
                    ox, oy, oz, true, null, List.of(), List.of());
        }
        return new SubBoxSnapshot(
                sub.minX(), minY, sub.minZ(), sub.maxX(), maxY, sub.maxZ(),
                ox, oy, oz,
                false,
                states,
                bes == null ? List.of() : List.copyOf(bes),
                resetPts == null ? List.of() : List.copyOf(resetPts));
    }

    /**
     * Pure coordinate-to-snapshot-index mapping for destination chunk/section splitting.
     * Shared by runtime writes and unit parity tests.
     */
    static int destinationStateIndex(
            int dx, int dy, int dz,
            int rawDstMinX, int rawDstMinY, int rawDstMinZ,
            int sx, int sz) {
        return ((dy - rawDstMinY) * sz + (dz - rawDstMinZ)) * sx + (dx - rawDstMinX);
    }

    public static int applySubBoxDiff(ServerLevel level, SubBoxSnapshot snap) {
        int rawDstMinX = snap.minX + snap.offsetX;
        int rawDstMaxX = snap.maxX + snap.offsetX;
        int rawDstMinY = snap.minY + snap.offsetY;
        int rawDstMaxY = snap.maxY + snap.offsetY;
        int rawDstMinZ = snap.minZ + snap.offsetZ;
        int rawDstMaxZ = snap.maxZ + snap.offsetZ;

        int minBuildHeight = level.getMinBuildHeight();
        int maxBuildHeight = level.getMaxBuildHeight();
        int dstMinY = Math.max(minBuildHeight, rawDstMinY);
        int dstMaxY = Math.min(maxBuildHeight - 1, rawDstMaxY);
        if (dstMinY > dstMaxY) {
            return 0;
        }

        BlockState airState = air();
        int sx = snap.maxX - snap.minX + 1;
        int sz = snap.maxZ - snap.minZ + 1;
        int minDcx = rawDstMinX >> 4;
        int maxDcx = rawDstMaxX >> 4;
        int minDcz = rawDstMinZ >> 4;
        int maxDcz = rawDstMaxZ >> 4;
        int minDsy = dstMinY >> 4;
        int maxDsy = dstMaxY >> 4;

        int changedBlocks = 0;
        BlockPos.MutableBlockPos dstPos = new BlockPos.MutableBlockPos();

        for (int dcx = minDcx; dcx <= maxDcx; dcx++) {
            int dx0 = Math.max(rawDstMinX, dcx << 4);
            int dx1 = Math.min(rawDstMaxX, (dcx << 4) + 15);
            int relX0 = dx0 - rawDstMinX;
            for (int dcz = minDcz; dcz <= maxDcz; dcz++) {
                int dz0 = Math.max(rawDstMinZ, dcz << 4);
                int dz1 = Math.min(rawDstMaxZ, (dcz << 4) + 15);
                LevelChunk dstChunk = resolveChunk(level, dcx, dcz);
                LevelChunkSection[] sections = dstChunk.getSections();
                for (int dsy = minDsy; dsy <= maxDsy; dsy++) {
                    int dy0 = Math.max(dstMinY, dsy << 4);
                    int dy1 = Math.min(dstMaxY, (dsy << 4) + 15);
                    int sIdx = dstChunk.getSectionIndex(dy0);
                    LevelChunkSection dstSec = (sIdx >= 0 && sIdx < sections.length) ? sections[sIdx] : null;
                    boolean dstSecOnlyAir = (dstSec == null || dstSec.hasOnlyAir());
                    if (snap.allAir && dstSecOnlyAir) {
                        continue;
                    }
                    for (int dy = dy0; dy <= dy1; dy++) {
                        int ly = dy & 15;
                        int yOff = (dy - rawDstMinY) * sz;
                        for (int dz = dz0; dz <= dz1; dz++) {
                            int lz = dz & 15;
                            int idx = (yOff + (dz - rawDstMinZ)) * sx + relX0;
                            for (int dx = dx0; dx <= dx1; dx++, idx++) {
                                BlockState expected = snap.allAir ? airState : snap.states[idx];
                                BlockState current = dstSecOnlyAir ? airState : dstSec.getBlockState(dx & 15, ly, lz);
                                if (current != expected) {
                                    dstPos.set(dx, dy, dz);
                                    if (current.hasBlockEntity()) {
                                        BlockEntity existingBe = dstChunk.getBlockEntity(dstPos, LevelChunk.EntityCreationType.IMMEDIATE);
                                        if (existingBe != null) {
                                            Clearable.tryClear(existingBe);
                                        }
                                    }
                                    boolean lightChanged = current.getLightEmission() != expected.getLightEmission()
                                            || current.canOcclude() != expected.canOcclude();
                                    level.setBlock(dstPos, expected, WRITE_FLAGS);
                                    if (lightChanged) {
                                        level.getLightEngine().checkBlock(dstPos);
                                    }
                                    changedBlocks++;
                                    if (dstSecOnlyAir && !expected.isAir() && dstSec != null) {
                                        dstSecOnlyAir = false;
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!snap.blockEntities.isEmpty()) {
            int lastCx = Integer.MIN_VALUE;
            int lastCz = Integer.MIN_VALUE;
            LevelChunk lastChunk = null;
            for (int i = 0, n = snap.blockEntities.size(); i < n; i++) {
                BlockEntitySnapshot beSnap = snap.blockEntities.get(i);
                BlockPos pos = beSnap.dstPos();
                if (pos.getY() < minBuildHeight || pos.getY() >= maxBuildHeight) {
                    continue;
                }
                int cx = pos.getX() >> 4;
                int cz = pos.getZ() >> 4;
                if (lastChunk == null || cx != lastCx || cz != lastCz) {
                    lastChunk = resolveChunk(level, cx, cz);
                    lastCx = cx;
                    lastCz = cz;
                }
                BlockEntity dstBe = lastChunk.getBlockEntity(pos, LevelChunk.EntityCreationType.IMMEDIATE);
                if (dstBe != null) {
                    CompoundTag tag = beSnap.fullMetadata().copy();
                    tag.putInt("x", pos.getX());
                    tag.putInt("y", pos.getY());
                    tag.putInt("z", pos.getZ());
                    dstBe.loadWithComponents(tag, level.registryAccess());
                    dstBe.setChanged();
                    BlockState bs = dstBe.getBlockState();
                    level.sendBlockUpdated(pos, bs, bs, Block.UPDATE_CLIENTS);
                }
            }
        }
        return changedBlocks;
    }

    private static LevelChunk resolveChunk(ServerLevel level, int cx, int cz) {
        LevelChunk loaded = level.getChunkSource().getChunkNow(cx, cz);
        return loaded != null ? loaded : level.getChunk(cx, cz);
    }

    public static int resetStatefulPointsInPlace(ServerLevel level, List<BlockPos> points, int startIdx, int limit) {
        return resetStatefulPointsInPlace(level, points, startIdx, limit, Long.MAX_VALUE);
    }

    public static int resetStatefulPointsInPlace(
            ServerLevel level,
            List<BlockPos> points,
            int startIdx,
            int limit,
            long deadlineNs) {
        int end = Math.min(points.size(), startIdx + limit);
        int processed = 0;
        int lastCx = Integer.MIN_VALUE;
        int lastCz = Integer.MIN_VALUE;
        LevelChunk lastChunk = null;
        for (int i = startIdx; i < end; i++) {
            if (processed > 0 && (processed & 15) == 0 && ResetTickBudget.nanoTime() >= deadlineNs) {
                break;
            }
            BlockPos pos = points.get(i);
            int cx = pos.getX() >> 4;
            int cz = pos.getZ() >> 4;
            if (cx != lastCx || cz != lastCz) {
                lastChunk = level.getChunkSource().getChunkNow(cx, cz);
                lastCx = cx;
                lastCz = cz;
            }
            if (lastChunk != null) {
                resetStatefulPointInLoadedChunk(level, lastChunk, pos);
            }
            processed++;
        }
        return processed;
    }

    static void resetStatefulPointInLoadedChunk(ServerLevel level, LevelChunk chunk, BlockPos pos) {
        if (pos.getY() < level.getMinBuildHeight() || pos.getY() >= level.getMaxBuildHeight()) {
            return;
        }
        BlockState state = chunk.getBlockState(pos);
        Block block = state.getBlock();
        BlockState next = state;
        DoorBlockEntity doorBeToSync = null;
        boolean syncDoorCloseEvent = false;
        boolean syncNonDoorBe = false;
        if (block instanceof LockableButtonBlock) {
            LockableButtonBlockEntity buttonBe = chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.IMMEDIATE) instanceof LockableButtonBlockEntity be ? be : null;
            boolean beChanged = buttonBe != null && buttonBe.resetForNewRound();
            next = state.setValue(LockableButtonBlock.POWERED, false).setValue(LockableButtonBlock.ACTIVE, true);
            if (buttonBe != null && (beChanged || next != state)) {
                doorBeToSync = buttonBe;
            }
        } else if (block instanceof SmallDoorBlock) {
            if (state.getValue(SmallDoorBlock.HALF) == DoubleBlockHalf.LOWER
                    && chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.IMMEDIATE) instanceof SmallDoorBlockEntity be) {
                boolean beChanged = be.resetForNewRound();
                next = state.setValue(SmallDoorBlock.OPEN, false).setValue(SmallDoorBlock.POWERED, false);
                if (beChanged || next != state) {
                    doorBeToSync = be;
                    syncDoorCloseEvent = true;
                }
            } else {
                next = state.setValue(SmallDoorBlock.OPEN, false);
            }
        } else if (block instanceof TicketGateBlock) {
            if (state.getValue(TicketGateBlock.HALF) == DoubleBlockHalf.LOWER
                    && chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.IMMEDIATE) instanceof TicketGateBlockEntity be) {
                boolean beChanged = be.resetForNewRound();
                next = state.setValue(TicketGateBlock.OPEN, false);
                if (beChanged || next != state) {
                    syncNonDoorBe = true;
                }
            } else {
                next = state.setValue(TicketGateBlock.OPEN, false);
            }
        } else if (block instanceof ToiletBlock) {
            if (chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.IMMEDIATE) instanceof ToiletBlockEntity be) {
                be.setHasPoison(false, null);
                be.setChanged();
                level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
            }
        } else if (block instanceof TrimmedBedBlock && state.getValue(TrimmedBedBlock.PART) == BedPart.HEAD) {
            if (chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.IMMEDIATE) instanceof TrimmedBedBlockEntity be) {
                be.setHasScorpion(false, null);
                be.setChanged();
                syncNonDoorBe = true;
            }
            next = state.setValue(TrimmedBedBlock.OCCUPIED, false);
        } else if (block instanceof FoodPlatterBlock) {
            if (chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.IMMEDIATE) instanceof BeveragePlateBlockEntity be) {
                be.setArmorer(null);
                be.setPoisoner(null);
                be.isPoisonFake = false;
                be.setChanged();
                level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
            }
        } else if (block instanceof SprinklerBlock) {
            if (chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.IMMEDIATE) instanceof SprinklerBlockEntity be) {
                be.setPowered(false);
                be.setChanged();
                syncNonDoorBe = true;
            }
            next = state.setValue(SprinklerBlock.POWERED, false);
        } else if (block instanceof LightBlockInterface) {
            if (state.getOptionalValue(LightBlockInterface.ACTIVE).isPresent()) {
                next = next.setValue(LightBlockInterface.ACTIVE, true);
            }
            if (next.getOptionalValue(LightBlockInterface.LIT).isPresent()) {
                next = next.setValue(LightBlockInterface.LIT, true);
            }
        } else if (block instanceof VentHatchBlock) {
            next = state.setValue(VentHatchBlock.OPEN, false);
        } else if (block instanceof AutoResetBlockInterface arbi) {
            next = arbi.onResetBlockState(level, state, pos);
            BlockEntity be = chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.IMMEDIATE);
            if (be != null) {
                arbi.onResetBlockEntity(level, next, be, pos);
                be.setChanged();
                syncNonDoorBe = true;
            }
        }
        if (next != state) {
            level.setBlock(pos, next, WRITE_FLAGS);
            if (next.getLightEmission() != state.getLightEmission()) {
                level.getLightEngine().checkBlock(pos);
            }
        }
        if (doorBeToSync != null) {
            doorBeToSync.sync();
            if (syncDoorCloseEvent) {
                doorBeToSync.syncBlockEvent(1, 0);
            }
        } else if (syncNonDoorBe) {
            level.sendBlockUpdated(pos, next, next, Block.UPDATE_CLIENTS);
        }
    }

    static String normalizeKeyName(String keyName) {
        return DoorBlockEntity.normalizeKeyName(keyName);
    }

    public static boolean isResettableBlock(ServerLevel level, BlockState state, BlockEntity be) {
        Block b = state.getBlock();
        if (b instanceof LockableButtonBlock || b instanceof SmallDoorBlock || b instanceof TicketGateBlock
                || b instanceof ToiletBlock
                || b instanceof FoodPlatterBlock || b instanceof SprinklerBlock || b instanceof NeonPillarBlock
                || b instanceof NeonTubeBlock || b instanceof LightBlockInterface
                || b instanceof ToggleableFacingLightBlock || b instanceof VentHatchBlock
                || b instanceof AutoResetBlockInterface) {
            return true;
        }
        if (b instanceof TrimmedBedBlock) {
            return state.getValue(TrimmedBedBlock.PART) == BedPart.HEAD;
        }
        if (b instanceof LecternBlock) {
            return be instanceof LecternBlockEntity;
        }
        return false;
    }
}
