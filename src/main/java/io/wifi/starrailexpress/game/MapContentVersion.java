// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.utils.MapScannerManager;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Tracks a reliable map content version token per {@code (worldRoot, mapName)} and broadcasts
 * edit-invalidation signals to L1/L2 task-block and template caches.
 *
 * <p>The token combines the SHA-256 hash of {@code train_maps/<mapName>.json} (detecting live or
 * offline config edits/replacements) with a persisted monotonic edit generation (detecting in-world
 * block edits, forced rescans, or same-content re-saves).
 */
public final class MapContentVersion {
    @FunctionalInterface
    public interface EditListener {
        void onMapEdited(ServerLevel level, String normalizedMapName);
    }

    private record FileDigestCache(java.time.Instant mtime, long size, String sha256) {}

    private static final Logger LOGGER = LoggerFactory.getLogger(MapContentVersion.class);
    private static final String META_DIR = "map_cache_meta";
    private static final String VERSIONS_FILE = "map_versions.json";
    private static final String INLINE_KEY = "__inline__";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type VERSIONS_MAP_TYPE = new TypeToken<Map<String, Long>>() {}.getType();

    private static final Map<Path, FileDigestCache> FILE_DIGESTS = new ConcurrentHashMap<>();
    private static final Map<Path, Map<String, Long>> WORLD_EDIT_GENERATIONS = new ConcurrentHashMap<>();
    private static final List<EditListener> LISTENERS = new CopyOnWriteArrayList<>();

    private MapContentVersion() {}

    public static void registerEditListener(EditListener listener) {
        if (listener != null && !LISTENERS.contains(listener)) {
            LISTENERS.add(listener);
        }
    }

    public static void unregisterEditListener(EditListener listener) {
        if (listener != null) {
            LISTENERS.remove(listener);
        }
    }

    public static void clearServerCaches() {
        FILE_DIGESTS.clear();
        WORLD_EDIT_GENERATIONS.clear();
    }

    public static String normalizeMapKey(@Nullable String mapName) {
        if (mapName == null) return "";
        String value = mapName.trim().replace('\\', '/');
        if (value.endsWith(".json")) {
            value = value.substring(0, value.length() - 5);
        }
        return value;
    }

    public static String resolveVersion(@Nullable ServerLevel level, @Nullable String mapName) {
        if (level == null || level.getServer() == null) {
            return "v2:unbound:0";
        }
        Path worldRoot = level.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        return resolveVersion(worldRoot, mapName);
    }

    public static String resolveVersion(Path worldRoot, @Nullable String mapName) {
        if (worldRoot == null) return "v2:unbound:0";
        Path normalizedRoot = worldRoot.toAbsolutePath().normalize();
        String key = normalizeMapKey(mapName);
        if (key.isEmpty()) {
            long editGen = getEditGeneration(normalizedRoot, INLINE_KEY);
            return "v2:inline:" + editGen;
        }
        String fileHash = resolveMapConfigSha256(normalizedRoot, key);
        long editGen = getEditGeneration(normalizedRoot, key);
        return "v2:" + fileHash + ":" + editGen;
    }

    public static long markMapEdited(@Nullable ServerLevel level, @Nullable String mapName) {
        if (level == null || level.getServer() == null) return 0L;
        Path worldRoot = level.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        String normalizedName = normalizeMapKey(mapName);
        long nextGen = markMapEdited(worldRoot, normalizedName);
        MapScannerManager.invalidateMap(level, normalizedName);
        ChunkSectionPaletteResetEngine.invalidateDimension(level.dimension());
        for (EditListener listener : LISTENERS) {
            try {
                listener.onMapEdited(level, normalizedName);
            } catch (RuntimeException e) {
                LOGGER.warn("MapContentVersion edit listener failed for map {}", normalizedName, e);
            }
        }
        return nextGen;
    }

    public static long markMapEdited(Path worldRoot, @Nullable String mapName) {
        if (worldRoot == null) return 0L;
        Path normalizedRoot = worldRoot.toAbsolutePath().normalize();
        String key = normalizeMapKey(mapName);
        String storeKey = key.isEmpty() ? INLINE_KEY : key;
        if (!key.isEmpty()) {
            Path configPath = resolveMapConfigPath(normalizedRoot, key);
            if (configPath != null) {
                FILE_DIGESTS.remove(configPath);
            }
        }
        Map<String, Long> generations = loadWorldGenerations(normalizedRoot);
        long next;
        synchronized (generations) {
            next = generations.getOrDefault(storeKey, 0L) + 1L;
            generations.put(storeKey, next);
            if (!key.isEmpty()) {
                persistWorldGenerations(normalizedRoot, generations);
            }
        }
        return next;
    }

