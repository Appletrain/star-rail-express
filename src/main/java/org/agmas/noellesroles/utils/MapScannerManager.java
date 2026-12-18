// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.utils;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.MapContentVersion;
import io.wifi.starrailexpress.game.MapResetManager;
import io.wifi.starrailexpress.game.MapResetManager.CachedBlockPos;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

public class MapScannerManager {
    public static final int CACHE_SCHEMA_VERSION = 2;
    public static final String STATUS_COMPLETE = "COMPLETE";
    private static final int MAX_MEMORY_CACHE_ENTRIES = 16;

    public enum ScanState {
        UNSCANNED,
        COMPLETE,
        FAILED
    }

    public record ScanContext(
            String worldId,
            String dimensionId,
            String mapName,
            int minX,
            int minY,
            int minZ,
            int maxX,
            int maxY,
            int maxZ,
            int templateMinX,
            int templateMinY,
            int templateMinZ,
            int templateMaxX,
            int templateMaxY,
            int templateMaxZ,
            String mapVersion) {
        public ScanContext {
            worldId = worldId == null ? "" : worldId;
            dimensionId = dimensionId == null ? "" : dimensionId;
            mapName = mapName == null ? "" : mapName;
            mapVersion = mapVersion == null ? "" : mapVersion;
        }

        boolean contains(BlockPos pos) {
            return pos != null
                    && pos.getX() >= minX && pos.getX() <= maxX
                    && pos.getY() >= minY && pos.getY() <= maxY
                    && pos.getZ() >= minZ && pos.getZ() <= maxZ;
        }
    }

    public record ScanSnapshot(
            Map<BlockPos, Integer> taskBlocks,
            Set<String> minigameIds,
            Set<String> sabotageMinigameIds) {
        public ScanSnapshot {
            taskBlocks = taskBlocks == null ? Map.of() : Map.copyOf(taskBlocks);
            minigameIds = minigameIds == null ? Set.of() : Set.copyOf(minigameIds);
            sabotageMinigameIds = sabotageMinigameIds == null ? Set.of() : Set.copyOf(sabotageMinigameIds);
        }
    }

    private record DimensionSlotKey(String worldId, String dimensionId) {}

    private record DimensionState(ScanState state, @Nullable ScanContext context) {}

    public static class MapScannerInfo {
        public CachedBlockPos pos;
        public int type;

        public MapScannerInfo(BlockPos pos, int type) {
            this.pos = new CachedBlockPos(pos);
            this.type = type;
        }
    }

    public static class MapScannerInfos {
        public int schemaVersion;
        public String status;
        public ScanContext context;
        public ArrayList<MapScannerInfo> infos;
        public ArrayList<String> minigameIds;
        public ArrayList<String> sabotageMinigameIds;

        public MapScannerInfos(HashMap<BlockPos, Integer> blocks) {
            this(blocks, new HashSet<>(), new HashSet<>());
        }

        public MapScannerInfos(HashMap<BlockPos, Integer> blocks, HashSet<String> minigameIds) {
            this(blocks, minigameIds, new HashSet<>());
        }

        public MapScannerInfos(HashMap<BlockPos, Integer> blocks, HashSet<String> minigameIds, HashSet<String> sabotageMinigameIds) {
            this(null, blocks, minigameIds, sabotageMinigameIds);
        }

        public MapScannerInfos(@Nullable ScanContext context, Map<BlockPos, Integer> blocks,
                Set<String> minigameIds, Set<String> sabotageMinigameIds) {
            this.schemaVersion = CACHE_SCHEMA_VERSION;
            this.status = STATUS_COMPLETE;
            this.context = context;
            this.infos = new ArrayList<>(blocks == null ? 0 : blocks.size());
            if (blocks != null) {
                for (var entry : blocks.entrySet()) {
                    if (entry.getKey() != null && entry.getValue() != null) {
                        infos.add(new MapScannerInfo(entry.getKey(), entry.getValue()));
                    }
                }
            }
            this.minigameIds = new ArrayList<>(minigameIds == null ? Set.of() : minigameIds);
            this.sabotageMinigameIds = new ArrayList<>(sabotageMinigameIds == null ? Set.of() : sabotageMinigameIds);
        }

