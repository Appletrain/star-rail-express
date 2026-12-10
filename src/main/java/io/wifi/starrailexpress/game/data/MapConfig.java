// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game.data;
import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import net.minecraft.core.BlockPos;
import java.util.ArrayList;
import java.util.List;
public class MapConfig {
    public static final Gson gson = new Gson();
    public static MapConfig instance;
    @SerializedName("maps")
    public List<MapEntry> maps;
    public static class MapEntry {
        @SerializedName("id")
        public String id;
        @SerializedName("displayName")
        public String displayName;
        @SerializedName("mincount")
        public int minCount = -1;
        @SerializedName("maxcount")
        public int maxCount = -1;
        @SerializedName("canSelect")
        public boolean canSelect = true;
        @SerializedName("description")
        public String description;
        @SerializedName("color")
        public String color;
        @SerializedName("gameModes")
        public List<String> gameModes = new ArrayList<>();
        public transient int parsedColor;
        public MapEntry(String id, String displayName, String description, String color, int maxCount) {
            this.id = id;
            this.displayName = displayName;
            this.description = description;
            this.color = color;
            this.parsedColor = parseColor(color);
            this.maxCount = maxCount;
        }
        public MapEntry() {
        }
        public String getId() { return id; }
        public String getDisplayName() { return displayName; }
        public String getDescription() { return description; }
        public int getColor() {
            if (parsedColor == 0) { parsedColor = parseColor(color); }
            return parsedColor;
        }
        public int parseColor(String colorStr) {
            if (colorStr != null && colorStr.startsWith("0x")) {
                try {
                    return (int) Long.parseLong(colorStr.substring(2), 16);
                } catch (NumberFormatException e) { return 0xFFFFFFFF; }
            }
            return 0xFFFFFFFF;
        }
        public boolean isSupportedGameMode(String gameModePath) {
            if (gameModePath == null || gameModes == null || gameModes.isEmpty() || gameModes.getFirst().isBlank())
                return true;
            return gameModes.contains(gameModePath);
        }
        public String getColorStr() { return color; }
    }
    public List<MapEntry> getMaps() { return maps; }
    public static synchronized MapConfig getInstance() {
        if (instance == null) { instance = loadConfig(); }
        return instance;
    }
    public static synchronized void reload() { instance = loadConfig(); }
    public static MapConfig loadConfig() { return createDefaultConfig(); }
    public static MapConfig createDefaultConfig() {
        MapConfig config = new MapConfig();
        config.maps = java.util.Arrays.asList(new MapEntry("random", "gui.sre.map_selector.random",
                        "gui.sre.map_selector.random.desc", "0xFF4CC9F0", 100));
        return config;
    }
    public MapEntry getMapById(String id) {
        if (maps != null) {
            for (MapEntry entry : maps) {
                if (entry.getId().equals(id)) { return entry; }
            }
        }
        return null;
    }
}
