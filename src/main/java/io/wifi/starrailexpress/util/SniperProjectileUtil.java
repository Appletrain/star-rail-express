// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.function.Predicate;
public class SniperProjectileUtil {
    private static final int MAX_BARRIER_HOPS = 8;
    private static final double BARRIER_STEP_EPSILON = 0.05D;
    public static HitResult getSniperHitResult(Entity shooter, Predicate<Entity> filter, double range) {
        Level level = shooter.level();
        Vec3 eyePos = shooter.getEyePosition(1.0F);
        Vec3 lookVec = shooter.getViewVector(1.0F);
        Vec3 segmentStart = eyePos;
        double remainingRange = range;
        for (int hop = 0; hop < MAX_BARRIER_HOPS && remainingRange > 0.01D; hop++) {
            Vec3 segmentEnd = segmentStart.add(lookVec.scale(remainingRange));
            BlockHitResult blockHit = level.clip(new ClipContext(
                    segmentStart, segmentEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
            Vec3 effectiveEnd = blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation() : segmentEnd;
            Vec3 wallHit = WeaponRaycastUtils.findBuilderWallHit(level, segmentStart, effectiveEnd);
            boolean hitBuilderWall = false;
            if (wallHit != null && segmentStart.distanceToSqr(wallHit) < segmentStart.distanceToSqr(effectiveEnd)) {
                effectiveEnd = wallHit;
                hitBuilderWall = true;
            }
            AABB searchBox = new AABB(segmentStart, effectiveEnd).inflate(1.0D);
            EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                    level, shooter, segmentStart, effectiveEnd, searchBox, filter, 0.0F);
            if (entityHit != null) {
                return entityHit;
            }
            if (hitBuilderWall) {
                return BlockHitResult.miss(effectiveEnd, Direction.getNearest(lookVec.x, lookVec.y, lookVec.z),
                        BlockPos.containing(effectiveEnd));
            }
            if (blockHit.getType() == HitResult.Type.MISS) {
                return blockHit;
            }
            if (!WeaponRaycastUtils.isPassThroughBarrier(level, blockHit.getBlockPos())) {
                return blockHit;
            }
            Vec3 nextStart = blockHit.getLocation().add(lookVec.scale(BARRIER_STEP_EPSILON));
            double traveled = nextStart.subtract(eyePos).dot(lookVec);
            remainingRange = range - traveled;
            segmentStart = nextStart;
        }
        Vec3 endPos = eyePos.add(lookVec.scale(range));
        return BlockHitResult.miss(endPos, Direction.getNearest(lookVec.x, lookVec.y, lookVec.z),
                BlockPos.containing(endPos));
    }
}