        public HashMap<BlockPos, Integer> getInfos() {
            var blocks = new HashMap<BlockPos, Integer>(this.infos == null ? 0 : this.infos.size());
            if (this.infos != null) {
                for (var info : this.infos) {
                    if (info != null && info.pos != null) {
                        blocks.put(info.pos.getBlockPos(), info.type);
                    }
                }
            }
            return blocks;
        }

        public HashSet<String> getMinigameIds() {
            return this.minigameIds != null ? new HashSet<>(this.minigameIds) : new HashSet<>();
        }

        public HashSet<String> getSabotageMinigameIds() {
            return this.sabotageMinigameIds != null ? new HashSet<>(this.sabotageMinigameIds) : new HashSet<>();
        }

        public Optional<ScanSnapshot> validated(@Nullable ScanContext expected) {
            if (expected == null
                    || schemaVersion != CACHE_SCHEMA_VERSION
                    || !STATUS_COMPLETE.equals(status)
                    || !expected.equals(context)
                    || infos == null
                    || minigameIds == null
                    || sabotageMinigameIds == null) {
                return Optional.empty();
            }
            Map<BlockPos, Integer> blocks = new HashMap<>(infos.size());
            for (MapScannerInfo info : infos) {
                if (info == null || info.pos == null) {
                    return Optional.empty();
                }
                BlockPos pos = info.pos.getBlockPos();
                if (!expected.contains(pos)) {
                    return Optional.empty();
                }
                blocks.put(pos, info.type);
            }
            return Optional.of(new ScanSnapshot(blocks, getMinigameIds(), getSabotageMinigameIds()));
        }
    }

    /**
     * Pure cache coordinator separating unscanned / complete (including empty) / failed states,
     * memory LRU hits, contextual v2 disk cache hits, and in-flight coalescing.
     */
    public static final class CacheCoordinator {
        private final Object lock = new Object();
        private final Map<ScanContext, ScanSnapshot> memoryCache = new LinkedHashMap<>(MAX_MEMORY_CACHE_ENTRIES + 1, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<ScanContext, ScanSnapshot> eldest) {
                return size() > MAX_MEMORY_CACHE_ENTRIES;
            }
        };
        private final Map<DimensionSlotKey, DimensionState> dimensionStates = new HashMap<>();
        private final Set<ScanContext> inFlight = Collections.newSetFromMap(new ConcurrentHashMap<>());

        public Optional<ScanSnapshot> tryLoad(ScanContext context, @Nullable Path diskPath) {
            if (context == null) return Optional.empty();
            synchronized (lock) {
                ScanSnapshot mem = memoryCache.get(context);
                if (mem != null) {
                    dimensionStates.put(slotKey(context), new DimensionState(ScanState.COMPLETE, context));
                    return Optional.of(mem);
                }
            }
            Optional<ScanSnapshot> disk = loadSnapshotFromDisk(diskPath, context);
            if (disk.isPresent()) {
                ScanSnapshot snapshot = disk.get();
                synchronized (lock) {
                    memoryCache.put(context, snapshot);
                    dimensionStates.put(slotKey(context), new DimensionState(ScanState.COMPLETE, context));
                }
            }
            return disk;
        }

        public @Nullable ScanSnapshot loadOrScan(ScanContext context, @Nullable Path diskPath, Supplier<ScanSnapshot> scanner) {
            if (context == null) return null;
            Optional<ScanSnapshot> cached = tryLoad(context, diskPath);
            if (cached.isPresent()) {
                return cached.get();
            }
            return scanAndStore(context, diskPath, scanner);
        }

