// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;
import io.wifi.starrailexpress.content.block.*;
import io.wifi.starrailexpress.content.block.api.AutoResetBlockInterface;
import io.wifi.starrailexpress.content.block.api.LightBlockInterface;
import io.wifi.starrailexpress.content.block_entity.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
public final class ChunkSectionPaletteResetEngine {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final int WRITE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    public record TemplateKey(ResourceKey<Level> dimension, int srcMinX, int srcMinY, int srcMinZ,
            int srcMaxX, int srcMaxY, int srcMaxZ, int offsetX, int offsetY, int offsetZ) {}
    public record BlockEntitySnapshot(BlockPos dstPos, CompoundTag fullMetadata) {}
    public static final class SubBoxSnapshot {
        public final int minX, minY, minZ, maxX, maxY, maxZ;
        public final int offsetX, offsetY, offsetZ;
        public final boolean allAir;
        public final BlockState[] states;
        public final List<BlockEntitySnapshot> blockEntities;
        public final List<BlockPos> resetPoints;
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
        }
    }
    private static final Map<TemplateKey, List<SubBoxSnapshot>> TEMPLATE_CACHE = new ConcurrentHashMap<>();
    private ChunkSectionPaletteResetEngine() {}
    public static void invalidateAll() { TEMPLATE_CACHE.clear(); }
    public static void invalidateDimension(ResourceKey<Level> dimension) {
        TEMPLATE_CACHE.keySet().removeIf(k -> k.dimension().equals(dimension));
    }
    public static int copyDiffSubBox(ServerLevel level, BoundingBox srcBox, BlockPos offset, List<BlockPos> outResetPoints) {
        SubBoxSnapshot snap = captureSubBox(level, srcBox, offset.getX(), offset.getY(), offset.getZ());
        if (outResetPoints != null && !snap.resetPoints.isEmpty()) { outResetPoints.addAll(snap.resetPoints); }
        return applySubBoxDiff(level, snap);
    }
    public static List<SubBoxSnapshot> getOrBakeTemplate(ServerLevel level, BoundingBox srcArea, BlockPos offset) {
        TemplateKey key = new TemplateKey(level.dimension(), srcArea.minX(), srcArea.minY(), srcArea.minZ(),
                srcArea.maxX(), srcArea.maxY(), srcArea.maxZ(), offset.getX(), offset.getY(), offset.getZ());
        return TEMPLATE_CACHE.computeIfAbsent(key, k -> bakeVolume(level, srcArea, offset.getX(), offset.getY(), offset.getZ()));
    }
    private static List<SubBoxSnapshot> bakeVolume(ServerLevel level, BoundingBox area, int ox, int oy, int oz) {
        List<SubBoxSnapshot> result = new ArrayList<>();
        int minSecY = area.minY() >> 4;
        int maxSecY = area.maxY() >> 4;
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
                for (int sy = minSecY; sy <= maxSecY; sy++) {
                    int by0 = Math.max(area.minY(), sy << 4);
                    int by1 = Math.min(area.maxY(), (sy << 4) + 15);
                    BoundingBox sub = new BoundingBox(bx0, by0, bz0, bx1, by1, bz1);
                    result.add(captureSubBox(level, sub, ox, oy, oz));
                }
            }
        }
        return result;
    }
    public static SubBoxSnapshot captureSubBox(ServerLevel level, BoundingBox sub, int ox, int oy, int oz) {
        int minY = Math.max(level.getMinBuildHeight(), sub.minY());
        int maxY = Math.min(level.getMaxBuildHeight() - 1, sub.maxY());
        if (minY > maxY) {
            return new SubBoxSnapshot(sub.minX(), sub.minY(), sub.minZ(), sub.maxX(), sub.maxY(), sub.maxZ(),
                    ox, oy, oz, true, null, List.of(), List.of());
        }
        if ((sub.minX() >> 4) == (sub.maxX() >> 4) && (sub.minZ() >> 4) == (sub.maxZ() >> 4) && (minY >> 4) == (maxY >> 4)) {
            LevelChunk srcChunk = level.getChunk(sub.minX() >> 4, sub.minZ() >> 4);
            int secIdx = srcChunk.getSectionIndex(minY);
            if (secIdx >= 0 && secIdx < srcChunk.getSections().length) {
                LevelChunkSection sec = srcChunk.getSection(secIdx);
                if (sec.hasOnlyAir()) {
                    return new SubBoxSnapshot(sub.minX(), minY, sub.minZ(), sub.maxX(), maxY, sub.maxZ(),
                            ox, oy, oz, true, null, List.of(), List.of());
                }
            }
        }
        int sx = sub.maxX() - sub.minX() + 1;
        int sy = maxY - minY + 1;
        int sz = sub.maxZ() - sub.minZ() + 1;
        BlockState[] states = new BlockState[sx * sy * sz];
        List<BlockEntitySnapshot> bes = new ArrayList<>();
        List<BlockPos> resetPts = new ArrayList<>();
        boolean nonAirSeen = false;
        BlockPos.MutableBlockPos mPos = new BlockPos.MutableBlockPos();
        int idx = 0;
        for (int y = minY; y <= maxY; y++) {
            for (int z = sub.minZ(); z <= sub.maxZ(); z++) {
                for (int x = sub.minX(); x <= sub.maxX(); x++) {
                    LevelChunk chunk = level.getChunk(x >> 4, z >> 4);
                    int sIdx = chunk.getSectionIndex(y);
                    BlockState st = (sIdx >= 0 && sIdx < chunk.getSections().length)
                            ? chunk.getSection(sIdx).getBlockState(x & 15, y & 15, z & 15)
                            : AIR;
                    states[idx++] = st;
                    if (!st.isAir()) {
                        nonAirSeen = true;
                        mPos.set(x, y, z);
                        BlockEntity be = chunk.getBlockEntity(mPos);
                        BlockPos dstImmutable = null;
                        if (be != null) {
                            dstImmutable = new BlockPos(x + ox, y + oy, z + oz);
                            bes.add(new BlockEntitySnapshot(dstImmutable, be.saveWithFullMetadata(level.registryAccess())));
                        }
                        if (isResettableBlock(level, st, be)) {
                            if (dstImmutable == null) { dstImmutable = new BlockPos(x + ox, y + oy, z + oz); }
                            resetPts.add(dstImmutable);
                        }
                    }
                }
            }
        }
        if (!nonAirSeen) {
            return new SubBoxSnapshot(sub.minX(), minY, sub.minZ(), sub.maxX(), maxY, sub.maxZ(),
                    ox, oy, oz, true, null, List.of(), List.of());
        }
        return new SubBoxSnapshot(sub.minX(), minY, sub.minZ(), sub.maxX(), maxY, sub.maxZ(),
                ox, oy, oz, false, states, List.copyOf(bes), List.copyOf(resetPts));
    }
    public static int applySubBoxDiff(ServerLevel level, SubBoxSnapshot snap) {
        int dstMinX = snap.minX + snap.offsetX;
        int dstMaxX = snap.maxX + snap.offsetX;
        int dstMinY = snap.minY + snap.offsetY;
        int dstMaxY = snap.maxY + snap.offsetY;
        int dstMinZ = snap.minZ + snap.offsetZ;
        int dstMaxZ = snap.maxZ + snap.offsetZ;
        if (snap.allAir && (dstMinX >> 4) == (dstMaxX >> 4) && (dstMinZ >> 4) == (dstMaxZ >> 4)
                && (dstMinY >> 4) == (dstMaxY >> 4)) {
            LevelChunk dstChunk = level.getChunk(dstMinX >> 4, dstMinZ >> 4);
            int secIdx = dstChunk.getSectionIndex(dstMinY);
            if (secIdx >= 0 && secIdx < dstChunk.getSections().length && dstChunk.getSection(secIdx).hasOnlyAir()) { return 0; }
        }
        int changedBlocks = 0;
        BlockPos.MutableBlockPos dstPos = new BlockPos.MutableBlockPos();
        int idx = 0;
        for (int y = snap.minY; y <= snap.maxY; y++) {
            int dy = y + snap.offsetY;
            if (dy < level.getMinBuildHeight() || dy >= level.getMaxBuildHeight()) {
                idx += (snap.maxZ - snap.minZ + 1) * (snap.maxX - snap.minX + 1);
                continue;
            }
            for (int z = snap.minZ; z <= snap.maxZ; z++) {
                int dz = z + snap.offsetZ;
                for (int x = snap.minX; x <= snap.maxX; x++) {
                    int dx = x + snap.offsetX;
                    BlockState expected = snap.allAir ? AIR : snap.states[idx++];
                    LevelChunk dstChunk = level.getChunk(dx >> 4, dz >> 4);
                    int sIdx = dstChunk.getSectionIndex(dy);
                    BlockState current = (sIdx >= 0 && sIdx < dstChunk.getSections().length)
                            ? dstChunk.getSection(sIdx).getBlockState(dx & 15, dy & 15, dz & 15)
                            : AIR;
                    if (current != expected) {
                        dstPos.set(dx, dy, dz);
                        BlockEntity existingBe = dstChunk.getBlockEntity(dstPos);
                        if (existingBe != null) { Clearable.tryClear(existingBe); }
                        boolean lightChanged = current.getLightEmission() != expected.getLightEmission()
                                || current.canOcclude() != expected.canOcclude();
                        level.setBlock(dstPos, expected, WRITE_FLAGS);
                        if (lightChanged) { level.getLightEngine().checkBlock(dstPos); }
                        changedBlocks++;
                    }
                }
            }
        }
        for (int i = 0, n = snap.blockEntities.size(); i < n; i++) {
            BlockEntitySnapshot beSnap = snap.blockEntities.get(i);
            BlockPos pos = beSnap.dstPos();
            BlockEntity dstBe = level.getBlockEntity(pos);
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
        return changedBlocks;
    }
    public static int resetStatefulPointsInPlace(ServerLevel level, List<BlockPos> points, int startIdx, int limit) {
        int end = Math.min(points.size(), startIdx + limit);
        for (int i = startIdx; i < end; i++) {
            BlockPos pos = points.get(i);
            if (!level.isLoaded(pos)) continue;
            BlockState state = level.getBlockState(pos);
            Block block = state.getBlock();
            BlockState next = state;
            if (block instanceof LockableButtonBlock) {
                if (level.getBlockEntity(pos) instanceof LockableButtonBlockEntity be) {
                    be.setBlasted(false);
                    be.setJammed(0);
                    be.setOpen(false);
                    be.setKeyName(normalizeKeyName(be.getKeyName()));
                    be.setChanged();
                }
                next = state.setValue(LockableButtonBlock.POWERED, false);
            } else if (block instanceof SmallDoorBlock) {
                if (state.getValue(SmallDoorBlock.HALF) == DoubleBlockHalf.LOWER
                        && level.getBlockEntity(pos) instanceof SmallDoorBlockEntity be) {
                    be.setBlasted(false);
                    be.setJammed(0);
                    be.setOpen(false);
                    be.setKeyName(normalizeKeyName(be.getKeyName()));
                    be.setChanged();
                    next = state.setValue(SmallDoorBlock.OPEN, false).setValue(SmallDoorBlock.POWERED, false);
                } else { next = state.setValue(SmallDoorBlock.OPEN, false); }
            } else if (block instanceof ToiletBlock) {
                if (level.getBlockEntity(pos) instanceof ToiletBlockEntity be) {
                    be.setHasPoison(false, null);
                    be.setChanged();
                    level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
                }
            } else if (block instanceof TrimmedBedBlock && state.getValue(TrimmedBedBlock.PART) == BedPart.HEAD) {
                if (level.getBlockEntity(pos) instanceof TrimmedBedBlockEntity be) {
                    be.setHasScorpion(false, null);
                    be.setChanged();
                }
                next = state.setValue(TrimmedBedBlock.OCCUPIED, false);
            } else if (block instanceof FoodPlatterBlock) {
                if (level.getBlockEntity(pos) instanceof BeveragePlateBlockEntity be) {
                    be.setArmorer(null);
                    be.setPoisoner(null);
                    be.isPoisonFake = false;
                    be.setChanged();
                    level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
                }
            } else if (block instanceof SprinklerBlock) {
                if (level.getBlockEntity(pos) instanceof SprinklerBlockEntity be) {
                    be.setPowered(false);
                    be.setChanged();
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
                BlockEntity be = level.getBlockEntity(pos);
                if (be != null) {
                    arbi.onResetBlockEntity(level, next, be, pos);
                    be.setChanged();
                }
            }
            if (next != state) {
                level.setBlock(pos, next, WRITE_FLAGS);
                if (next.getLightEmission() != state.getLightEmission()) { level.getLightEngine().checkBlock(pos); }
            }
        }
        return end - startIdx;
    }
    private static String normalizeKeyName(String keyName) {
        if (keyName == null || keyName.endsWith(":")) return "";
        int colon = keyName.lastIndexOf(':');
        return colon >= 0 ? keyName.substring(colon + 1) : keyName;
    }
    public static boolean isResettableBlock(ServerLevel level, BlockState state, BlockEntity be) {
        Block b = state.getBlock();
        if (b instanceof LockableButtonBlock || b instanceof SmallDoorBlock || b instanceof ToiletBlock
                || b instanceof FoodPlatterBlock || b instanceof SprinklerBlock || b instanceof NeonPillarBlock
                || b instanceof NeonTubeBlock || b instanceof LightBlockInterface
                || b instanceof ToggleableFacingLightBlock || b instanceof VentHatchBlock
                || b instanceof AutoResetBlockInterface) { return true; }
        if (b instanceof TrimmedBedBlock) { return state.getValue(TrimmedBedBlock.PART) == BedPart.HEAD; }
        if (b instanceof LecternBlock) { return be instanceof LecternBlockEntity; }
        return false;
    }
}
