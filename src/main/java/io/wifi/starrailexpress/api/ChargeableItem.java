// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
public interface ChargeableItem {
    default int getMaxChargeTime(ItemStack stack, Player player) {
        int t = stack.getItem().getUseDuration(stack, player);
        if (t > 0) { return t; }
        return 0;
    }
    default float getChargePercentage(ItemStack stack, Player player, int ticksUsingItem) {
        return (float) ticksUsingItem / (float) getMaxChargeTime(stack, player);
    }
    default void onFullyCharged(ItemStack stack, Player player) {
    }
    default float getMaxStamina(ItemStack stack, Player player) { return (float) getMaxChargeTime(stack, player); }
    default boolean hasSpecialVisualEffects(ItemStack stack, Player player) { return false; }
}
