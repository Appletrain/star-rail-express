// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.utils;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.MapResetManager;
import io.wifi.starrailexpress.game.MapResetManager.CachedBlockPos;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
public class MapScannerManager {
    public static class MapScannerInfo {
        public CachedBlockPos pos;
        public int type;
        public MapScannerInfo(BlockPos pos, int type) {
            this.pos = new CachedBlockPos(pos);
            this.type = type;
        }
    }
    public static class MapScannerInfos {
        public ArrayList<MapScannerInfo> infos;
        public ArrayList<String> minigameIds;
        public ArrayList<String> sabotageMinigameIds;
        public MapScannerInfos(HashMap<BlockPos, Integer> blocks) { this(blocks, new HashSet<>(), new HashSet<>()); }
        public MapScannerInfos(HashMap<BlockPos, Integer> blocks, HashSet<String> minigameIds) {
            this(blocks, minigameIds, new HashSet<>());
        }
        public MapScannerInfos(HashMap<BlockPos, Integer> blocks, HashSet<String> minigameIds, HashSet<String> sabotageMinigameIds) {
            this.infos = new ArrayList<>(blocks.size());
            for (var entry : blocks.entrySet()) infos.add(new MapScannerInfo(entry.getKey(), entry.getValue()));
            this.minigameIds = new ArrayList<>(minigameIds);
            this.sabotageMinigameIds = new ArrayList<>(sabotageMinigameIds);
        }
        public HashMap<BlockPos, Integer> getInfos() {
            var blocks = new HashMap<BlockPos, Integer>(this.infos == null ? 0 : this.infos.size());
            if (this.infos != null) { for (var info : this.infos) blocks.put(info.pos.getBlockPos(), info.type); }
            return blocks;
        }
        public HashSet<String> getMinigameIds() {
            return this.minigameIds != null ? new HashSet<>(this.minigameIds) : new HashSet<>();
        }
        public HashSet<String> getSabotageMinigameIds() {
            return this.sabotageMinigameIds != null ? new HashSet<>(this.sabotageMinigameIds) : new HashSet<>();
        }
    }
    public static Gson gson = new Gson();
    public static void loadOrScanAndSaveScannerArea(ServerLevel serverWorld, AreasWorldComponent areas) {
        if (areas.areasSettings.noReset || loadArea(serverWorld)) return;
        MapScanner.scanAllTaskBlocks(serverWorld);
        saveArea(serverWorld);
    }
    public static void scanAndSaveScannerArea(ServerLevel serverWorld, AreasWorldComponent areas) {
        if (areas.areasSettings.noReset) return;
        MapScanner.scanAllTaskBlocks(serverWorld);
        saveArea(serverWorld);
    }
    public static void saveArea(ServerLevel world) {
        var areaC = AreasWorldComponent.KEY.get(world);
        Path target = MapResetManager.resolveSafeCachePath(world, "map_scanner_caches", areaC.mapName);
        if (target == null) return;
        try {
            Files.createDirectories(target.getParent());
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                gson.toJson(new MapScannerInfos(GameUtils.taskBlocks, areaC.availableMinigameIds, areaC.sabotageMinigameIds), writer);
            }
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            SRE.LOGGER.warn("Failed saving scanner cache for map {}", areaC.mapName, e);
        }
    }
    public static boolean loadArea(ServerLevel world) {
        if (GameUtils.taskBlocks == null) GameUtils.taskBlocks = new HashMap<>();
        GameUtils.taskBlocks.clear();
        var areaC = AreasWorldComponent.KEY.get(world);
        Path target = MapResetManager.resolveSafeCachePath(world, "map_scanner_caches", areaC.mapName);
        if (target == null || !Files.isRegularFile(target)) return false;
        try (Reader reader = Files.newBufferedReader(target, StandardCharsets.UTF_8)) {
            JsonObject jsonObject = JsonParser.parseReader(reader).getAsJsonObject();
            MapScannerInfos mapinfos = gson.fromJson(jsonObject, MapScannerInfos.class);
            if (mapinfos == null || mapinfos.sabotageMinigameIds == null) return false;
            GameUtils.taskBlocks = mapinfos.getInfos();
            if (GameUtils.taskBlocks.isEmpty()) return false;
            areaC.availableMinigameIds.clear();
            areaC.availableMinigameIds.addAll(mapinfos.getMinigameIds());
            areaC.sabotageMinigameIds.clear();
            areaC.sabotageMinigameIds.addAll(mapinfos.getSabotageMinigameIds());
            return true;
        } catch (Exception e) {
            SRE.LOGGER.warn("Failed loading scanner cache for map {}", areaC.mapName, e);
            return false;
        }
    }
}
