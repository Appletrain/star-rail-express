// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.builder;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
public class BuilderWallPositions {
    private static final Map<ResourceKey<Level>, ConcurrentHashMap<BlockPos, Integer>> LEVEL_POSITIONS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<BlockPos, Integer> GLOBAL_POSITIONS = new ConcurrentHashMap<>();
    public static void addWall(Set<BlockPos> positions) {
        if (positions == null || positions.isEmpty()) { return; }
        addPositions(GLOBAL_POSITIONS, positions);
    }
    public static void removeWall(Set<BlockPos> positions) {
        if (positions == null || positions.isEmpty()) { return; }
        removePositions(GLOBAL_POSITIONS, positions);
    }
    public static void addWall(Level level, Collection<BlockPos> positions) {
        if (positions == null || positions.isEmpty()) { return; }
        if (level != null) {
            ConcurrentHashMap<BlockPos, Integer> levelMap = LEVEL_POSITIONS.computeIfAbsent(level.dimension(),
                    ignored -> new ConcurrentHashMap<>());
            addPositions(levelMap, positions);
        }
        addPositions(GLOBAL_POSITIONS, positions);
    }
    public static void removeWall(Level level, Collection<BlockPos> positions) {
        if (positions == null || positions.isEmpty()) { return; }
        if (level != null) {
            ResourceKey<Level> dim = level.dimension();
            ConcurrentHashMap<BlockPos, Integer> levelMap = LEVEL_POSITIONS.get(dim);
            if (levelMap != null) {
                removePositions(levelMap, positions);
                if (levelMap.isEmpty()) { LEVEL_POSITIONS.remove(dim, levelMap); }
            }
        }
        removePositions(GLOBAL_POSITIONS, positions);
    }
    public static boolean isWallAt(BlockPos pos) {
        return pos != null && GLOBAL_POSITIONS.containsKey(pos);
    }
    public static boolean isWallAt(Level level, BlockPos pos) {
        if (pos == null) { return false; }
        if (level == null) { return isWallAt(pos); }
        ConcurrentHashMap<BlockPos, Integer> levelMap = LEVEL_POSITIONS.get(level.dimension());
        return levelMap != null && levelMap.containsKey(pos);
    }
    public static boolean hasWallsInLevel(Level level) {
        if (level == null) { return !GLOBAL_POSITIONS.isEmpty(); }
        ConcurrentHashMap<BlockPos, Integer> levelMap = LEVEL_POSITIONS.get(level.dimension());
        return levelMap != null && !levelMap.isEmpty();
    }
    public static Set<BlockPos> getActivePositions() { return Collections.unmodifiableSet(Set.copyOf(GLOBAL_POSITIONS.keySet())); }
    public static void clearLevel(Level level) {
        if (level == null) { return; }
        ConcurrentHashMap<BlockPos, Integer> removed = LEVEL_POSITIONS.remove(level.dimension());
        if (removed != null) {
            for (Map.Entry<BlockPos, Integer> entry : removed.entrySet()) {
                int count = entry.getValue();
                if (count > 0) {
                    GLOBAL_POSITIONS.computeIfPresent(entry.getKey(), (k, v) -> v > count ? v - count : null);
                }
            }
        }
    }
    public static void clearAll() {
        LEVEL_POSITIONS.clear();
        GLOBAL_POSITIONS.clear();
    }
    private static void addPositions(ConcurrentHashMap<BlockPos, Integer> map, Collection<BlockPos> positions) {
        for (BlockPos pos : positions) {
            if (pos != null) { map.merge(pos.immutable(), 1, Integer::sum); }
        }
    }
    private static void removePositions(ConcurrentHashMap<BlockPos, Integer> map, Collection<BlockPos> positions) {
        for (BlockPos pos : positions) {
            if (pos != null) { map.computeIfPresent(pos, (k, v) -> v > 1 ? v - 1 : null); }
        }
    }
}
