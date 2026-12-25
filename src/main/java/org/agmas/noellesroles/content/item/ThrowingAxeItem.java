// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.api.ChargeableItem;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.TrainWeapon;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.agmas.noellesroles.content.entity.FlyingAxeEntity;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.NotNull;
public class ThrowingAxeItem extends Item implements ChargeableItem, TrainWeapon {
    public static final int CHARGE_TICKS = 16;
    public static final int COOLDOWN_TICKS = 20 * 3;
    private static final int MAX_USE_DURATION = 72000;
    public ThrowingAxeItem(Item.Properties settings) { super(settings); }
    @Override public int getMaxChargeTime(ItemStack stack, Player player) { return CHARGE_TICKS; }
    @Override public InteractionResultHolder<ItemStack> use(@NotNull Level world, @NotNull Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        SRERole role = getRole(world, user);
        if (role != null && !role.onUseGun(user)) { return InteractionResultHolder.fail(stack); }
        if (user.getCooldowns().isOnCooldown(this)) { return InteractionResultHolder.fail(stack); }
        if (user.isSpectator() || user.hasEffect(ModEffects.SAFE_TIME)) { return InteractionResultHolder.fail(stack); }
        user.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }
    @Override
    public void releaseUsing(@NotNull ItemStack stack, @NotNull Level world, @NotNull LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player user)) { return; }
        int charged = this.getUseDuration(stack, entity) - timeLeft;
        if (charged < CHARGE_TICKS) { return; }
        SRERole role = getRole(world, user);
        if (role != null && !role.onUseGun(user)) { return; }
        if (user.getCooldowns().isOnCooldown(this) || user.isSpectator() || user.hasEffect(ModEffects.SAFE_TIME)) { return; }
        if (!world.isClientSide && user instanceof ServerPlayer serverPlayer) {
            FlyingAxeEntity axe = new FlyingAxeEntity(ModEntities.FLYING_AXE, user, world,
                    ModItems.THROWING_AXE.getDefaultInstance());
            Vec3 spawnPos = resolveSafeSpawnPos(world, user);
            axe.setPos(spawnPos);
            Vec3 look = Vec3.directionFromRotation(user.getXRot(), user.getYRot());
            axe.shoot(look.x, look.y, look.z, 2.5f, 0.0f);
            axe.setOwner(user);
            world.addFreshEntity(axe);
            ServerLevel serverLevel = serverPlayer.serverLevel();
            serverLevel.playSound(null, axe.getX(), axe.getY(), axe.getZ(),
                    SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 1.0f, 0.9f);
            if (!user.isCreative()) {
                user.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
                stack.shrink(1);
            }
        }
        user.swing(user.getUsedItemHand());
    }
    private static Vec3 resolveSafeSpawnPos(Level world, Player user) {
        Vec3 preferred = user.getEyePosition().subtract(0.0, 0.15, 0.0);
        if (!isInsideBlockCollider(world, preferred)) {
            return preferred;
        }
        return new Vec3(user.getX(), user.getY() + user.getBbHeight() * 0.6, user.getZ());
    }
    private static boolean isInsideBlockCollider(Level world, Vec3 pos) {
        BlockPos blockPos = BlockPos.containing(pos);
        VoxelShape shape = world.getBlockState(blockPos).getCollisionShape(world, blockPos);
        if (shape.isEmpty()) {
            return false;
        }
        for (AABB box : shape.toAabbs()) {
            if (box.move(blockPos).contains(pos)) {
                return true;
            }
        }
        return false;
    }
    @Override public int getUseDuration(@NotNull ItemStack stack, @NotNull LivingEntity entity) { return MAX_USE_DURATION; }
    @Override public @NotNull UseAnim getUseAnimation(@NotNull ItemStack stack) { return UseAnim.SPEAR; }
    private static SRERole getRole(Level world, Player user) {
        if (world.isClientSide) {
            return getClientRole(user);
        }
        var gameComponent = SREGameWorldComponent.KEY.get(world);
        return gameComponent == null ? null : gameComponent.getRole(user);
    }
    @Environment(EnvType.CLIENT)
    private static SRERole getClientRole(Player user) {
        var gameComponent = SREClient.gameComponent;
        return gameComponent == null ? null : gameComponent.getRole(user);
    }
}
