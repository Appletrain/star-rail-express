// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.mirror;

import io.wifi.starrailexpress.content.block.MirrorBlock;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class MirrorReflection {
    private static final int BLOCK_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    static final int VERIFY_INTERVAL = 100;
    private static final int MAX_INCREMENTAL_DIRTY = 256;
    private static final EquipmentSlot[] EQUIPMENT_SLOTS = EquipmentSlot.values();

    public record Surface(MirrorPlane plane, int uMin, int uMax, int vMin, int vMax, int depth, int margin) {
    }

    record VolumeBounds(
            boolean hasBlocks,
            int srcMinX, int srcMaxX, int srcMinY, int srcMaxY, int srcMinZ, int srcMaxZ,
            int dstMinX, int dstMaxX, int dstMinY, int dstMaxY, int dstMinZ, int dstMaxZ
    ) {
        static VolumeBounds of(MirrorPlane plane, int uMin, int uMax, int vMin, int vMax, int depth) {
            if (depth <= 1 || uMin > uMax || vMin > vMax) {
                return new VolumeBounds(false, 0, -1, 0, -1, 0, -1, 0, -1, 0, -1, 0, -1);
            }
            int srcA1 = plane.sourceCoord(1);
            int srcA2 = plane.sourceCoord(depth - 1);
            int srcAMin = Math.min(srcA1, srcA2);
            int srcAMax = Math.max(srcA1, srcA2);
            int dstA1 = plane.reflectBlockCoord(srcAMin);
            int dstA2 = plane.reflectBlockCoord(srcAMax);
            int dstAMin = Math.min(dstA1, dstA2);
            int dstAMax = Math.max(dstA1, dstA2);
            if (plane.axis() == Direction.Axis.X) {
                return new VolumeBounds(true,
                        srcAMin, srcAMax, uMin, uMax, vMin, vMax,
                        dstAMin, dstAMax, uMin, uMax, vMin, vMax);
            }
            return new VolumeBounds(true,
                    uMin, uMax, vMin, vMax, srcAMin, srcAMax,
                    uMin, uMax, vMin, vMax, dstAMin, dstAMax);
        }

        boolean containsSource(int x, int y, int z) {
            return hasBlocks
                    && x >= srcMinX && x <= srcMaxX
                    && y >= srcMinY && y <= srcMaxY
                    && z >= srcMinZ && z <= srcMaxZ;
        }

        boolean containsTarget(int x, int y, int z) {
            return hasBlocks
                    && x >= dstMinX && x <= dstMaxX
                    && y >= dstMinY && y <= dstMaxY
                    && z >= dstMinZ && z <= dstMaxZ;
        }

        boolean overlapsChunk(int chunkX, int chunkZ) {
            if (!hasBlocks) {
                return false;
            }
            boolean inSource = chunkX >= (srcMinX >> 4) && chunkX <= (srcMaxX >> 4)
                    && chunkZ >= (srcMinZ >> 4) && chunkZ <= (srcMaxZ >> 4);
            if (inSource) {
                return true;
            }
            return chunkX >= (dstMinX >> 4) && chunkX <= (dstMaxX >> 4)
                    && chunkZ >= (dstMinZ >> 4) && chunkZ <= (dstMaxZ >> 4);
        }
    }

    private final ClientLevel level;
    private final MirrorPlane plane;
    private final int depth;
    private final int uMin;
    private final int uMax;
    private final int vMin;
    private final int vMax;
    private final AABB cachedSourceBox;
    private final VolumeBounds volumeBounds;
    private final Map<BlockPos, BlockState> overwritten = new HashMap<>();
    private final Int2ObjectMap<Entity> copies = new Int2ObjectOpenHashMap<>();
    private final IntSet seenEntities = new IntOpenHashSet();
    private final Set<BlockPos> dirtySourcePositions = new HashSet<>();
    private final BlockPos.MutableBlockPos sourceCursor = new BlockPos.MutableBlockPos();
    private final BlockPos.MutableBlockPos targetCursor = new BlockPos.MutableBlockPos();

    private boolean needsFullSync = true;
    private int verifyCountdown;

    public MirrorReflection(ClientLevel level, Surface surface) {
        this(level, surface, 0);
    }

    MirrorReflection(ClientLevel level, Surface surface, int staggerOffset) {
        this.level = level;
        this.plane = surface.plane();
        this.depth = surface.depth();
        this.uMin = surface.uMin() - surface.margin();
        this.uMax = surface.uMax() + surface.margin();
        this.vMin = surface.vMin() - surface.margin();
        this.vMax = surface.vMax() + surface.margin();
        this.cachedSourceBox = computeSourceBox(this.plane, this.depth, this.uMin, this.uMax, this.vMin, this.vMax);
        this.volumeBounds = VolumeBounds.of(this.plane, this.uMin, this.uMax, this.vMin, this.vMax, this.depth);
        this.verifyCountdown = VERIFY_INTERVAL + Math.max(0, staggerOffset % VERIFY_INTERVAL);
    }

    public ClientLevel level() {
        return this.level;
    }

    AABB sourceBox() {
        return this.cachedSourceBox;
    }

    int copyCount() {
        return this.copies.size();
    }

    void onClientBlockChanged(BlockPos pos, BlockState oldState, BlockState newState) {
        if (!this.volumeBounds.hasBlocks()) {
            return;
        }
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        if (this.volumeBounds.containsSource(x, y, z)) {
            markSourceDirty(pos);
        }
        if (this.volumeBounds.containsTarget(x, y, z)) {
            if (newState.getBlock() instanceof MirrorBlock) {
                this.overwritten.remove(pos);
            } else if (this.overwritten.containsKey(pos)) {
                this.overwritten.put(pos.immutable(), newState);
                this.plane.reflectInto(x, y, z, this.sourceCursor);
                markSourceDirty(this.sourceCursor);
            }
        }
    }

    void onChunkChanged(int chunkX, int chunkZ) {
        if (this.volumeBounds.overlapsChunk(chunkX, chunkZ)) {
            this.needsFullSync = true;
            this.dirtySourcePositions.clear();
        }
    }

    private void markSourceDirty(BlockPos pos) {
        if (this.needsFullSync) {
            return;
        }
        if (this.dirtySourcePositions.size() >= MAX_INCREMENTAL_DIRTY) {
            this.needsFullSync = true;
            this.dirtySourcePositions.clear();
            return;
        }
        this.dirtySourcePositions.add(pos.immutable());
    }

    public void tick() {
        tick(null);
    }

    void tick(@Nullable List<Entity> candidateEntities) {
        if (this.volumeBounds.hasBlocks()) {
            if (this.needsFullSync) {
                this.needsFullSync = false;
                this.dirtySourcePositions.clear();
                syncAllBlocksDifferential();
                this.verifyCountdown = VERIFY_INTERVAL;
            } else if (!this.dirtySourcePositions.isEmpty()) {
                syncDirtySourceBlocks();
            } else if (--this.verifyCountdown <= 0) {
                this.verifyCountdown = VERIFY_INTERVAL;
                syncAllBlocksDifferential();
            }
        }
        updateEntities(candidateEntities);
    }

    public void close() {
        try {
            restoreBlocks();
        } finally {
            this.dirtySourcePositions.clear();
            this.seenEntities.clear();
            for (Entity copy : this.copies.values()) {
                MirrorReflectionManager.discardCopy(this.level, copy);
            }
            this.copies.clear();
        }
    }

    private void syncDirtySourceBlocks() {
        MirrorReflectionManager.recordIncrementalSync();
        int checks = 0;
        int writes = 0;
        MirrorReflectionManager.beginApplyingMirrorBlocks();
        try {
            for (BlockPos source : this.dirtySourcePositions) {
                checks++;
                this.plane.reflectInto(source, this.targetCursor);
                LevelChunk srcChunk = this.level.getChunkSource().getChunk(
                        source.getX() >> 4, source.getZ() >> 4, ChunkStatus.FULL, false);
                LevelChunk dstChunk = this.level.getChunkSource().getChunk(
                        this.targetCursor.getX() >> 4, this.targetCursor.getZ() >> 4, ChunkStatus.FULL, false);
                if (syncOneCell(source, this.targetCursor, srcChunk, dstChunk)) {
                    writes++;
                }
            }
        } finally {
            this.dirtySourcePositions.clear();
            MirrorReflectionManager.endApplyingMirrorBlocks();
        }
        MirrorReflectionManager.recordBlockSyncStats(checks, writes);
    }

    private void syncAllBlocksDifferential() {
        MirrorReflectionManager.recordFullSync();
        int minY = this.level.getMinBuildHeight();
        int maxY = this.level.getMaxBuildHeight() - 1;
        int checks = 0;
        int writes = 0;

        int cachedSrcCx = Integer.MIN_VALUE;
        int cachedSrcCz = Integer.MIN_VALUE;
        LevelChunk cachedSrcChunk = null;
        int cachedDstCx = Integer.MIN_VALUE;
        int cachedDstCz = Integer.MIN_VALUE;
        LevelChunk cachedDstChunk = null;

        MirrorReflectionManager.beginApplyingMirrorBlocks();
        try {
            if (this.plane.axis() == Direction.Axis.X) {
                int yLo = Math.max(this.uMin, minY);
                int yHi = Math.min(this.uMax, maxY);
                for (int k = 1; k < this.depth; k++) {
                    int srcX = this.plane.sourceCoord(k);
                    int dstX = this.plane.reflectBlockCoord(srcX);
                    int srcCx = srcX >> 4;
                    int dstCx = dstX >> 4;
                    for (int z = this.vMin; z <= this.vMax; z++) {
                        int cz = z >> 4;
                        if (srcCx != cachedSrcCx || cz != cachedSrcCz) {
                            cachedSrcCx = srcCx;
                            cachedSrcCz = cz;
                            cachedSrcChunk = this.level.getChunkSource().getChunk(srcCx, cz, ChunkStatus.FULL, false);
                        }
                        if (dstCx != cachedDstCx || cz != cachedDstCz) {
                            cachedDstCx = dstCx;
                            cachedDstCz = cz;
                            cachedDstChunk = this.level.getChunkSource().getChunk(dstCx, cz, ChunkStatus.FULL, false);
                        }
                        if (cachedSrcChunk == null && cachedDstChunk == null) {
                            continue;
                        }
                        for (int y = yLo; y <= yHi; y++) {
                            checks++;
                            this.sourceCursor.set(srcX, y, z);
                            this.targetCursor.set(dstX, y, z);
                            if (syncOneCell(this.sourceCursor, this.targetCursor, cachedSrcChunk, cachedDstChunk)) {
                                writes++;
                            }
                        }
                    }
                }
            } else {
                int yLo = Math.max(this.vMin, minY);
                int yHi = Math.min(this.vMax, maxY);
                for (int k = 1; k < this.depth; k++) {
                    int srcZ = this.plane.sourceCoord(k);
                    int dstZ = this.plane.reflectBlockCoord(srcZ);
                    int srcCz = srcZ >> 4;
                    int dstCz = dstZ >> 4;
                    for (int x = this.uMin; x <= this.uMax; x++) {
                        int cx = x >> 4;
                        if (cx != cachedSrcCx || srcCz != cachedSrcCz) {
                            cachedSrcCx = cx;
                            cachedSrcCz = srcCz;
                            cachedSrcChunk = this.level.getChunkSource().getChunk(cx, srcCz, ChunkStatus.FULL, false);
                        }
                        if (cx != cachedDstCx || dstCz != cachedDstCz) {
                            cachedDstCx = cx;
                            cachedDstCz = dstCz;
                            cachedDstChunk = this.level.getChunkSource().getChunk(cx, dstCz, ChunkStatus.FULL, false);
                        }
                        if (cachedSrcChunk == null && cachedDstChunk == null) {
                            continue;
                        }
                        for (int y = yLo; y <= yHi; y++) {
                            checks++;
                            this.sourceCursor.set(x, y, srcZ);
                            this.targetCursor.set(x, y, dstZ);
                            if (syncOneCell(this.sourceCursor, this.targetCursor, cachedSrcChunk, cachedDstChunk)) {
                                writes++;
                            }
                        }
                    }
                }
            }
        } finally {
            MirrorReflectionManager.endApplyingMirrorBlocks();
        }
        MirrorReflectionManager.recordBlockSyncStats(checks, writes);
    }

    private boolean syncOneCell(
            BlockPos source,
            BlockPos target,
            @Nullable LevelChunk srcChunk,
            @Nullable LevelChunk dstChunk
    ) {
        if (srcChunk == null) {
            BlockState original = this.overwritten.remove(target);
            if (original != null && dstChunk != null) {
                this.level.setBlock(target, original, BLOCK_FLAGS, 0);
                return true;
            }
            return false;
        }
        BlockState state = srcChunk.getBlockState(source);
        if (state.getBlock() instanceof MirrorBlock) {
            BlockState original = this.overwritten.remove(target);
            if (original != null && dstChunk != null) {
                this.level.setBlock(target, original, BLOCK_FLAGS, 0);
                return true;
            }
            return false;
        }
        if (dstChunk == null) {
            return false;
        }
        BlockState current = dstChunk.getBlockState(target);
        if (current.getBlock() instanceof MirrorBlock) {
            return false;
        }
        if (!this.overwritten.containsKey(target)) {
            this.overwritten.put(target.immutable(), current);
        }
        BlockState mirrored = state.mirror(this.plane.blockMirror());
        if (current != mirrored) {
            this.level.setBlock(target, mirrored, BLOCK_FLAGS, 0);
            return true;
        }
        return false;
    }

    private void restoreBlocks() {
        if (this.overwritten.isEmpty()) {
            return;
        }
        MirrorReflectionManager.beginApplyingMirrorBlocks();
        try {
            for (Map.Entry<BlockPos, BlockState> entry : this.overwritten.entrySet()) {
                if (this.level.hasChunkAt(entry.getKey())) {
                    this.level.setBlock(entry.getKey(), entry.getValue(), BLOCK_FLAGS, 0);
                }
            }
            this.overwritten.clear();
        } finally {
            MirrorReflectionManager.endApplyingMirrorBlocks();
        }
    }

    private void updateEntities(@Nullable List<Entity> candidates) {
        this.seenEntities.clear();
        int checked = 0;
        if (candidates != null) {
            for (int i = 0; i < candidates.size(); i++) {
                Entity source = candidates.get(i);
                checked++;
                if (!source.getBoundingBox().intersects(this.cachedSourceBox)) {
                    continue;
                }
                reflectEntity(source);
            }
        } else {
            List<Entity> sources = this.level.getEntities((Entity) null, this.cachedSourceBox, MirrorReflectionManager::canReflect);
            for (int i = 0; i < sources.size(); i++) {
                checked++;
                reflectEntity(sources.get(i));
            }
        }
        MirrorReflectionManager.recordEntityChecks(checked);

        if (!this.copies.isEmpty()) {
            Iterator<Int2ObjectMap.Entry<Entity>> it = this.copies.int2ObjectEntrySet().iterator();
            while (it.hasNext()) {
                Int2ObjectMap.Entry<Entity> entry = it.next();
                if (!this.seenEntities.contains(entry.getIntKey())) {
                    MirrorReflectionManager.discardCopy(this.level, entry.getValue());
                    it.remove();
                }
            }
        }
    }

    private void reflectEntity(Entity source) {
        if (!this.plane.inFront(source.getX(), source.getY(), source.getZ())) {
            return;
        }
        int id = source.getId();
        this.seenEntities.add(id);
        Entity copy = this.copies.get(id);
        if (copy == null) {
            copy = MirrorReflectionManager.createCopy(this.level, source);
            if (copy == null) {
                return;
            }
            this.copies.put(id, copy);
            this.level.addEntity(copy);
        }
        applyTransform(source, copy);
    }

    private void applyTransform(Entity source, Entity copy) {
        double rx = this.plane.reflectX(source.getX());
        double ry = this.plane.reflectY(source.getY());
        double rz = this.plane.reflectZ(source.getZ());
        double px = this.plane.reflectX(source.xOld);
        double py = this.plane.reflectY(source.yOld);
        double pz = this.plane.reflectZ(source.zOld);

        copy.setPos(rx, ry, rz);
        copy.xOld = px;
        copy.yOld = py;
        copy.zOld = pz;
        copy.xo = px;
        copy.yo = py;
        copy.zo = pz;
        copy.setDeltaMovement(Vec3.ZERO);
        copy.setYRot(this.plane.reflectYaw(source.getYRot()));
        copy.yRotO = this.plane.reflectYaw(source.yRotO);
        copy.setXRot(source.getXRot());
        copy.xRotO = source.xRotO;
        copy.tickCount = source.tickCount;
        copy.setInvisible(source.isInvisible());
        if (source instanceof LivingEntity from && copy instanceof LivingEntity to) {
            to.yBodyRot = this.plane.reflectYaw(from.yBodyRot);
            to.yBodyRotO = this.plane.reflectYaw(from.yBodyRotO);
            to.yHeadRot = this.plane.reflectYaw(from.yHeadRot);
            to.yHeadRotO = this.plane.reflectYaw(from.yHeadRotO);
            to.walkAnimation.update(from.walkAnimation.position() - to.walkAnimation.position(), 1.0F);
            to.walkAnimation.setSpeed(from.walkAnimation.speed());
            to.setPose(from.getPose());
            to.swinging = from.swinging;
            to.swingingArm = from.swingingArm;
            to.attackAnim = from.attackAnim;
            to.oAttackAnim = from.oAttackAnim;
            to.hurtTime = from.hurtTime;
            to.hurtDuration = from.hurtDuration;
            to.deathTime = from.deathTime;
            for (EquipmentSlot slot : EQUIPMENT_SLOTS) {
                ItemStack wanted = from.getItemBySlot(slot);
                if (!ItemStack.matches(to.getItemBySlot(slot), wanted)) {
                    to.setItemSlot(slot, wanted.copy());
                }
            }
        }
    }

    private static AABB computeSourceBox(MirrorPlane plane, int depth, int uMin, int uMax, int vMin, int vMax) {
        double lo = plane.positive() ? plane.boundary() : plane.boundary() - depth;
        double hi = plane.positive() ? plane.boundary() + depth : plane.boundary();
        return plane.axis() == Direction.Axis.X
                ? new AABB(lo, uMin, vMin, hi, uMax + 1.0D, vMax + 1.0D)
                : new AABB(uMin, vMin, lo, uMax + 1.0D, vMax + 1.0D, hi);
    }
}