        public @Nullable ScanSnapshot forceScan(ScanContext context, @Nullable Path diskPath, Supplier<ScanSnapshot> scanner) {
            if (context == null) return null;
            invalidateContext(context);
            return scanAndStore(context, diskPath, scanner);
        }

        private @Nullable ScanSnapshot scanAndStore(ScanContext context, @Nullable Path diskPath, Supplier<ScanSnapshot> scanner) {
            if (!inFlight.add(context)) {
                return null;
            }
            try {
                ScanSnapshot snapshot = scanner.get();
                if (snapshot == null) {
                    markFailed(context);
                    return null;
                }
                synchronized (lock) {
                    memoryCache.put(context, snapshot);
                    dimensionStates.put(slotKey(context), new DimensionState(ScanState.COMPLETE, context));
                }
                saveSnapshotToDisk(diskPath, context, snapshot);
                return snapshot;
            } catch (RuntimeException | Error failure) {
                markFailed(context);
                throw failure;
            } finally {
                inFlight.remove(context);
            }
        }

        public void recordCompleted(ScanContext context, ScanSnapshot snapshot) {
            if (context == null || snapshot == null) return;
            synchronized (lock) {
                memoryCache.put(context, snapshot);
                dimensionStates.put(slotKey(context), new DimensionState(ScanState.COMPLETE, context));
            }
        }

        public void markFailed(ScanContext context) {
            if (context == null) return;
            synchronized (lock) {
                memoryCache.remove(context);
                dimensionStates.put(slotKey(context), new DimensionState(ScanState.FAILED, context));
            }
        }

        public ScanState stateOf(String worldId, String dimensionId) {
            synchronized (lock) {
                DimensionState state = dimensionStates.get(new DimensionSlotKey(worldId, dimensionId));
                return state == null ? ScanState.UNSCANNED : state.state();
            }
        }

        public void invalidateContext(ScanContext context) {
            if (context == null) return;
            synchronized (lock) {
                memoryCache.remove(context);
                DimensionSlotKey key = slotKey(context);
                DimensionState current = dimensionStates.get(key);
                if (current != null && context.equals(current.context())) {
                    dimensionStates.remove(key);
                }
            }
        }

        public void invalidateMap(String worldId, String normalizedMapName) {
            String target = MapContentVersion.normalizeMapKey(normalizedMapName);
            synchronized (lock) {
                memoryCache.keySet().removeIf(k -> k.worldId().equals(worldId)
                        && (target.isEmpty() || MapContentVersion.normalizeMapKey(k.mapName()).equals(target)));
                dimensionStates.entrySet().removeIf(e -> e.getKey().worldId().equals(worldId)
                        && (e.getValue().context() == null
                        || target.isEmpty()
                        || MapContentVersion.normalizeMapKey(e.getValue().context().mapName()).equals(target)));
            }
        }

        public void clear() {
            synchronized (lock) {
                memoryCache.clear();
                dimensionStates.clear();
            }
            inFlight.clear();
        }

