// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import io.wifi.starrailexpress.content.block_entity.SmallDoorBlockEntity;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.FunnyItems;
public class BowenBadgeItem extends Item implements AdventureUsable {
    public BowenBadgeItem(Properties properties) { super(properties); }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand usedHand) {
        ItemStack itemStack = player.getItemInHand(usedHand);
        player.startUsingItem(usedHand);
        return InteractionResultHolder.consume(itemStack);
    }
    @Override public int getUseDuration(ItemStack stack, LivingEntity entity) { return 10 * 20; }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.BOW; }
    public static void fowardAndKnockbackPlayerNearby(Level level, Player player, float force) {
        float g = player.getYRot();
        float k = -Mth.sin(g * ((float) Math.PI / 180F));
        float m = Mth.cos(g * ((float) Math.PI / 180F));
        float horizLen = Mth.sqrt(k * k + m * m);
        float kNorm = k / horizLen;
        float mNorm = m / horizLen;
        Vec3 playerPos = player.position();
        AABB nearbyBox = new AABB(playerPos, playerPos).inflate(3.0, 1.5, 3.0);
        Vec3 dashFront = playerPos.add(kNorm * 2.5, 0, mNorm * 2.5);
        AABB collisionBox = new AABB(dashFront, dashFront).inflate(0.8, 1.0, 0.8);
        for (var entity : level.getEntities(player, nearbyBox)) {
            if (!(entity instanceof LivingEntity target))
                continue;
            if (collisionBox.intersects(target.getBoundingBox()))
                continue;
            Vec3 knockback = target.position().subtract(playerPos).multiply(1, 0, 1).normalize().scale(0.5);
            target.push(knockback.x, 0, knockback.z);
            target.hurtMarked = true;
            if (level instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER,
                        target.getX(), target.getY() + 1, target.getZ(), 1, 0, 0, 0, 0);
            }
        }
        player.push(kNorm * force, 0.0, mNorm * force);
        player.hurtMarked = true;
    }
    @Override public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        if (!(entity instanceof Player player))
            return;
        if (level.isClientSide)
            return;
        if (!player.isAutoSpinAttack())
            return;
        Vec3 playerPos = player.position();
        Vec3 movement = player.getDeltaMovement();
        Vec3 dashDir = movement.multiply(1, 0, 1).normalize();
        Vec3 frontCenter = playerPos.add(dashDir.scale(0.8));
        AABB collisionBox = new AABB(frontCenter, frontCenter).inflate(0.6, 0.9, 0.6);
        for (var e : level.getEntities(player, collisionBox)) {
            if (!(e instanceof Player targetPlayer))
                continue;
            player.setDeltaMovement(0, player.getDeltaMovement().y, 0);
            Vec3 knockbackDir = targetPlayer.position().subtract(playerPos).multiply(1, 0, 1).normalize();
            targetPlayer.push(knockbackDir.x * 2.5, 0.5, knockbackDir.z * 2.5);
            if (GameUtils.isPlayerAliveAndSurvival(targetPlayer)) {
                GameUtils.killPlayer(targetPlayer, true, player, Noellesroles.id("bowen"));
            }
            break;
        }
    }
    @Override public void onUseTick(Level level, LivingEntity livingEntity, ItemStack itemStack, int remainingUseDuration) {
        if (level instanceof ServerLevel serverLevel && livingEntity instanceof Player player) {
            int maxDuration = 40;
            int usedTicks = maxDuration - remainingUseDuration;
            float progress = Math.min(1.0f, (float) usedTicks / maxDuration);
            double x = player.getX();
            double y = player.getY() + 1.5;
            double z = player.getZ();
            float yaw = player.getYRot();
            @SuppressWarnings("unused")
            float pitch = player.getXRot();
            float yawRad = yaw * ((float) Math.PI / 180F);
            float radius = 0.5f + (progress * 1.5f);
            int particleCount = 2 + (int) (progress * 4);
            for (int i = 0; i < particleCount; i++) {
                float angle = (level.random.nextFloat() * 360F) * ((float) Math.PI / 180F);
                float horizontalOffset = radius * Mth.cos(angle);
                float verticalOffset = (level.random.nextFloat() - 0.5f) * 1.5f;
                float depthOffset = radius * Mth.sin(angle);
                double offsetX = horizontalOffset * Mth.cos(yawRad) - depthOffset * Mth.sin(yawRad);
                double offsetZ = horizontalOffset * Mth.sin(yawRad) + depthOffset * Mth.cos(yawRad);
                double particleX = x + offsetX;
                double particleY = y + verticalOffset;
                double particleZ = z + offsetZ;
                serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.PORTAL, particleX, particleY, particleZ, 1,
                        0.0, 0.0, 0.0, 0.05 * progress
                );
                if (level.random.nextInt(100) == 0) {
                    serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.FLASH, particleX, particleY, particleZ,
                            1, 0.0, 0.0, 0.0, 0.0);
                }
            }
        }
        super.onUseTick(level, livingEntity, itemStack, remainingUseDuration);
    }
    @Override public void releaseUsing(ItemStack itemStack, Level level, LivingEntity livingEntity, int remainingUseDuration) {
        if (!(livingEntity instanceof Player player))
            return;
        if (this.getUseDuration(itemStack, livingEntity) - remainingUseDuration < 20 * 2) { return; }
        if (livingEntity.isSpectator()) { return; }
        var holder = EnchantmentHelper.pickHighestLevel(itemStack, EnchantmentEffectComponents.TRIDENT_SOUND)
                .orElse(SoundEvents.TRIDENT_THROW);
        player.awardStat(Stats.ITEM_USED.get(this));
        float f = 1f;
        float g = player.getYRot();
        float k = -Mth.sin(g * ((float) Math.PI / 180F));
        float m = Mth.cos(g * ((float) Math.PI / 180F));
        float horizLen = Mth.sqrt(k * k + m * m);
        float kNorm = k / horizLen;
        float mNorm = m / horizLen;
        Vec3 playerPos = player.position();
        AABB nearbyBox = new AABB(playerPos, playerPos).inflate(3.0, 1.5, 3.0);
        Vec3 dashFront = playerPos.add(kNorm * 2.5, 0, mNorm * 2.5);
        AABB collisionBox = new AABB(dashFront, dashFront).inflate(0.8, 1.0, 0.8);
        for (var entity : level.getEntities(player, nearbyBox)) {
            if (!(entity instanceof LivingEntity target))
                continue;
            if (collisionBox.intersects(target.getBoundingBox()))
                continue;
            Vec3 knockback = target.position().subtract(playerPos).multiply(1, 0, 1).normalize().scale(1.5);
            target.push(knockback.x, 0, knockback.z);
            if (level instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER,
                        target.getX(), target.getY() + 1, target.getZ(), 1, 0, 0, 0, 0);
            }
        }
        player.push(kNorm * f, 0.0, mNorm * f);
        player.startAutoSpinAttack(20, 8.0F, itemStack);
        if (player.onGround()) { player.move(MoverType.SELF, new Vec3(0.0, 1.2, 0.0)); }
        if (level instanceof ServerLevel serverLevel) {
            for (int i = 0; i < 20; i++) {
                double angle = level.random.nextDouble() * Math.PI * 2;
                double radius = 0.5 + level.random.nextDouble() * 0.5;
                double px = player.getX() + Math.cos(angle) * radius;
                double pz = player.getZ() + Math.sin(angle) * radius;
                double py = player.getY() + 1.0 + level.random.nextDouble() * 0.5;
                serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, px, py, pz, 1,
                        (level.random.nextDouble() - 0.5) * 0.2, (level.random.nextDouble() - 0.5) * 0.2,
                        (level.random.nextDouble() - 0.5) * 0.2, 0.05);
            }
            for (int ring = 0; ring < 3; ring++) {
                int count = 15 + ring * 5;
                for (int i = 0; i < count; i++) {
                    double angle = (i / (double) count) * Math.PI * 2;
                    double r = 1.0 + ring * 0.8;
                    double px = player.getX() + Math.cos(angle) * r;
                    double pz = player.getZ() + Math.sin(angle) * r;
                    double py = player.getY() + 1.0;
                    serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.PORTAL, px, py, pz, 1, 0, 0, 0, 0.1);
                }
            }
            for (int i = 0; i < 10; i++) {
                double offsetX = (level.random.nextDouble() - 0.5) * 0.5;
                double offsetZ = (level.random.nextDouble() - 0.5) * 0.5;
                serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT,
                        player.getX() + offsetX, player.getY() + 1.5, player.getZ() + offsetZ, 1, 0, 0, 0, 0.2);
            }
        }
        level.playSound(null, player, holder.value(), SoundSource.PLAYERS, 1.0F, 0.8F + level.random.nextFloat() * 0.4F);
        if (GameUtils.isPlayerAliveAndSurvival(player)) { applyCooldownToItem(player, itemStack); }
    }
    private void applyCooldownToItem(Player player, ItemStack stack) {
        var cooldowns = player.getCooldowns();
        if (!stack.isEmpty() && !cooldowns.isOnCooldown(stack.getItem())) { cooldowns.addCooldown(stack.getItem(), 20 * 30); }
    }
    @Override public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        Level world = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = world.getBlockState(pos);
        if (player.getCooldowns().isOnCooldown(FunnyItems.BOWEN_BADGE))
            return InteractionResult.PASS;
        if (state.getBlock() instanceof SmallDoorBlock) {
            player.getCooldowns().addCooldown(FunnyItems.BOWEN_BADGE, 20);
            BlockPos lowerPos = state.getValue(SmallDoorBlock.HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
            if (world.getBlockEntity(lowerPos) instanceof SmallDoorBlockEntity entity) {
                if (player.isShiftKeyDown()) {
                    entity.jam();
                    if (!player.isCreative()) {
                        if (SRE.REPLAY_MANAGER != null) {
                            SRE.REPLAY_MANAGER.recordItemUse(player.getUUID(), BuiltInRegistries.ITEM.getKey(this));
                        }
                    }
                    if (!world.isClientSide)
                        world.playSound(null, lowerPos.getX() + .5f, lowerPos.getY() + 1, lowerPos.getZ() + .5f,
                                TMMSounds.ITEM_LOCKPICK_DOOR, SoundSource.BLOCKS, 1f, 1f);
                    return InteractionResult.SUCCESS;
                }
            }
            return InteractionResult.PASS;
        } else { return InteractionResult.PASS; }
    }
}
