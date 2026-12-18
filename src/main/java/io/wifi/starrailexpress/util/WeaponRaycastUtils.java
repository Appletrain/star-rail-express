// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;
import io.wifi.starrailexpress.util.SniperProjectileUtil;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.entity.player.Player;
import io.wifi.starrailexpress.contract.combat.WeaponUsePredicates;

import io.wifi.starrailexpress.index.SREBlocks;
import io.wifi.starrailexpress.index.TMMBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.innocence.builder.BuilderWallPositions;
import org.jetbrains.annotations.Nullable;

/**
 * Shared raycast and multi-point line-of-sight checks for guns and weapons.
 *
 * <p>Avoids vanilla {@code LivingEntity.hasLineOfSight}'s eye-only check and 128-block hard cap,
 * handles Builder virtual walls, and supports pass-through barriers for sniper shots.
 */
public final class WeaponRaycastUtils {
    private static final int MAX_BARRIER_HOPS = 8;
    private static final double BARRIER_STEP_EPSILON = 0.05D;

    private WeaponRaycastUtils() {}

    public static HitResult includeExtraTargets(Player player, HitResult original, float range, boolean sniper) {
        var extra = WeaponUsePredicates.EXTRA_TARGET.invoker();
        HitResult hit = sniper ? SniperProjectileUtil.getSniperHitResult(player, extra::accepts, range)
                : ProjectileUtil.getHitResultOnViewVector(player, extra::accepts, range);
        if (hit instanceof EntityHitResult && (original == null || original.getType() == HitResult.Type.MISS
                || player.getEyePosition().distanceToSqr(hit.getLocation()) < player.getEyePosition().distanceToSqr(original.getLocation()))) {
            return hit;
        }
        return original;
    }

    public static boolean isPassThroughBarrier(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.is(Blocks.BARRIER)
                || state.is(Blocks.LIGHT)
                || state.is(SREBlocks.TRAIN_LIGHT)
                || state.is(SREBlocks.REMOTE_REDSTONE)
                || state.is(TMMBlocks.BARRIER_PANEL)
                || state.is(TMMBlocks.LIGHT_BARRIER);
    }

    @Nullable
    public static Vec3 findBuilderWallHit(Level level, Vec3 from, Vec3 to) {
        if (level == null || from == null || to == null || !BuilderWallPositions.hasWallsInLevel(level)) {
            return null;
        }
        double dist = from.distanceTo(to);
        if (dist < 1.0E-4D) {
            return BuilderWallPositions.isWallAt(level, BlockPos.containing(from)) ? from : null;
        }
        int steps = Math.max(1, (int) Math.ceil(dist * 4.0D));
        double inv = 1.0D / steps;
        double dx = to.x - from.x;
        double dy = to.y - from.y;
        double dz = to.z - from.z;
        for (int i = 0; i <= steps; i++) {
            double t = i * inv;
            double x = from.x + dx * t;
            double y = from.y + dy * t;
            double z = from.z + dz * t;
            if (BuilderWallPositions.isWallAt(level, BlockPos.containing(x, y, z))) {
                return new Vec3(x, y, z);
            }
        }
        return null;
    }

    public static boolean hasClearRay(Level level, Entity shooter, Vec3 from, Vec3 to, boolean ignoreBarriers) {
        if (level == null || from == null || to == null) {
            return false;
        }
        if (findBuilderWallHit(level, from, to) != null) {
            return false;
        }
        Vec3 delta = to.subtract(from);
        double totalDist = delta.length();
        if (totalDist < 1.0E-4D) {
            return true;
        }
        Vec3 dir = delta.scale(1.0D / totalDist);
        Vec3 segmentStart = from;
        for (int hop = 0; hop < MAX_BARRIER_HOPS; hop++) {
            BlockHitResult blockHit = level.clip(new ClipContext(
                    segmentStart, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
            if (blockHit.getType() == HitResult.Type.MISS) {
                return true;
            }
            if (!ignoreBarriers || !isPassThroughBarrier(level, blockHit.getBlockPos())) {
                return false;
            }
            Vec3 nextStart = blockHit.getLocation().add(dir.scale(BARRIER_STEP_EPSILON));
            if (nextStart.subtract(from).dot(dir) >= totalDist - 1.0E-4D) {
                return true;
            }
            segmentStart = nextStart;
        }
        return false;
    }

    public static boolean hasWeaponLineOfSight(Level level, Entity shooter, Entity target,
            double maxRange, boolean ignoreBarriers) {
        if (level == null || shooter == null || target == null || shooter.level() != target.level()) {
            return false;
        }
        if (shooter.distanceToSqr(target) > maxRange * maxRange) {
            return false;
        }
        Vec3 eyePos = shooter.getEyePosition();
        AABB box = target.getBoundingBox();
        double cx = (box.minX + box.maxX) * 0.5D;
        double cz = (box.minZ + box.maxZ) * 0.5D;
        double height = Math.max(0.1D, box.maxY - box.minY);
        double halfWidth = Math.max(0.0D, Math.min(box.maxX - box.minX, box.maxZ - box.minZ) * 0.5D);

        if (hasClearRay(level, shooter, eyePos, target.getEyePosition(), ignoreBarriers)) {
            return true;
        }
        if (hasClearRay(level, shooter, eyePos, new Vec3(cx, box.minY + height * 0.50D, cz), ignoreBarriers)) {
            return true;
        }
        if (hasClearRay(level, shooter, eyePos, new Vec3(cx, box.minY + height * 0.75D, cz), ignoreBarriers)) {
            return true;
        }
        if (hasClearRay(level, shooter, eyePos, new Vec3(cx, box.minY + height * 0.25D, cz), ignoreBarriers)) {
            return true;
        }
        if (halfWidth > 0.05D) {
            double toX = cx - eyePos.x;
            double toZ = cz - eyePos.z;
            double horizLen = Math.hypot(toX, toZ);
            if (horizLen > 1.0E-4D) {
                double rightX = (-toZ / horizLen) * (halfWidth * 0.75D);
                double rightZ = (toX / horizLen) * (halfWidth * 0.75D);
                double shoulderY = box.minY + height * 0.65D;
                if (hasClearRay(level, shooter, eyePos, new Vec3(cx + rightX, shoulderY, cz + rightZ), ignoreBarriers)) {
                    return true;
                }
                if (hasClearRay(level, shooter, eyePos, new Vec3(cx - rightX, shoulderY, cz - rightZ), ignoreBarriers)) {
                    return true;
                }
            }
        }
        return false;
    }
}
