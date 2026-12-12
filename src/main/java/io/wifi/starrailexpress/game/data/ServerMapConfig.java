// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game.data;
import com.google.gson.Gson;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.game.data.MapConfig.MapEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
public class ServerMapConfig {
    private static final Gson gson = new Gson();
    private static ServerMapConfig instance;
    private transient Path configPath;
    private List<MapConfig.MapEntry> maps;
    public static synchronized ServerMapConfig getInstance(ServerLevel sl) { return getInstance(sl.getServer()); }
    public static synchronized ServerMapConfig getInstance(MinecraftServer sl) {
        return forWorld(sl.getWorldPath(LevelResource.ROOT));
    }
    static synchronized ServerMapConfig forWorld(Path root) {
        Path path = root.resolve("train_vote_maps.json").toAbsolutePath().normalize();
        if (instance == null || !path.equals(instance.configPath)) {
            reset();
            instance = loadOrCreateConfig(path);
        }
        return instance;
    }
    public static synchronized void reset() {
        instance = null;
        cache_maps = new ArrayList<>();
    }
    public static synchronized void reload(MinecraftServer sl) {
        reset();
        getInstance(sl);
    }
    public static synchronized void reload(ServerLevel sl) { reload(sl.getServer()); }
    public List<MapEntry> getRandomMaps() { return getRandomMaps(SREConfig.instance().mapRandomCount); }
    public static List<MapEntry> cache_maps = new ArrayList<>();
    public List<MapEntry> getRandomMaps(int count) {
        if (SRE.SERVER == null) { return getRandomMaps(count, null); }
        return getRandomMaps(count, "murder");
    }
    public List<MapEntry> getRandomMaps(int count, String gameMode) {
        ArrayList<MapEntry> a = new ArrayList<>(this.maps);
        int pCount = -1;
        if (SRE.SERVER != null) { pCount = SRE.SERVER.getPlayerCount(); }
        final int playerCount = pCount;
        a.removeIf(mapEntry -> !mapEntry.canSelect || (!mapEntry.isSupportedGameMode(gameMode)) || (playerCount >= 0
                                && ((mapEntry.maxCount >= 0 && playerCount > mapEntry.maxCount)
                                        || (mapEntry.minCount >= 0 && playerCount < mapEntry.minCount))));
        if (count < 0) {
            cache_maps = a;
            return a;
        }
        Collections.shuffle(a);
        List<MapEntry> mapEntries = a.subList(0, count);
        cache_maps = mapEntries;
        return mapEntries;
    }
    private static ServerMapConfig loadOrCreateConfig(Path configPath) {
        ServerMapConfig config = new ServerMapConfig();
        config.configPath = configPath;
        if (Files.exists(configPath)) {
            try (BufferedReader reader = Files.newBufferedReader(configPath, StandardCharsets.UTF_8)) {
                MapConfig loadedConfig = gson.fromJson(reader, MapConfig.class);
                if (loadedConfig != null && loadedConfig.getMaps() != null) {
                    config.maps = loadedConfig.getMaps();
                    return config;
                }
            } catch (IOException e) { e.printStackTrace(); }
        }
        MapConfig defaultConfig = MapConfig.createDefaultConfig();
        config.maps = defaultConfig.getMaps();
        config.saveConfig(configPath);
        return config;
    }
    public void saveConfig(MinecraftServer sl) {
        Path target = sl.getWorldPath(LevelResource.ROOT).resolve("train_vote_maps.json").toAbsolutePath().normalize();
        if (configPath != null && !configPath.equals(target)) {
            SRE.LOGGER.warn("Ignoring map configuration from a different world");
            return;
        }
        saveConfig(target);
    }
    private void saveConfig(Path configPath) {
        try {
            Files.createDirectories(configPath.getParent());
            MapConfig tempConfig = new MapConfig();
            tempConfig.maps = this.maps;
            try (Writer writer = Files.newBufferedWriter(configPath, StandardCharsets.UTF_8)) {
                gson.toJson(tempConfig, writer);
            }
        } catch (IOException e) { e.printStackTrace(); }
    }
    public List<MapConfig.MapEntry> getMaps() { return maps; }
    public MapConfig.MapEntry getMapById(String id) {
        if (maps != null) {
            for (MapConfig.MapEntry entry : maps) {
                if (entry.getId().equals(id)) { return entry; }
            }
        }
        return null;
    }
}
