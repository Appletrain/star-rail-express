// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.SpawnerBlock;
import net.minecraft.world.level.block.TrialSpawnerBlock;
import net.minecraft.world.level.block.VaultBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModEffects;
import java.util.ArrayDeque;
public final class HakoniwaVisionClientHandle {
    private static final int SCAN_INTERVAL_TICKS = 10;
    private static final double FLOOD_RADIUS = 3.2D;
    private static final int FLOOD_UP = 24;
    private static final int FLOOD_DOWN = 8;
    private static final int ROOF_CULL_HEIGHT = 72;
    private static final double SIGHT_RADIUS = 10.0D;
    private static final double SIGHT_CONE_TAN = 1.0D;
    private static final double CAMERA_NEAR_CULL_RADIUS = 5.0D;
    private static final float TOP_PITCH_THRESHOLD = 45.0F;
    private static final double ENTITY_CULL_MIN_HEIGHT = 2.0D;
    private static final int NO_CEILING = Integer.MIN_VALUE;
    private static final Direction[] DIRECTIONS = Direction.values();
    private static volatile Cull current;
    private static BlockPos lastScanOrigin = BlockPos.ZERO;
    private static long lastScanTick = Long.MIN_VALUE;
    private HakoniwaVisionClientHandle() {
    }
    public static void register() { ClientTickEvents.END_CLIENT_TICK.register(HakoniwaVisionClientHandle::tick); }
    public static boolean shouldHideBlock(BlockState state, int x, int y, int z) {
        Cull cull = current;
        return cull != null && cull.hides(state, x, y, z);
    }
    public static boolean shouldCullEntity(Entity entity) {
        Cull cull = current;
        if (cull == null) { return false; }
        Minecraft client = Minecraft.getInstance();
        if (entity == client.player || entity == client.getCameraEntity()) { return false; }
        LocalPlayer self = client.player;
        if (self != null && entity.getY() - self.getY() <= ENTITY_CULL_MIN_HEIGHT) { return false; }
        return cull.hides(null, entity.getBlockX(), entity.getBlockY(), entity.getBlockZ());
    }
    public static boolean isActive() { return current != null; }
    private static void tick(Minecraft client) {
        LocalPlayer player = client.player;
        if (player == null || client.level == null) {
            deactivate();
            return;
        }
        boolean twoDimensional = TwoDimensionalCameraClientHandle.isActive();
        if (!twoDimensional && !player.hasEffect(ModEffects.HAKONIWA_VISION)) {
            deactivate();
            return;
        }
        if (!twoDimensional && player.getXRot() <= TOP_PITCH_THRESHOLD) {
            deactivate();
            return;
        }
        Vec3 cameraPos = cameraPosition(client);
        if (cameraPos == null) {
            deactivate();
            return;
        }
        long gameTime = client.level.getGameTime();
        BlockPos origin = player.blockPosition();
        boolean due = lastScanTick == Long.MIN_VALUE || !origin.equals(lastScanOrigin)
                || gameTime - lastScanTick >= SCAN_INTERVAL_TICKS;
        if (!due) { return; }
        lastScanTick = gameTime;
        lastScanOrigin = origin;
        Cull next = Cull.of(floodCeilings(client.level, player), player.position(), cameraPos, client.level);
        if (next.equivalentTo(current)) { return; }
        publish(next);
    }
    private static Vec3 cameraPosition(Minecraft client) {
        Vec3 twoDimensional = TwoDimensionalCameraClientHandle.cameraPosition();
        if (twoDimensional != null) { return twoDimensional; }
        Camera camera = client.gameRenderer.getMainCamera();
        return camera.isInitialized() ? camera.getPosition() : null;
    }
    private static void deactivate() {
        publish(null);
        lastScanTick = Long.MIN_VALUE;
    }
    private static void publish(Cull next) {
        Cull previous = current;
        if (previous == null && next == null) { return; }
        current = next;
        if (previous != null) { markSectionsDirty(previous); }
        if (next != null) { markSectionsDirty(next); }
    }
    private static void markSectionsDirty(Cull cull) {
        Minecraft client = Minecraft.getInstance();
        if (client.levelRenderer == null) { return; }
        int sMinX = SectionPos.blockToSectionCoord(cull.minX);
        int sMinY = SectionPos.blockToSectionCoord(cull.minY);
        int sMinZ = SectionPos.blockToSectionCoord(cull.minZ);
        int sMaxX = SectionPos.blockToSectionCoord(cull.maxX);
        int sMaxY = SectionPos.blockToSectionCoord(cull.maxY);
        int sMaxZ = SectionPos.blockToSectionCoord(cull.maxZ);
        for (int sx = sMinX; sx <= sMaxX; sx++) {
            for (int sy = sMinY; sy <= sMaxY; sy++) {
                for (int sz = sMinZ; sz <= sMaxZ; sz++) { client.levelRenderer.setSectionDirtyWithNeighbors(sx, sy, sz); }
            }
        }
    }
    private static Long2IntOpenHashMap floodCeilings(Level level, LocalPlayer player) {
        Long2IntOpenHashMap ceilings = new Long2IntOpenHashMap();
        ceilings.defaultReturnValue(NO_CEILING);
        BlockPos seed = player.blockPosition().above();
        if (!isPassable(level, seed)) {
            seed = player.blockPosition();
            if (!isPassable(level, seed)) { return ceilings; }
        }
        int minY = seed.getY() - FLOOD_DOWN;
        int maxY = seed.getY() + FLOOD_UP;
        int seedX = seed.getX();
        int seedZ = seed.getZ();
        double radiusSqr = FLOOD_RADIUS * FLOOD_RADIUS;
        LongOpenHashSet visited = new LongOpenHashSet();
        ArrayDeque<BlockPos> stack = new ArrayDeque<>();
        stack.push(seed);
        visited.add(seed.asLong());
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        while (!stack.isEmpty()) {
            BlockPos pos = stack.pop();
            long column = packXZ(pos.getX(), pos.getZ());
            if (pos.getY() > ceilings.get(column)) { ceilings.put(column, pos.getY()); }
            double dx = pos.getX() - seedX;
            double dz = pos.getZ() - seedZ;
            if (dx * dx + dz * dz > radiusSqr) { continue; }
            for (Direction direction : DIRECTIONS) {
                cursor.setWithOffset(pos, direction);
                if (cursor.getY() > maxY || cursor.getY() < minY) { continue; }
                if (!visited.add(cursor.asLong())) { continue; }
                if (isPassable(level, cursor)) { stack.push(cursor.immutable()); }
            }
        }
        return ceilings;
    }
    private static boolean isPassable(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() || state.getCollisionShape(level, pos).isEmpty();
    }
    private static boolean isIgnoredType(BlockState state) {
        var block = state.getBlock();
        return block instanceof DoorBlock || block instanceof LadderBlock
                || block instanceof FaceAttachedHorizontalDirectionalBlock || block instanceof SpawnerBlock
                || block instanceof TrialSpawnerBlock || block instanceof VaultBlock;
    }
    private static long packXZ(int x, int z) { return ((long) x << 32) | (z & 0xFFFFFFFFL); }
    private static final class Cull {
        private final Long2IntOpenHashMap ceilings;
        private final double originX, originY, originZ;
        private final double cameraX, cameraY, cameraZ;
        private final int minX, minY, minZ, maxX, maxY, maxZ;
        private Cull(Long2IntOpenHashMap ceilings, double originX, double originY, double originZ,
                     double cameraX, double cameraY, double cameraZ, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
            this.ceilings = ceilings;
            this.originX = originX;
            this.originY = originY;
            this.originZ = originZ;
            this.cameraX = cameraX;
            this.cameraY = cameraY;
            this.cameraZ = cameraZ;
            this.minX = minX;
            this.minY = minY;
            this.minZ = minZ;
            this.maxX = maxX;
            this.maxY = maxY;
            this.maxZ = maxZ;
        }
        static Cull of(Long2IntOpenHashMap ceilings, Vec3 origin, Vec3 camera, Level level) {
            int pad = Mth.ceil(SIGHT_RADIUS) + 1;
            int minX = Mth.floor(Math.min(origin.x, camera.x)) - pad;
            int maxX = Mth.ceil(Math.max(origin.x, camera.x)) + pad;
            int minY = Mth.floor(Math.min(origin.y, camera.y)) - pad;
            int maxY = Mth.ceil(Math.max(origin.y, camera.y)) + pad;
            int minZ = Mth.floor(Math.min(origin.z, camera.z)) - pad;
            int maxZ = Mth.ceil(Math.max(origin.z, camera.z)) + pad;
            for (var entry : ceilings.long2IntEntrySet()) {
                int x = (int) (entry.getLongKey() >> 32);
                int z = (int) entry.getLongKey();
                int ceiling = entry.getIntValue();
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minZ = Math.min(minZ, z);
                maxZ = Math.max(maxZ, z);
                minY = Math.min(minY, ceiling + 1);
                maxY = Math.max(maxY, ceiling + ROOF_CULL_HEIGHT);
            }
            minY = Math.max(minY, level.getMinBuildHeight());
            maxY = Math.min(maxY, level.getMaxBuildHeight() - 1);
            return new Cull(ceilings, origin.x, origin.y, origin.z, camera.x, camera.y, camera.z,
                    minX, minY, minZ, maxX, maxY, maxZ);
        }
        boolean equivalentTo(Cull other) {
            return other != null && other.originX == this.originX && other.originY == this.originY
                    && other.originZ == this.originZ && other.cameraX == this.cameraX
                    && other.cameraY == this.cameraY && other.cameraZ == this.cameraZ && other.ceilings.equals(this.ceilings);
        }
        boolean hides(BlockState state, int x, int y, int z) {
            if (x < minX || x > maxX || y < minY || y > maxY || z < minZ || z > maxZ) { return false; }
            if (aboveCeiling(x, y, z)) { return true; }
            if (state != null && isIgnoredType(state)) { return false; }
            return insideSightCone(x + 0.5D, y + 0.5D, z + 0.5D);
        }
        private boolean aboveCeiling(int x, int y, int z) {
            int ceiling = ceilings.get(packXZ(x, z));
            return ceiling != NO_CEILING && y > ceiling && y - ceiling <= ROOF_CULL_HEIGHT;
        }
        private boolean insideSightCone(double blockX, double blockY, double blockZ) {
            if (blockY <= originY) { return false; }
            double axisX = cameraX - originX;
            double axisY = cameraY - originY;
            double axisZ = cameraZ - originZ;
            double axisLenSqr = axisX * axisX + axisY * axisY + axisZ * axisZ;
            if (axisLenSqr <= 1.0E-6D) { return false; }
            double toX = blockX - originX;
            double toY = blockY - originY;
            double toZ = blockZ - originZ;
            if (toX * toX + toY * toY + toZ * toZ >= axisLenSqr) { return false; }
            double camX = cameraX - blockX;
            double camY = cameraY - blockY;
            double camZ = cameraZ - blockZ;
            if (camX * camX + camY * camY + camZ * camZ < CAMERA_NEAR_CULL_RADIUS * CAMERA_NEAR_CULL_RADIUS) { return true; }
            double dot = toX * axisX + toY * axisY + toZ * axisZ;
            if (dot <= 0.0D) { return false; }
            double crossX = toY * axisZ - toZ * axisY;
            double crossY = toZ * axisX - toX * axisZ;
            double crossZ = toX * axisY - toY * axisX;
            double perpDistSqr = (crossX * crossX + crossY * crossY + crossZ * crossZ) / axisLenSqr;
            double projDist = dot / Math.sqrt(axisLenSqr);
            double radius = Math.min(projDist * SIGHT_CONE_TAN, SIGHT_RADIUS);
            return perpDistSqr <= radius * radius;
        }
    }
}
