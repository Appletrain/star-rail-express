// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.item;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.original.NunchuckHitPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
public class NunchuckItem extends Item {
    public static final double ATTACK_RANGE = 5.0;
    public NunchuckItem(Properties settings) { super(settings.stacksTo(1)); }
    @Override public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (world.isClientSide) {
            final var gameComponent = SREClient.gameComponent;
            if (gameComponent != null) {
                final var role = gameComponent.getRole(user);
                if (role != null && !role.onUseGun(user)) { return InteractionResultHolder.fail(stack); }
            }
            Player target = getTargetPlayer(user);
            if (target != null) {
                int direction = user.isShiftKeyDown() ? 3 : 1;
                ClientPlayNetworking.send(new NunchuckHitPayload(target.getId(), direction));
            }
        } else {
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(world);
            final var role = gameWorldComponent.getRole(user);
            if (role != null && !role.onUseGun(user)) { return InteractionResultHolder.fail(stack); }
        }
        return InteractionResultHolder.consume(stack);
    }
    public static Player getTargetPlayer(Player user) {
        HitResult hitResult = ProjectileUtil.getHitResultOnViewVector(user, entity -> entity instanceof Player player &&
                        GameUtils.isPlayerAliveAndSurvival(player) && player != user, (float) ATTACK_RANGE);
        if (hitResult instanceof EntityHitResult entityHitResult && entityHitResult.getEntity() instanceof Player target) {
            return target;
        }
        return null;
    }
    public static Vec3 getKnockbackDirection(Player attacker, int direction) {
        Vec3 look = attacker.getLookAngle();
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 left = up.cross(look);
        if (left.lengthSqr() < 1.0E-6) {
            float yawRad = attacker.getYRot() * ((float) Math.PI / 180.0F);
            Vec3 flatLook = new Vec3(-Math.sin(yawRad), 0, Math.cos(yawRad));
            left = up.cross(flatLook);
        }
        left = left.normalize();
        Vec3 right = left.scale(-1);
        Vec3 backward = look.scale(-1);
        Vec3 forward = look;
        return switch (direction) {
            case 0 -> left;
            case 1 -> right;
            case 2 -> backward;
            case 3 -> forward;
            default -> backward;
        };
    }
    public static boolean isPlayerNearBlock(Player player) {
        var pos = player.blockPosition();
        int[][] offsets = {
            {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}
        };
        for (int[] offset : offsets) {
            var checkPos = pos.offset(offset[0], offset[1], offset[2]);
            if (!player.level().getBlockState(checkPos).isAir()) { return true; }
        }
        return false;
    }
}