        private static DimensionSlotKey slotKey(ScanContext context) {
            return new DimensionSlotKey(context.worldId(), context.dimensionId());
        }
    }

    public static Gson gson = new Gson();
    private static final CacheCoordinator COORDINATOR = new CacheCoordinator();

    public static void clearMemoryCache() {
        COORDINATOR.clear();
    }

    public static void invalidateMap(@Nullable ServerLevel world, @Nullable String mapName) {
        if (world == null || world.getServer() == null) return;
        String worldId = world.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().toString();
        COORDINATOR.invalidateMap(worldId, mapName);
    }

    public static ScanState getDimensionState(@Nullable ServerLevel world) {
        if (world == null || world.getServer() == null) return ScanState.UNSCANNED;
        String worldId = world.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().toString();
        return COORDINATOR.stateOf(worldId, world.dimension().location().toString());
    }

    public static void loadOrScanAndSaveScannerArea(ServerLevel serverWorld, AreasWorldComponent areas) {
        loadOrScan(serverWorld, areas);
        SREPlayerTaskComponent.onTaskBlocksReady(serverWorld, areas);
    }

    private static void loadOrScan(ServerLevel serverWorld, AreasWorldComponent areas) {
        if (serverWorld == null || areas == null || areas.areasSettings.noReset) return;
        ScanContext ctx = buildContext(serverWorld, areas);
        if (ctx == null) return;
        Path cachePath = resolveCachePath(serverWorld, areas.mapName);
        Optional<ScanSnapshot> cached = COORDINATOR.tryLoad(ctx, cachePath);
        if (cached.isPresent()) {
            applySnapshot(areas, cached.get());
            return;
        }
        try {
            COORDINATOR.loadOrScan(ctx, cachePath, () -> runWorldScan(serverWorld, areas));
        } catch (RuntimeException | Error failure) {
            if (GameUtils.taskBlocks != null) GameUtils.taskBlocks.clear();
            throw failure;
        }
    }

    public static void scanAndSaveScannerArea(ServerLevel serverWorld, AreasWorldComponent areas) {
        if (serverWorld == null || areas == null || areas.areasSettings.noReset) return;
        MapContentVersion.markMapEdited(serverWorld, areas.mapName);
        ScanContext ctx = buildContext(serverWorld, areas);
        if (ctx == null) return;
        Path cachePath = resolveCachePath(serverWorld, areas.mapName);
        try {
            COORDINATOR.forceScan(ctx, cachePath, () -> runWorldScan(serverWorld, areas));
        } catch (RuntimeException | Error failure) {
            if (GameUtils.taskBlocks != null) GameUtils.taskBlocks.clear();
            throw failure;
        }
    }

    private static ScanSnapshot runWorldScan(ServerLevel serverWorld, AreasWorldComponent areas) {
        MapScanner.scanAllTaskBlocks(serverWorld);
        if (GameUtils.taskBlocks == null) GameUtils.taskBlocks = new HashMap<>();
        return new ScanSnapshot(GameUtils.taskBlocks, areas.availableMinigameIds, areas.sabotageMinigameIds);
    }

    private static void applySnapshot(AreasWorldComponent areas, ScanSnapshot snapshot) {
        if (GameUtils.taskBlocks == null) {
            GameUtils.taskBlocks = new HashMap<>();
        } else {
            GameUtils.taskBlocks.clear();
        }
        GameUtils.taskBlocks.putAll(snapshot.taskBlocks());
        boolean minigamesChanged = !areas.availableMinigameIds.equals(snapshot.minigameIds())
                || !areas.sabotageMinigameIds.equals(snapshot.sabotageMinigameIds());
        if (minigamesChanged) {
            areas.availableMinigameIds.clear();
            areas.availableMinigameIds.addAll(snapshot.minigameIds());
            areas.sabotageMinigameIds.clear();
            areas.sabotageMinigameIds.addAll(snapshot.sabotageMinigameIds());
            areas.sync();
        }
    }

    public static void saveArea(ServerLevel world) {
        if (world == null) return;
        var areaC = AreasWorldComponent.KEY.get(world);
        if (areaC == null) return;
        ScanContext ctx = buildContext(world, areaC);
        if (ctx == null) return;
        ScanSnapshot snapshot = new ScanSnapshot(
                GameUtils.taskBlocks == null ? Map.of() : GameUtils.taskBlocks,
                areaC.availableMinigameIds,
                areaC.sabotageMinigameIds);
        COORDINATOR.recordCompleted(ctx, snapshot);
        saveSnapshotToDisk(resolveCachePath(world, areaC.mapName), ctx, snapshot);
    }

    public static boolean loadArea(ServerLevel world) {
        if (GameUtils.taskBlocks == null) GameUtils.taskBlocks = new HashMap<>();
        if (world == null) {
            GameUtils.taskBlocks.clear();
            return false;
        }
        var areaC = AreasWorldComponent.KEY.get(world);
        if (areaC == null) {
            GameUtils.taskBlocks.clear();
            return false;
        }
        ScanContext ctx = buildContext(world, areaC);
        if (ctx == null) {
            GameUtils.taskBlocks.clear();
            return false;
        }
        Optional<ScanSnapshot> loaded = COORDINATOR.tryLoad(ctx, resolveCachePath(world, areaC.mapName));
        if (loaded.isEmpty()) {
            GameUtils.taskBlocks.clear();
            return false;
        }
        applySnapshot(areaC, loaded.get());
        return true;
    }

    public static @Nullable ScanContext buildContext(@Nullable ServerLevel world, @Nullable AreasWorldComponent areas) {
        if (world == null || world.getServer() == null || areas == null) return null;
        AABB template = areas.getResetTemplateArea();
        AABB paste = areas.getResetPasteArea();
        if (template == null || paste == null) return null;
        BlockPos backupMin = BlockPos.containing(template.getMinPosition());
        BlockPos backupMax = BlockPos.containing(template.getMaxPosition());
        BoundingBox backupBox = BoundingBox.fromCorners(backupMin, backupMax);
        BlockPos trainMin = BlockPos.containing(paste.getMinPosition());
        BoundingBox trainBox = BoundingBox.fromCorners(trainMin, trainMin.offset(backupBox.getLength()));
        String worldId = world.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().toString();
        String dimensionId = world.dimension().location().toString();
        String normalizedMapName = MapContentVersion.normalizeMapKey(areas.mapName);
        String mapVersion = MapContentVersion.resolveVersion(world, normalizedMapName);
        return new ScanContext(
                worldId,
                dimensionId,
                normalizedMapName,
                trainBox.minX(), trainBox.minY(), trainBox.minZ(),
                trainBox.maxX(), trainBox.maxY(), trainBox.maxZ(),
                backupBox.minX(), backupBox.minY(), backupBox.minZ(),
                backupBox.maxX(), backupBox.maxY(), backupBox.maxZ(),
                mapVersion);
    }

    public static @Nullable Path resolveCachePath(ServerLevel world, @Nullable String mapName) {
        if (world == null || mapName == null || mapName.isBlank()) return null;
        String dimId = world.dimension().location().toString();
        if ("minecraft:overworld".equals(dimId)) {
            return MapResetManager.resolveSafeCachePath(world, "map_scanner_caches", mapName);
        }
        String safeDim = dimId.replaceAll("[^A-Za-z0-9._-]", "_");
        return MapResetManager.resolveSafeCachePath(world, "map_scanner_caches", mapName + "__" + safeDim);
    }

    public static boolean saveSnapshotToDisk(@Nullable Path target, ScanContext context, ScanSnapshot snapshot) {
        if (target == null || context == null || snapshot == null) return false;
        try {
            Files.createDirectories(target.getParent());
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                gson.toJson(new MapScannerInfos(context, snapshot.taskBlocks(), snapshot.minigameIds(),
                        snapshot.sabotageMinigameIds()), writer);
            }
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (Exception e) {
            SRE.LOGGER.warn("Failed saving scanner cache for map {}", context.mapName(), e);
            return false;
        }
    }

    public static Optional<ScanSnapshot> loadSnapshotFromDisk(@Nullable Path target, ScanContext expected) {
        if (target == null || expected == null || !Files.isRegularFile(target)) {
            return Optional.empty();
        }
        try (Reader reader = Files.newBufferedReader(target, StandardCharsets.UTF_8)) {
            JsonObject jsonObject = JsonParser.parseReader(reader).getAsJsonObject();
            MapScannerInfos mapInfos = gson.fromJson(jsonObject, MapScannerInfos.class);
            return mapInfos == null ? Optional.empty() : mapInfos.validated(expected);
        } catch (Exception e) {
            SRE.LOGGER.warn("Failed loading scanner cache for map {}", expected.mapName(), e);
            return Optional.empty();
        }
    }
}
