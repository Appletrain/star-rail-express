// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.mirror;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Chunk-indexed registry of client-side {@code MirrorBlockEntity} positions and cached co-planar surface groups.
 * Eliminates periodic 7x7 chunk block-entity scans and repeated BFS grouping when mirror topology is unchanged.
 */
final class MirrorBlockIndex {
    record MirrorNode(Direction facing, int depth, int lateralMargin) {}

    record SurfaceGroup(BlockPos anchor, MirrorReflection.Surface surface, Vec3 apertureCenter) {}

    private final Long2ObjectOpenHashMap<Set<BlockPos>> mirrorsByChunk = new Long2ObjectOpenHashMap<>();
    private final Set<BlockPos> allPositions = new HashSet<>();
    private long topologyVersion;

    boolean isEmpty() {
        return this.allPositions.isEmpty();
    }

    int size() {
        return this.allPositions.size();
    }

    long topologyVersion() {
        return this.topologyVersion;
    }

    boolean contains(BlockPos pos) {
        return this.allPositions.contains(pos);
    }

    Set<BlockPos> positions() {
        return Collections.unmodifiableSet(this.allPositions);
    }

    boolean addMirror(BlockPos pos) {
        BlockPos immutable = pos.immutable();
        if (!this.allPositions.add(immutable)) {
            return false;
        }
        long chunkKey = ChunkPos.asLong(immutable.getX() >> 4, immutable.getZ() >> 4);
        this.mirrorsByChunk.computeIfAbsent(chunkKey, ignored -> new HashSet<>()).add(immutable);
        this.topologyVersion++;
        return true;
    }

