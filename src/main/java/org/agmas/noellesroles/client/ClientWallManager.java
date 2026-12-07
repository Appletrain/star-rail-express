// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import java.util.*;
@Environment(EnvType.CLIENT)
public class ClientWallManager {
    private static final Map<UUID, ClientWall> activeWalls = new LinkedHashMap<>();
    private static final BlockState BRICK_STATE = Blocks.BRICKS.defaultBlockState();
    private static final BlockState COBWEB_STATE = Blocks.COBWEB.defaultBlockState();
    public static void createWall(UUID wallId, List<BlockPos> brickPositions, List<BlockPos> cobwebPositions, int durationTicks) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        Map<BlockPos, BlockState> replacedBlocks = new HashMap<>();
        List<BlockPos> actualWallPositions = new ArrayList<>();
        Set<BlockPos> cobwebSet = new HashSet<>(cobwebPositions);
        for (BlockPos pos : brickPositions) {
            BlockState existingState = level.getBlockState(pos);
            if (existingState.isAir()) {
                actualWallPositions.add(pos);
                replacedBlocks.put(pos, existingState);
                level.setBlock(pos, BRICK_STATE, 3);
            }
        }
        for (BlockPos pos : cobwebPositions) {
            BlockState existingState = level.getBlockState(pos);
            if (existingState.isAir()) {
                actualWallPositions.add(pos);
                replacedBlocks.put(pos, existingState);
                level.setBlock(pos, COBWEB_STATE, 3);
            }
        }
        activeWalls.put(wallId, new ClientWall(wallId, actualWallPositions, cobwebSet, durationTicks, replacedBlocks));
    }
    public static void removeWall(UUID wallId) {
        ClientWall wall = activeWalls.remove(wallId);
        if (wall != null) { wall.remove(Minecraft.getInstance().level); }
    }
    public static void tick() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        Iterator<Map.Entry<UUID, ClientWall>> iterator = activeWalls.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, ClientWall> entry = iterator.next();
            ClientWall wall = entry.getValue();
            if (wall.tick(level)) { iterator.remove(); }
        }
        for (ClientWall wall : activeWalls.values()) { wall.restoreIfNeeded(level); }
    }
    public static void clearAll() {
        ClientLevel level = Minecraft.getInstance().level;
        for (ClientWall wall : activeWalls.values()) { wall.remove(level); }
        activeWalls.clear();
    }
    public static boolean isWallAt(BlockPos pos) {
        for (ClientWall wall : activeWalls.values()) {
            if (wall.positions.contains(pos)) { return true; }
        }
        return false;
    }
    public static AABB getWallCollisionBox(BlockPos pos) {
        if (isWallAt(pos)) { return new AABB(pos); }
        return null;
    }
    private static class ClientWall {
        final UUID wallId;
        final List<BlockPos> positions;
        final Set<BlockPos> cobwebPositions;
        int remainingTicks;
        final Map<BlockPos, BlockState> replacedBlocks;
        ClientWall(UUID wallId, List<BlockPos> positions, Set<BlockPos> cobwebPositions, int durationTicks, Map<BlockPos, BlockState> replacedBlocks) {
            this.wallId = wallId;
            this.positions = positions;
            this.cobwebPositions = cobwebPositions;
            this.remainingTicks = durationTicks;
            this.replacedBlocks = replacedBlocks;
        }
        public boolean tick(ClientLevel level) {
            remainingTicks--;
            if (remainingTicks <= 0) {
                remove(level);
                return true;
            }
            if (remainingTicks < 100 && remainingTicks % 10 == 0) {
                Minecraft client = Minecraft.getInstance();
                if (client.player != null) {
                    for (BlockPos pos : positions) {
                        if (pos.distSqr(client.player.blockPosition()) < 256) {
                            level.addAlwaysVisibleParticle(ParticleTypes.CLOUD, true,
                                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 0, 0.05, 0);
                        }
                    }
                }
            }
            return false;
        }
        public void restoreIfNeeded(ClientLevel level) {
            for (BlockPos pos : positions) {
                BlockState currentState = level.getBlockState(pos);
                BlockState expectedState = cobwebPositions.contains(pos) ? COBWEB_STATE : BRICK_STATE;
                if (!currentState.is(expectedState.getBlock())) {
                    if (replacedBlocks.containsKey(pos)) { level.setBlock(pos, expectedState, 3); }
                }
            }
        }
        public void remove(ClientLevel level) {
            if (level == null) return;
            for (Map.Entry<BlockPos, BlockState> entry : replacedBlocks.entrySet()) {
                BlockPos pos = entry.getKey();
                BlockState currentState = level.getBlockState(pos);
                if (currentState.is(Blocks.BRICKS) || currentState.is(Blocks.COBWEB)) {
                    level.setBlock(pos, entry.getValue(), 3);
                }
            }
        }
    }
}
