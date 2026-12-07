// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.PlayerStaminaGetter;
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
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.init.ModEffects;
import org.jetbrains.annotations.NotNull;
import java.util.List;
public class ShilijiaItem extends Item {
    public static final float STAMINA_RESTORE_RATIO = 0.5f;
    public ShilijiaItem(Properties properties) { super(properties); }
    @Override public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level world, @NotNull Player user,
            @NotNull InteractionHand hand) {
        ItemStack itemStack = user.getItemInHand(hand);
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(world);
        if (!gameWorld.isRunning()) { return InteractionResultHolder.pass(itemStack); }
        if (!GameUtils.isPlayerAliveAndSurvival(user)) { return InteractionResultHolder.pass(itemStack); }
        user.startUsingItem(hand);
        return InteractionResultHolder.consume(itemStack);
    }
    @Override public @NotNull ItemStack finishUsingItem(@NotNull ItemStack stack, @NotNull Level world,
            @NotNull LivingEntity user) {
        if (user instanceof Player player) {
            restoreStamina(world, player);
            if (!world.isClientSide()) {
                world.playSound(null, player.blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 0.5F, 1.0F);
            }
            stack.shrink(1);
        }
        return stack;
    }
    private static void restoreStamina(@NotNull Level world, @NotNull Player player) {
        if (!(player instanceof PlayerStaminaGetter stamina)) { return; }
        if (ModEffects.hasInfiniteStamina(player)) { return; }
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(world);
        float max = -1f;
        if (gameComponent != null && gameComponent.isRunning()) {
            SRERole role = gameComponent.getRole(player);
            if (role != null) {
                int maxSprintTime = role.getMaxSprintTime(player);
                if (maxSprintTime >= 0 && maxSprintTime != Integer.MAX_VALUE) {
                    max = maxSprintTime * ModEffects.getStaminaCapacityMultiplier(player);
                }
            }
        }
        if (max > 0f) {
            float current = stamina.starrailexpress$getStamina();
            if (current < 0) { current = max; }
            current = Math.min(current, max);
            float restored = max * STAMINA_RESTORE_RATIO;
            stamina.starrailexpress$setStamina(Math.min(max, current + restored));
        }
    }
    @Override public void appendHoverText(@NotNull ItemStack stack, TooltipContext context,
            @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
        tooltip.add(Component.translatable("item.noellesroles.shilijia.tooltip").withStyle(ChatFormatting.GRAY));
    }
    @Override public @NotNull UseAnim getUseAnimation(@NotNull ItemStack stack) { return UseAnim.EAT; }
    @Override public int getUseDuration(@NotNull ItemStack stack, @NotNull LivingEntity user) { return 32; }
}
