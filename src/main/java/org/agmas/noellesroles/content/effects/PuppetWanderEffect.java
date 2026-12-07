// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.effects;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import java.util.Random;
public class PuppetWanderEffect extends MobEffect {
    private static final double SPEED = 0.12D;
    private static final long HEADING_BUCKET_TICKS = 15L;
    public PuppetWanderEffect() { super(MobEffectCategory.HARMFUL, 0x6A5ACD); }
    @Override public boolean isEnabled(FeatureFlagSet featureFlagSet) { return true; }
    @Override public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) { return true; }
    @Override public boolean applyEffectTick(LivingEntity livingEntity, int amplifier) {
        if (!(livingEntity instanceof ServerPlayer sp)) { return true; }
        if (!GameUtils.isPlayerAliveAndSurvival(sp)) { return true; }
        Level level = sp.level();
        long bucket = level.getGameTime() / HEADING_BUCKET_TICKS;
        long seed = sp.getUUID().getMostSignificantBits() ^ (bucket * 0x9E3779B97F4A7C15L);
        float yaw = new Random(seed).nextFloat() * 360.0F - 180.0F;
        double rad = Math.toRadians(yaw);
        double dirX = -Math.sin(rad);
        double dirZ = Math.cos(rad);
        sp.setYRot(yaw);
        sp.setYHeadRot(yaw);
        boolean stepAllowed = true;
        if (sp.onGround()) {
            double nx = sp.getX() + dirX * 0.6D;
            double nz = sp.getZ() + dirZ * 0.6D;
            BlockPos below = BlockPos.containing(nx, sp.getY() - 0.2D, nz);
            stepAllowed = !level.getBlockState(below).getCollisionShape(level, below).isEmpty();
        }
        double horizontalX = stepAllowed ? dirX * SPEED : 0.0D;
        double horizontalZ = stepAllowed ? dirZ * SPEED : 0.0D;
        double vertical = sp.onGround() ? 0.0D : -0.12D;
        Vec3 delta = new Vec3(horizontalX, vertical, horizontalZ);
        sp.move(MoverType.SELF, delta);
        sp.setDeltaMovement(horizontalX, vertical, horizontalZ);
        sp.hasImpulse = true;
        if (horizontalX != 0.0D || horizontalZ != 0.0D) {
            sp.connection.teleport(sp.getX(), sp.getY(), sp.getZ(), sp.getYRot(), sp.getXRot());
        }
        return true;
    }
}
