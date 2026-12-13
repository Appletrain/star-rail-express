// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.LevelResource;
import org.agmas.noellesroles.utils.MapScannerManager;
import org.jetbrains.annotations.Nullable;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.regex.Pattern;
public class MapResetManager {
    private static final Pattern SAFE_MAP_ID = Pattern.compile("^[A-Za-z0-9_.-]{1,128}$");
    public static Gson gson = new Gson();
    public static class CachedBlockPos {
        int x, y, z;
        public CachedBlockPos(int x, int y, int z) { this.x = x; this.y = y; this.z = z; }
        public CachedBlockPos(BlockPos pos) { this(pos.getX(), pos.getY(), pos.getZ()); }
        public BlockPos getBlockPos() { return new BlockPos(this.x, this.y, this.z); }
    }
    public static class MapResetInfos {
        // Same world, dimension, map, template, effective paste bounds and version as task scans.
        private MapScannerManager.ScanContext context;
        public ArrayList<CachedBlockPos> blocks;
        public MapResetInfos(ArrayList<BlockPos> inputBlocks) {
            blocks = new ArrayList<>(inputBlocks.size());
            for (BlockPos block : inputBlocks) blocks.add(new CachedBlockPos(block));
        }
        public ArrayList<BlockPos> getAllBlockPos() {
            if (this.blocks == null) return new ArrayList<>();
            ArrayList<BlockPos> arr = new ArrayList<>(this.blocks.size());
            for (CachedBlockPos block : this.blocks) arr.add(block.getBlockPos());
            return arr;
        }
    }
    public static @Nullable Path resolveSafeCachePath(ServerLevel world, String subDir, @Nullable String mapName) {
        if (mapName == null || !SAFE_MAP_ID.matcher(mapName).matches() || mapName.contains("..")) return null;
        Path dir = world.getServer().getWorldPath(LevelResource.ROOT).resolve(subDir).toAbsolutePath().normalize();
        Path target = dir.resolve(mapName + ".cache.json").normalize();
        return target.startsWith(dir) ? target : null;
    }
    public static void scanArea(ServerLevel serverWorld, AreasWorldComponent areas) {
        GameUtils.resetPoints.clear();
        if (areas.areasSettings.noReset) return;
        BlockPos backupMin = BlockPos.containing(areas.getResetTemplateArea().getMinPosition());
        BlockPos backupMax = BlockPos.containing(areas.getResetTemplateArea().getMaxPosition());
        BoundingBox backupBox = BoundingBox.fromCorners(backupMin, backupMax);
        BlockPos trainMin = BlockPos.containing(areas.getResetPasteArea().getMinPosition());
        BoundingBox trainBox = BoundingBox.fromCorners(trainMin, trainMin.offset(backupBox.getLength()));
        int minCx = trainBox.minX() >> 4, maxCx = trainBox.maxX() >> 4;
        int minCz = trainBox.minZ() >> 4, maxCz = trainBox.maxZ() >> 4;
        int minY = Math.max(serverWorld.getMinBuildHeight(), trainBox.minY());
        int maxY = Math.min(serverWorld.getMaxBuildHeight() - 1, trainBox.maxY());
        BlockPos.MutableBlockPos mPos = new BlockPos.MutableBlockPos();
        for (int cx = minCx; cx <= maxCx; cx++) {
            int x0 = Math.max(trainBox.minX(), cx << 4), x1 = Math.min(trainBox.maxX(), (cx << 4) + 15);
            for (int cz = minCz; cz <= maxCz; cz++) {
                int z0 = Math.max(trainBox.minZ(), cz << 4), z1 = Math.min(trainBox.maxZ(), (cz << 4) + 15);
                LevelChunk chunk = serverWorld.getChunk(cx, cz);
                for (int sy = (minY >> 4); sy <= (maxY >> 4); sy++) {
                    int secIdx = chunk.getSectionIndex(sy << 4);
                    if (secIdx < 0 || secIdx >= chunk.getSections().length) continue;
                    LevelChunkSection sec = chunk.getSection(secIdx);
                    if (sec.hasOnlyAir()) continue;
                    int y0 = Math.max(minY, sy << 4), y1 = Math.min(maxY, (sy << 4) + 15);
                    for (int y = y0; y <= y1; y++) {
                        for (int z = z0; z <= z1; z++) {
                            for (int x = x0; x <= x1; x++) {
                                BlockState state = sec.getBlockState(x & 15, y & 15, z & 15);
                                if (state.isAir()) continue;
                                mPos.set(x, y, z);
                                BlockEntity be = chunk.getBlockEntity(mPos);
                                if (ChunkSectionPaletteResetEngine.isResettableBlock(serverWorld, state, be)) {
                                    GameUtils.resetPoints.add(mPos.immutable());
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    public static void saveArea(ServerLevel world) {
        var areaC = AreasWorldComponent.KEY.get(world);
        Path target = resolveSafeCachePath(world, "map_reset_point_caches", areaC.mapName);
        if (target == null) return;
        try {
            Files.createDirectories(target.getParent());
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                MapResetInfos infos = new MapResetInfos(GameUtils.resetPoints);
                infos.context = MapScannerManager.buildContext(world, areaC);
                gson.toJson(infos, writer);
            }
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            SRE.LOGGER.warn("Failed saving reset cache for map {}", areaC.mapName, e);
        }
    }
    public static void loadArea(ServerLevel world) {
        GameUtils.resetPoints.clear();
        var areaC = AreasWorldComponent.KEY.get(world);
        Path target = resolveSafeCachePath(world, "map_reset_point_caches", areaC.mapName);
        if (target == null || !Files.isRegularFile(target)) return;
        try (Reader reader = Files.newBufferedReader(target, StandardCharsets.UTF_8)) {
            JsonObject obj = JsonParser.parseReader(reader).getAsJsonObject();
            MapResetInfos infos = gson.fromJson(obj, MapResetInfos.class);
            // Legacy name-only files intentionally miss once and are rebuilt by a full reset.
            if (infos != null && infos.context != null && infos.context.equals(MapScannerManager.buildContext(world, areaC))) {
                GameUtils.resetPoints = infos.getAllBlockPos();
            }
        } catch (Exception e) {
            SRE.LOGGER.warn("Failed loading reset cache for map {}", areaC.mapName, e);
        }
    }
}
