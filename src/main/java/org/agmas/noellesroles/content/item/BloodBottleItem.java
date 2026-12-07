// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import net.minecraft.ChatFormatting;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModParticles;
import org.jetbrains.annotations.NotNull;
import java.util.List;
public class BloodBottleItem extends Item {
    private static final int BLOOD_PARTICLE_COUNT = 12;
    private static final double BLOOD_RADIUS = 1.0;
    public BloodBottleItem(Properties properties) { super(properties); }
    @Override public void appendHoverText(@NotNull ItemStack stack, @NotNull TooltipContext context,
            @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
        tooltip.add(Component.translatable("item.noellesroles.blood_bottle.tooltip").withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
    @Override
    public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level level, @NotNull Player player, @NotNull InteractionHand usedHand) {
        ItemStack itemStack = player.getItemInHand(usedHand);
        if (!level.isClientSide) {
            ServerLevel serverLevel = (ServerLevel) level;
            spawnBloodParticles(serverLevel, player.position());
            serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.GRASS_FALL, SoundSource.PLAYERS, 0.5f, 1.0f);
        }
        itemStack.shrink(1);
        return InteractionResultHolder.sidedSuccess(itemStack, level.isClientSide);
    }
    private void spawnBloodParticles(ServerLevel level, Vec3 pos) {
        for (int i = 0; i < BLOOD_PARTICLE_COUNT; i++) {
            double offsetX = (level.random.nextDouble() - 0.5) * BLOOD_RADIUS * 2;
            double offsetY = level.random.nextDouble() * 2;
            double offsetZ = (level.random.nextDouble() - 0.5) * BLOOD_RADIUS * 2;
            double velX = (level.random.nextDouble() - 0.5) * 0.2;
            double velY = level.random.nextDouble() * 0.3;
            double velZ = (level.random.nextDouble() - 0.5) * 0.2;
            level.sendParticles(ModParticles.BLOOD_PARTICLE, pos.x + offsetX, pos.y + offsetY, pos.z + offsetZ, 1, velX, velY, velZ,
                    0.5);
        }
    }
}
