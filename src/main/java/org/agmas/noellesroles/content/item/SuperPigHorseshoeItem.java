// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.entity.SuperPigHorseEntity;
import org.agmas.noellesroles.init.ModEntities;
import java.util.List;
public class SuperPigHorseshoeItem extends Item {
    private static final int SPAWN_HEIGHT = 25;
    private static final int COOLDOWN_TICKS = 30 * 20;
    private static final double TARGET_RANGE = 16.0;
    public SuperPigHorseshoeItem(Properties properties) { super(properties); }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) { return InteractionResultHolder.success(stack); }
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.scale(TARGET_RANGE)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        BlockPos base;
        if (hit.getType() == HitResult.Type.MISS) {
            base = BlockPos.containing(player.position().add(look.x * 2, 0, look.z * 2));
        } else { base = hit.getBlockPos().relative(hit.getDirection()); }
        int clearance = 0;
        while (clearance < SPAWN_HEIGHT) {
            BlockPos probe = base.above(clearance + 1);
            if (!level.getBlockState(probe).getCollisionShape(level, probe).isEmpty()) { break; }
            clearance++;
        }
        int dropHeight = Math.max(0, clearance - 2);
        SuperPigHorseEntity horse = new SuperPigHorseEntity(ModEntities.SUPER_PIG_HORSE, level);
        horse.setPos(base.getX() + 0.5, base.getY() + dropHeight, base.getZ() + 0.5);
        horse.setYRot(player.getYRot());
        if (!level.addFreshEntity(horse)) { return InteractionResultHolder.fail(stack); }
        level.playSound(null, player.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.2F, 0.9F);
        ((ServerLevel) level).sendParticles(ParticleTypes.FLASH,
                base.getX() + 0.5, base.getY() + dropHeight + 1.0, base.getZ() + 0.5, 1, 0, 0, 0, 0);
        if (!player.isCreative()) { stack.shrink(1); }
        player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        return InteractionResultHolder.consume(stack);
    }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.noellesroles.super_pig_horseshoe.tooltip").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.noellesroles.super_pig_horseshoe.tooltip2").withStyle(ChatFormatting.YELLOW));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