    public static boolean markAreaBlockEdited(@Nullable ServerLevel level, @Nullable BlockPos pos) {
        return level != null && pos != null && markAreaEdited(level, new BoundingBox(pos));
    }

    /** Invalidate once per successful command, even for a fill spanning many sections. */
    public static boolean markAreaEdited(@Nullable ServerLevel level, BoundingBox changed) {
        if (level == null) return false;
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        if (areas == null) return false;
        boolean trackPaste = areas.areasSettings.noReset
                || !SREGameWorldComponent.KEY.get(level).isRunning();
        if (!intersects(areas.getResetTemplateArea(), changed)
                && !(trackPaste && intersects(areas.getResetPasteArea(), changed))) return false;
        markMapEdited(level, areas.mapName);
        return true;
    }

    private static boolean intersects(@Nullable AABB area, BoundingBox changed) {
        return area != null && BoundingBox.fromCorners(BlockPos.containing(area.getMinPosition()),
                BlockPos.containing(area.getMaxPosition())).intersects(changed);
    }

    private static long getEditGeneration(Path worldRoot, String storeKey) {
        Map<String, Long> generations = loadWorldGenerations(worldRoot);
        synchronized (generations) {
            return generations.getOrDefault(storeKey, 0L);
        }
    }

    private static Map<String, Long> loadWorldGenerations(Path worldRoot) {
        return WORLD_EDIT_GENERATIONS.computeIfAbsent(worldRoot, root -> {
            Map<String, Long> loaded = new LinkedHashMap<>();
            Path file = versionsFile(root);
            if (Files.isRegularFile(file)) {
                try {
                    String raw = Files.readString(file, StandardCharsets.UTF_8);
                    Map<String, Long> parsed = GSON.fromJson(raw, VERSIONS_MAP_TYPE);
                    if (parsed != null) {
                        for (var entry : parsed.entrySet()) {
                            if (entry.getKey() != null && !entry.getKey().isBlank()
                                    && entry.getValue() != null && entry.getValue() >= 0L) {
                                loaded.put(entry.getKey(), entry.getValue());
                            }
                        }
                    }
                } catch (Exception e) {
                    LOGGER.warn("Failed reading map version metadata from {}", file, e);
                }
            }
            return loaded;
        });
    }

    private static void persistWorldGenerations(Path worldRoot, Map<String, Long> generations) {
        Path file = versionsFile(worldRoot);
        Map<String, Long> diskView = new LinkedHashMap<>();
        for (var entry : generations.entrySet()) {
            if (!INLINE_KEY.equals(entry.getKey())) {
                diskView.put(entry.getKey(), entry.getValue());
            }
        }
        if (diskView.isEmpty()) return;
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(diskView), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOGGER.warn("Failed persisting map version metadata to {}", file, e);
        }
    }

    private static Path versionsFile(Path worldRoot) {
        return worldRoot.resolve(META_DIR).resolve(VERSIONS_FILE).normalize();
    }

    private static @Nullable Path resolveMapConfigPath(Path worldRoot, String normalizedKey) {
        if (normalizedKey.isBlank() || normalizedKey.length() > 128
                || normalizedKey.startsWith("/") || normalizedKey.endsWith("/")
                || normalizedKey.contains("..") || normalizedKey.contains(":")) {
            return null;
        }
        Path mapsDir = worldRoot.resolve("train_maps").toAbsolutePath().normalize();
        Path candidate = mapsDir.resolve(normalizedKey + ".json").normalize();
        return candidate.startsWith(mapsDir) ? candidate : null;
    }

    private static String resolveMapConfigSha256(Path worldRoot, String normalizedKey) {
        Path configPath = resolveMapConfigPath(worldRoot, normalizedKey);
        if (configPath == null || !Files.isRegularFile(configPath)) {
            if (configPath != null) FILE_DIGESTS.remove(configPath);
            return "absent";
        }
        try {
            java.time.Instant mtime = Files.getLastModifiedTime(configPath).toInstant();
            long size = Files.size(configPath);
            FileDigestCache cached = FILE_DIGESTS.get(configPath);
            if (cached != null && cached.mtime().equals(mtime) && cached.size() == size) {
                return cached.sha256();
            }
            byte[] content = Files.readAllBytes(configPath);
            String sha256 = sha256Hex(content);
            FILE_DIGESTS.put(configPath, new FileDigestCache(mtime, size, sha256));
            return sha256;
        } catch (IOException e) {
            LOGGER.warn("Failed hashing map config {}", configPath, e);
            return "unreadable";
        }
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