    boolean removeMirror(BlockPos pos) {
        if (!this.allPositions.remove(pos)) {
            return false;
        }
        long chunkKey = ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4);
        Set<BlockPos> inChunk = this.mirrorsByChunk.get(chunkKey);
        if (inChunk != null) {
            inChunk.remove(pos);
            if (inChunk.isEmpty()) {
                this.mirrorsByChunk.remove(chunkKey);
            }
        }
        this.topologyVersion++;
        return true;
    }

    boolean replaceChunk(int chunkX, int chunkZ, Collection<BlockPos> mirrorsInChunk) {
        long chunkKey = ChunkPos.asLong(chunkX, chunkZ);
        Set<BlockPos> existing = this.mirrorsByChunk.get(chunkKey);
        if (mirrorsInChunk == null || mirrorsInChunk.isEmpty()) {
            return removeChunk(chunkX, chunkZ);
        }
        if (existing != null && existing.size() == mirrorsInChunk.size()) {
            boolean identical = true;
            for (BlockPos pos : mirrorsInChunk) {
                if (!existing.contains(pos)) {
                    identical = false;
                    break;
                }
            }
            if (identical) {
                return false;
            }
        }
        if (existing != null) {
            this.allPositions.removeAll(existing);
        }
        Set<BlockPos> replacement = new HashSet<>(mirrorsInChunk.size());
        for (BlockPos pos : mirrorsInChunk) {
            BlockPos immutable = pos.immutable();
            replacement.add(immutable);
            this.allPositions.add(immutable);
        }
        this.mirrorsByChunk.put(chunkKey, replacement);
        this.topologyVersion++;
        return true;
    }

    boolean removeChunk(int chunkX, int chunkZ) {
        long chunkKey = ChunkPos.asLong(chunkX, chunkZ);
        Set<BlockPos> removed = this.mirrorsByChunk.remove(chunkKey);
        if (removed == null || removed.isEmpty()) {
            return false;
        }
        this.allPositions.removeAll(removed);
        this.topologyVersion++;
        return true;
    }

    void markMetadataChanged(BlockPos pos) {
        if (this.allPositions.contains(pos)) {
            this.topologyVersion++;
        }
    }

    void clear() {
        this.mirrorsByChunk.clear();
        this.allPositions.clear();
        this.topologyVersion++;
    }

    static List<SurfaceGroup> buildGroups(
            Collection<BlockPos> indexedPositions,
            Function<BlockPos, @Nullable MirrorNode> nodeLookup
    ) {
        if (indexedPositions.isEmpty()) {
            return List.of();
        }
        Map<BlockPos, MirrorNode> nodes = new HashMap<>(indexedPositions.size());
        for (BlockPos pos : indexedPositions) {
            MirrorNode node = nodeLookup.apply(pos);
            if (node != null && node.facing().getAxis().isHorizontal()) {
                nodes.put(pos, node);
            }
        }
        if (nodes.isEmpty()) {
            return List.of();
        }

        List<SurfaceGroup> groups = new ArrayList<>();
        Set<BlockPos> visited = new HashSet<>(nodes.size());
        Deque<BlockPos> queue = new ArrayDeque<>();
        List<BlockPos> component = new ArrayList<>();

        for (BlockPos seed : nodes.keySet()) {
            if (!visited.add(seed)) {
                continue;
            }
            MirrorNode seedNode = nodes.get(seed);
            Direction facing = seedNode.facing();
            MirrorPlane plane = MirrorPlane.of(seed, facing);
            int layer = MirrorPlane.coord(seed, plane.axis());

            component.clear();
            queue.clear();
            queue.add(seed);

            while (!queue.isEmpty()) {
                BlockPos current = queue.poll();
                component.add(current);
                for (BlockPos neighbour : inPlaneNeighbours(current, plane.axis())) {
                    if (visited.contains(neighbour)) {
                        continue;
                    }
                    MirrorNode neighbourNode = nodes.get(neighbour);
                    if (neighbourNode == null || neighbourNode.facing() != facing
                            || MirrorPlane.coord(neighbour, plane.axis()) != layer) {
                        continue;
                    }
                    visited.add(neighbour);
                    queue.add(neighbour);
                }
            }

            int uMin = Integer.MAX_VALUE;
            int uMax = Integer.MIN_VALUE;
            int vMin = Integer.MAX_VALUE;
            int vMax = Integer.MIN_VALUE;
            int depth = 0;
            int margin = 0;
            BlockPos anchor = seed;

            for (BlockPos pos : component) {
                int u = uOf(pos, plane.axis());
                int v = vOf(pos, plane.axis());
                if (u < uMin) uMin = u;
                if (u > uMax) uMax = u;
                if (v < vMin) vMin = v;
                if (v > vMax) vMax = v;
                MirrorNode node = nodes.get(pos);
                if (node.depth() > depth) depth = node.depth();
                if (node.lateralMargin() > margin) margin = node.lateralMargin();
                if (pos.compareTo(anchor) < 0) {
                    anchor = pos;
                }
            }

            double cu = (uMin + uMax + 1) * 0.5D;
            double cv = (vMin + vMax + 1) * 0.5D;
            Vec3 apertureCenter = plane.axis() == Direction.Axis.X
                    ? new Vec3(plane.boundary(), cu, cv)
                    : new Vec3(cu, cv, plane.boundary());
            groups.add(new SurfaceGroup(
                    anchor.immutable(),
                    new MirrorReflection.Surface(plane, uMin, uMax, vMin, vMax, depth, margin),
                    apertureCenter
            ));
        }
        groups.sort(Comparator.comparing(SurfaceGroup::anchor));
        return groups;
    }

    static Map<BlockPos, MirrorReflection.Surface> selectActiveSurfaces(
            List<SurfaceGroup> groups,
            Vec3 eye,
            double activationDistance
    ) {
        if (groups.isEmpty() || eye == null) {
            return Map.of();
        }
        double maxDistSq = activationDistance * activationDistance;
        Map<BlockPos, MirrorReflection.Surface> active = null;
        for (SurfaceGroup group : groups) {
            if (!group.surface().plane().inFront(eye)) {
                continue;
            }
            if (eye.distanceToSqr(group.apertureCenter()) > maxDistSq) {
                continue;
            }
            if (active == null) {
                active = new HashMap<>();
            }
            active.put(group.anchor(), group.surface());
        }
        return active == null ? Map.of() : active;
    }

    static int staggerOffsetFor(BlockPos anchor, int interval) {
        if (interval <= 1) {
            return 0;
        }
        long mixed = anchor.asLong() * 0x9E3779B97F4A7C15L;
        int hash = (int) (mixed ^ (mixed >>> 32));
        return Math.floorMod(hash, interval);
    }

    private static List<BlockPos> inPlaneNeighbours(BlockPos pos, Direction.Axis axis) {
        return axis == Direction.Axis.X
                ? List.of(pos.above(), pos.below(), pos.north(), pos.south())
                : List.of(pos.above(), pos.below(), pos.east(), pos.west());
    }

    private static int uOf(BlockPos pos, Direction.Axis axis) {
        return axis == Direction.Axis.X ? pos.getY() : pos.getX();
    }

    private static int vOf(BlockPos pos, Direction.Axis axis) {
        return axis == Direction.Axis.X ? pos.getZ() : pos.getY();
    }
}
