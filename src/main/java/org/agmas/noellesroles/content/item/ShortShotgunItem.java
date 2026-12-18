// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.internal.ServerWeaponPipeline;
import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents.GunKind;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.HeldLikeBat;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.TrainWeapon;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.init.NRSounds;
import java.util.List;
public class ShortShotgunItem extends Item implements HeldLikeBat, TrainWeapon {
    private static final int MIN_CHARGE_TICKS = 4;
    private static final int MAX_CHARGE_TICKS = 40;
    private static final double MIN_KILL_RANGE = 2.0;
    private static final double MAX_KILL_RANGE = 4.0;
    private static final double KNOCKBACK_UNLOCK_RANGE = 3.0;
    private static final double KNOCKBACK_RANGE_EXTENSION = 2.0;
    private static final double FAN_HALF_ANGLE_DEGREES = 35.0;
    public ShortShotgunItem(Item.Properties settings) { super(settings); }
    private static boolean canUseShotgun(Level world, Player player) {
        if (player == null || !GameUtils.isPlayerAliveAndSurvivalOrCreative(player)) {
            return false;
        }
        if (player.isCreative()) {
            return true;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(world);
        if (gameWorld == null || !gameWorld.isRunning()) {
            return false;
        }
        return !player.hasEffect(ModEffects.SAFE_TIME)
                && !player.hasEffect(ModEffects.USED_BANED)
                && (!player.hasEffect(ModEffects.TIME_STOP)
                        || TimeStopEffect.canMovePlayers.contains(player.getUUID()));
    }
    @Override public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!canUseShotgun(world, user)) { return InteractionResultHolder.pass(stack); }
        if (user.getCooldowns().isOnCooldown(this)) { return InteractionResultHolder.fail(stack); }
        if (!world.isClientSide) {
            world.playSound(null, user.blockPosition(), NRSounds.SHOTGUNU_COCK, SoundSource.PLAYERS, 1.0F, 1.0F);
        }
        user.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.CROSSBOW; }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.noellesroles.short_shotgun.tooltip").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.noellesroles.short_shotgun.tooltip2").withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
    @Override public int getUseDuration(ItemStack stack, LivingEntity user) { return 72000; }
    @Override public void releaseUsing(ItemStack stack, Level world, LivingEntity user, int remainingUseTicks) {
        if (world.isClientSide || !(user instanceof net.minecraft.server.level.ServerPlayer player)) { return; }
        if (!canUseShotgun(world, player) || player.getCooldowns().isOnCooldown(this)) { return; }
        if (remainingUseTicks > this.getUseDuration(stack, user) - MIN_CHARGE_TICKS) { return; }
        ServerLevel serverLevel = (ServerLevel) world;
        int chargeTicks = this.getUseDuration(stack, user) - remainingUseTicks;
        double killRange = getKillRange(chargeTicks);
        var shot = ServerWeaponPipeline.begin(player, stack, GunKind.SHORT_SHOTGUN, null, 600, killRange);
        if (shot == null) return;
        if (!shot.verdict().suppressSound()) world.playSound(null, player.blockPosition(), NRSounds.SHOTGUN_FIRE, SoundSource.PLAYERS, 1.0F, 1.0F);
        if (!shot.verdict().suppressMuzzleFlash()) spawnFlameParticles(serverLevel, player, killRange);
        Vec3 look = player.getLookAngle();
        Vec3 l2 = new Vec3(look.x, 0, look.z);
        double llen = Math.sqrt(l2.x * l2.x + l2.z * l2.z);
        if (llen > 0) {
            Vec3 nlook = l2.scale(1.0 / llen);
            double cosHalfAngle = Math.cos(Math.toRadians(FAN_HALF_ANGLE_DEGREES));
            double knockbackRange = killRange >= KNOCKBACK_UNLOCK_RANGE ? killRange + KNOCKBACK_RANGE_EXTENSION : killRange;
            applyFanEffect(world, player, nlook, cosHalfAngle, killRange, knockbackRange);
        }
        if (!player.isCreative()) {
            InteractionHand usedHand = player.getUsedItemHand();
            if (shot.verdict().consumeAmmoOrDurability()) stack.hurtAndBreak(1, player, usedHand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
            player.getCooldowns().addCooldown(ModItems.SHORT_SHOTGUN, shot.cooldown(600));
        }
        shot.finish();
    }
    private static double getKillRange(int chargeTicks) {
        double chargeProgress = Math.min(1.0, Math.max(0.0,
                (double) (chargeTicks - MIN_CHARGE_TICKS) / (MAX_CHARGE_TICKS - MIN_CHARGE_TICKS)));
        return MIN_KILL_RANGE + (MAX_KILL_RANGE - MIN_KILL_RANGE) * chargeProgress;
    }
    private static void applyFanEffect(Level world, Player player, Vec3 nlook, double cosHalfAngle,
                                       double killRange, double maxRange) {
        double playerY = player.getY();
        AABB searchBox = player.getBoundingBox().inflate(maxRange + 1.0, 2.0, maxRange + 1.0);
        List<Player> candidates = world.getEntitiesOfClass(Player.class, searchBox,
                p -> p != player && GameUtils.isPlayerAliveAndSurvival(p) && !p.hasEffect(ModEffects.SAFE_TIME));
        for (Player target : candidates) {
            if (target.getY() < playerY - 2.0 || target.getY() > playerY + 2.5) { continue; }
            double dx = target.getX() - player.getX();
            double dz = target.getZ() - player.getZ();
            double distSq = dx * dx + dz * dz;
            if (distSq > maxRange * maxRange) { continue; }
            double dist = Math.sqrt(distSq);
            if (dist > 1e-6) {
                double dot = (nlook.x * dx + nlook.z * dz) / dist;
                if (dot < cosHalfAngle) { continue; }
            }
            if (!canSeeTarget(world, player, target)) { continue; }
            if (dist <= killRange) {
                GameUtils.killPlayer(target, true, player, Noellesroles.id("short_shotgun"));
            } else {
                target.hurt(player.damageSources().playerAttack(player), 1.0F);
                target.knockback(0.5F, player.getX() - target.getX(), player.getZ() - target.getZ());
            }
        }
    }
    private void spawnFlameParticles(ServerLevel serverLevel, Player player, double killRange) {
        Vec3 look = player.getLookAngle();
        double startX = player.getX() + look.x * 0.5;
        double startY = player.getY() + player.getEyeHeight() * 0.5;
        double startZ = player.getZ() + look.z * 0.5;
        for (int i = 0; i < 15; i++) {
            double spread = 0.3;
            double speed = 0.15 + serverLevel.random.nextDouble() * 0.1;
            double offsetX = (serverLevel.random.nextDouble() - 0.5) * spread;
            double offsetY = (serverLevel.random.nextDouble() - 0.5) * spread;
            double offsetZ = (serverLevel.random.nextDouble() - 0.5) * spread;
            serverLevel.sendParticles(ParticleTypes.FLAME, startX + offsetX, startY + offsetY, startZ + offsetZ, 1,
                    look.x * speed + (serverLevel.random.nextDouble() - 0.5) * 0.05,
                    look.y * speed + (serverLevel.random.nextDouble() - 0.5) * 0.05,
                    look.z * speed + (serverLevel.random.nextDouble() - 0.5) * 0.05, 0.02);
        }
        for (int i = 0; i < 8; i++) {
            double spread = 0.4;
            double speed = 0.08 + serverLevel.random.nextDouble() * 0.05;
            double offsetX = (serverLevel.random.nextDouble() - 0.5) * spread;
            double offsetY = (serverLevel.random.nextDouble() - 0.5) * spread;
            double offsetZ = (serverLevel.random.nextDouble() - 0.5) * spread;
            serverLevel.sendParticles(ParticleTypes.SMOKE, startX + offsetX, startY + offsetY, startZ + offsetZ, 1,
                    look.x * speed, look.y * speed + 0.02, look.z * speed, 0.01);
        }
        for (int i = 0; i < 10; i++) {
            double spread = 0.2;
            double speed = 0.12 + serverLevel.random.nextDouble() * 0.08;
            double offsetX = (serverLevel.random.nextDouble() - 0.5) * spread;
            double offsetY = (serverLevel.random.nextDouble() - 0.5) * spread;
            double offsetZ = (serverLevel.random.nextDouble() - 0.5) * spread;
            serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, startX + offsetX, startY + offsetY, startZ + offsetZ, 1,
                    look.x * speed + (serverLevel.random.nextDouble() - 0.5) * 0.03, look.y * speed + 0.03,
                    look.z * speed + (serverLevel.random.nextDouble() - 0.5) * 0.03, 0.01);
        }
        Vec3 horizontalLook = new Vec3(look.x, 0.0, look.z);
        double lookLength = horizontalLook.length();
        if (lookLength <= 0.0) { return; }
        Vec3 nlook = horizontalLook.scale(1.0 / lookLength);
        spawnFanParticles(serverLevel, player, nlook, 0.4, killRange, ParticleTypes.FLAME, 0.02);
        spawnFanBoundaryParticles(serverLevel, player, nlook, killRange, ParticleTypes.SOUL_FIRE_FLAME);
        if (killRange >= KNOCKBACK_UNLOCK_RANGE) {
            double knockbackRange = killRange + KNOCKBACK_RANGE_EXTENSION;
            spawnFanParticles(serverLevel, player, nlook, killRange, knockbackRange, ParticleTypes.SMOKE, 0.01);
            spawnFanBoundaryParticles(serverLevel, player, nlook, knockbackRange, ParticleTypes.SMOKE);
        }
    }
    private static void spawnFanParticles(ServerLevel serverLevel, Player player, Vec3 nlook, double minRange, double maxRange,
                                          net.minecraft.core.particles.ParticleOptions particle, double speed) {
        double y = player.getY() + 0.85;
        for (double distance = minRange; distance <= maxRange + 0.001; distance += 0.35) {
            for (double angle = -FAN_HALF_ANGLE_DEGREES; angle <= FAN_HALF_ANGLE_DEGREES + 0.001; angle += 7.0) {
                Vec3 dir = rotateHorizontal(nlook, Math.toRadians(angle));
                double jitter = (serverLevel.random.nextDouble() - 0.5) * 0.12;
                double x = player.getX() + dir.x * distance + jitter;
                double z = player.getZ() + dir.z * distance + jitter;
                serverLevel.sendParticles(particle, x, y, z, 1, 0.03, 0.02, 0.03, speed);
            }
        }
    }
    private static void spawnFanBoundaryParticles(ServerLevel serverLevel, Player player, Vec3 nlook, double range,
                                                  net.minecraft.core.particles.ParticleOptions particle) {
        double y = player.getY() + 0.9;
        for (double angle = -FAN_HALF_ANGLE_DEGREES; angle <= FAN_HALF_ANGLE_DEGREES + 0.001; angle += 3.5) {
            Vec3 dir = rotateHorizontal(nlook, Math.toRadians(angle));
            double x = player.getX() + dir.x * range;
            double z = player.getZ() + dir.z * range;
            serverLevel.sendParticles(particle, x, y, z, 1, 0.02, 0.02, 0.02, 0.0);
        }
    }
    private static Vec3 rotateHorizontal(Vec3 vec, double radians) {
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        return new Vec3(vec.x * cos - vec.z * sin, 0.0, vec.x * sin + vec.z * cos);
    }
    private static boolean canSeeTarget(Level world, Player shooter, Player target) {
        Vec3 from = shooter.getEyePosition();
        Vec3 to = target.getEyePosition();
        BlockHitResult hit = world.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        if (hit.getType() == BlockHitResult.Type.MISS) { return true; }
        double distToHitSq = from.distanceToSqr(hit.getLocation());
        double distToTargetSq = from.distanceToSqr(to);
        return distToHitSq >= distToTargetSq - 1e-5;
    }
}
