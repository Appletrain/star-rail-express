// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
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
import org.jetbrains.annotations.NotNull;
public class MintCandiesItem extends Item {
    public static final float SANITY_RESTORE_AMOUNT = 0.5f;
    public MintCandiesItem(Properties properties) { super(properties); }
    @Override
    public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level world, @NotNull Player user, @NotNull InteractionHand hand) {
        ItemStack itemStack = user.getItemInHand(hand);
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(world);
        if (!gameWorld.isRunning()) { return InteractionResultHolder.pass(itemStack); }
        if (!GameUtils.isPlayerAliveAndSurvival(user)) { return InteractionResultHolder.pass(itemStack); }
        user.startUsingItem(hand);
        return InteractionResultHolder.consume(itemStack);
    }
    @Override
    public @NotNull ItemStack finishUsingItem(@NotNull ItemStack stack, @NotNull Level world, @NotNull LivingEntity user) {
        if (user instanceof Player player) {
            if (!world.isClientSide()) {
                SREPlayerMoodComponent moodComponent = SREPlayerMoodComponent.KEY.get(player);
                float currentMood = moodComponent.getMood();
                float newMood = Math.min(1.0f, currentMood + SANITY_RESTORE_AMOUNT);
                moodComponent.setMood(newMood);
                moodComponent.sync();
                final var playerShopComponent = SREPlayerShopComponent.KEY.get(player);
                playerShopComponent.replaceBalance(playerShopComponent.balance +15, LedgerCategory.MODIFIER_EFFECT);
                world.playSound(null, player.blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 0.5F, 1.0F);
            }
            stack.shrink(1);
        }
        return stack;
    }
    @Override public @NotNull UseAnim getUseAnimation(@NotNull ItemStack stack) { return UseAnim.EAT; }
    @Override public int getUseDuration(@NotNull ItemStack stack, @NotNull LivingEntity user) { return 32; }
}
