// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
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
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
public class LeonRedHerbItem extends Item {
    private static final int USE_DURATION = 30;
    public LeonRedHerbItem(Properties properties) { super(properties); }
    @Override public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level world, @NotNull Player user,
            @NotNull InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(world);
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(user, ModRoles.LEON)
                || !GameUtils.isPlayerAliveAndSurvival(user)) { return InteractionResultHolder.pass(stack); }
        if (!world.isClientSide && SREArmorPlayerComponent.KEY.get(user).getArmor() > 0) {
            user.displayClientMessage(Component.translatable("message.noellesroles.leon.shield_exists")
                            .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }
        user.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }
    @Override public @NotNull UseAnim getUseAnimation(@NotNull ItemStack stack) { return UseAnim.BOW; }
    @Override public int getUseDuration(@NotNull ItemStack stack, @NotNull LivingEntity user) { return USE_DURATION; }
    @Override public @NotNull ItemStack finishUsingItem(@NotNull ItemStack stack, @NotNull Level world,
            @NotNull LivingEntity user) {
        if (user instanceof Player player && !world.isClientSide) {
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(world);
            if (gameWorld != null && gameWorld.isRunning() && gameWorld.isRole(player, ModRoles.LEON)
                    && GameUtils.isPlayerAliveAndSurvival(player) && SREArmorPlayerComponent.KEY.get(player).getArmor() <= 0) {
                SREArmorPlayerComponent.KEY.get(player).giveArmor();
                world.playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_IRON.value(),
                        SoundSource.PLAYERS, 0.9f, 1.0f);
                player.displayClientMessage(Component.translatable("message.noellesroles.leon.shield_gained")
                                .withStyle(ChatFormatting.RED), true);
                stack.shrink(1);
            }
        }
        return stack;
    }
}
