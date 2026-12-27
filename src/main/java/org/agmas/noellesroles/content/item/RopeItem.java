// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.TargetSelectionFilter;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.init.ModEffects;
import java.util.List;
public class RopeItem extends Item implements AdventureUsable {
    private static final int MAX_DURABILITY = 2;
    private static final int SUCCESS_COOLDOWN = 5 * 20;
    public static final int MAX_DISTANCE = 20;
    private static final int TARGET_IMMUNITY_DURATION = 10 * 20;
    private static final java.util.Map<java.util.UUID, Long> ropeImmunityMap = new java.util.HashMap<>();
    public RopeItem(Properties settings) { super(settings); }
    @Override public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (stack.getDamageValue() >= MAX_DURABILITY) {
            if (!world.isClientSide) {
                player.displayClientMessage(Component.translatable("item.noellesroles.rope.no_durability")
                                .withStyle(ChatFormatting.RED), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            if (!world.isClientSide) {
                player.displayClientMessage(Component.translatable("item.noellesroles.rope.on_cooldown")
                                .withStyle(ChatFormatting.RED), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        Player target = findTargetedPlayerInView(world, player, MAX_DISTANCE);
        if (target == null) {
            if (!world.isClientSide) {
                player.displayClientMessage(Component.translatable("item.noellesroles.rope.no_target")
                                .withStyle(ChatFormatting.YELLOW), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        if (!world.isClientSide) {
            if (SRE.REPLAY_MANAGER != null) { SRE.REPLAY_MANAGER.recordRopePull(player.getUUID(), target.getUUID()); }
            if (!player.isCreative()) {
                player.getCooldowns().addCooldown(this, SUCCESS_COOLDOWN);
                stack.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
            }
            pullPlayer(player, target, 1.5);
            ropeImmunityMap.put(target.getUUID(), System.currentTimeMillis());
            spawnRopeParticles(world, player, target);
            world.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.PLAYERS, 1.0f, 1.0f);
            player.displayClientMessage(Component.translatable("item.noellesroles.rope.success").withStyle(ChatFormatting.GREEN),
                    true);
        }
        return InteractionResultHolder.success(stack);
    }
    public static Player findTargetedPlayerInView(Level world, Player player, double bestDistance) {
        double maxRange = Math.min(bestDistance, MAX_DISTANCE);
        double closestDistance = maxRange + 1.0E-6;
        Player targetedPlayer = null;
        var eyePos = player.getEyePosition(1.0f);
        var viewVector = player.getViewVector(1.0f);
        for (Player target : world.players()) {
            if (target == player)
                continue;
            if (!target.isAlive() || target.isCreative() || target.isSpectator())
                continue;
            if (!GameUtils.isPlayerAliveAndSurvival(target) || target.hasEffect(ModEffects.SAFE_TIME))
                continue;
            if (player instanceof ServerPlayer sp
                    && TargetSelectionFilter.isServerTargetBlocked(sp, target.getUUID()))
                continue;
            Long lastPulledTime = ropeImmunityMap.get(target.getUUID());
            if (lastPulledTime != null) {
                long timeSincePulled = System.currentTimeMillis() - lastPulledTime;
                if (timeSincePulled < TARGET_IMMUNITY_DURATION * 50L) { continue; }
            }
            double distance = player.distanceTo(target);
            if (distance > maxRange)
                continue;
            var targetBB = target.getBoundingBox().inflate(0.5);
            if (isLineIntersectsBox(eyePos, viewVector, targetBB, maxRange + 1.0)) {
                var toEyePos = target.position().subtract(eyePos);
                double projection = toEyePos.dot(viewVector);
                var closestPointOnRay = eyePos.add(viewVector.scale(projection));
                double perpendicularDistance = target.position().distanceTo(closestPointOnRay);
                if (perpendicularDistance < 2.0 && distance <= closestDistance) {
                    closestDistance = distance;
                    targetedPlayer = target;
                }
            }
        }
        return targetedPlayer;
    }
    public static boolean isLineIntersectsBox(net.minecraft.world.phys.Vec3 rayOrigin, net.minecraft.world.phys.Vec3 rayDirection,
            net.minecraft.world.phys.AABB box, double maxDistance) {
        double tMin = Double.NEGATIVE_INFINITY;
        double tMax = Double.POSITIVE_INFINITY;
        if (Math.abs(rayDirection.x) < 1e-6) {
            if (rayOrigin.x < box.minX || rayOrigin.x > box.maxX) { return false; }
        } else {
            double t1 = (box.minX - rayOrigin.x) / rayDirection.x;
            double t2 = (box.maxX - rayOrigin.x) / rayDirection.x;
            tMin = Math.max(tMin, Math.min(t1, t2));
            tMax = Math.min(tMax, Math.max(t1, t2));
        }
        if (Math.abs(rayDirection.y) < 1e-6) {
            if (rayOrigin.y < box.minY || rayOrigin.y > box.maxY) { return false; }
        } else {
            double t1 = (box.minY - rayOrigin.y) / rayDirection.y;
            double t2 = (box.maxY - rayOrigin.y) / rayDirection.y;
            tMin = Math.max(tMin, Math.min(t1, t2));
            tMax = Math.min(tMax, Math.max(t1, t2));
        }
        if (Math.abs(rayDirection.z) < 1e-6) {
            if (rayOrigin.z < box.minZ || rayOrigin.z > box.maxZ) { return false; }
        } else {
            double t1 = (box.minZ - rayOrigin.z) / rayDirection.z;
            double t2 = (box.maxZ - rayOrigin.z) / rayDirection.z;
            tMin = Math.max(tMin, Math.min(t1, t2));
            tMax = Math.min(tMax, Math.max(t1, t2));
        }
        return tMax >= tMin && tMin >= 0 && tMin <= maxDistance;
    }
    public static void pullPlayer(Player player, Player target, double maxDistance) {
        target.setLastHurtByMob(player);
        if (player instanceof ServerPlayer) { target.setLastHurtByPlayer(player); }
        var viewVector = player.getViewVector(1.0f);
        double step = 0.2;
        int steps = (int) Math.ceil(maxDistance / step) + 1;
        Level level = player.level();
        AABB lastValidBox = null;
        var lastValidPos = player.position();
        for (int i = 0; i <= steps; i++) {
            double currentDistance = Math.min(i * step, maxDistance);
            var targetPos = player.position().add(viewVector.x * currentDistance, 0, viewVector.z * currentDistance);
            var pose = target.getPose();
            var dimensions = target.getDimensions(pose);
            double width = dimensions.width();
            double height = dimensions.height();
            var candidateBox = new AABB(targetPos.x - width / 2, targetPos.y, targetPos.z - width / 2,
                    targetPos.x + width / 2, targetPos.y + height, targetPos.z + width / 2);
            if (level.getWorldBorder().isWithinBounds(candidateBox) && level.noCollision(target, candidateBox)) {
                lastValidBox = candidateBox;
                lastValidPos = targetPos;
            } else {
                if (lastValidBox != null) {
                    teleportPlayer(target, lastValidPos.x, lastValidPos.y, lastValidPos.z);
                } else {
                    var fallbackPos = player.position();
                    teleportPlayer(target, fallbackPos.x, fallbackPos.y, fallbackPos.z);
                }
                return;
            }
        }
        teleportPlayer(target, lastValidPos.x, lastValidPos.y, lastValidPos.z);
    }
    public static void teleportPlayer(Player target, double x, double y, double z) {
        if (target instanceof ServerPlayer serverTarget) {
            serverTarget.teleportTo(x, y, z);
        } else { target.moveTo(x, y, z); }
    }
    private void spawnRopeParticles(Level world, Player player, Player target) {
        if (!(world instanceof ServerLevel serverLevel))
            return;
        int particleCount = 20;
        for (int i = 0; i < particleCount; i++) {
            double ratio = i / (double) particleCount;
            var particlePos = player.position().lerp(target.position(), ratio);
            double offsetX = (world.random.nextDouble() - 0.5) * 0.3;
            double offsetY = (world.random.nextDouble() - 0.5) * 0.3 + 0.5;
            double offsetZ = (world.random.nextDouble() - 0.5) * 0.3;
            particlePos = particlePos.add(offsetX, offsetY, offsetZ);
            serverLevel.sendParticles(ParticleTypes.CRIT, particlePos.x, particlePos.y, particlePos.z, 1, 0.0, 0.0, 0.0, 0.0
            );
        }
        serverLevel.sendParticles(ParticleTypes.SMOKE, player.getX(), player.getY() + 1.0, player.getZ(), 10, 0.3, 0.3, 0.3, 0.02
        );
        serverLevel.sendParticles(ParticleTypes.SMOKE, target.getX(), target.getY() + 1.0, target.getZ(), 10, 0.3, 0.3, 0.3, 0.02
        );
        for (int i = 0; i < 5; i++) {
            var midPos = player.position().lerp(target.position(), 0.5);
            serverLevel.sendParticles(ParticleTypes.CLOUD, midPos.x, midPos.y + 1.0, midPos.z, 1,
                    (world.random.nextDouble() - 0.5) * 0.5, (world.random.nextDouble() - 0.5) * 0.5,
                    (world.random.nextDouble() - 0.5) * 0.5, 0.0);
        }
    }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag type) {
        tooltip.add(Component.translatable("item.noellesroles.rope.tooltip.durability",
                MAX_DURABILITY - stack.getDamageValue(), MAX_DURABILITY).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.noellesroles.rope.tooltip.use").withStyle(ChatFormatting.AQUA));
        super.appendHoverText(stack, context, tooltip, type);
    }
}
