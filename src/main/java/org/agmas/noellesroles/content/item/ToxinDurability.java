// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
public final class ToxinDurability {
    public static final int MAX_DURABILITY = 3;
    private ToxinDurability() {
    }
    public static boolean isDurabilityToxin(@NotNull ItemStack stack) {
        return stack.is(ModItems.TOXIN) && stack.has(DataComponents.MAX_DAMAGE);
    }
    public static boolean isDepleted(@NotNull ItemStack stack) {
        return isDurabilityToxin(stack) && stack.getDamageValue() >= stack.getMaxDamage();
    }
    public static void applyFreshDurability(@NotNull ItemStack stack) {
        stack.set(DataComponents.MAX_DAMAGE, MAX_DURABILITY);
        stack.set(DataComponents.DAMAGE, 0);
    }
    public static boolean consumeOne(@NotNull ItemStack stack) {
        if (!isDurabilityToxin(stack)) { return false; }
        int next = Math.min(stack.getMaxDamage(), stack.getDamageValue() + 1);
        stack.setDamageValue(next);
        return next >= stack.getMaxDamage();
    }
    @Nullable
    public static ItemStack findDepletedToxin(@NotNull Player player) {
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && isDepleted(stack)) { return stack; }
        }
        return null;
    }
    public static boolean refreshDepletedToxins(@NotNull Player player) {
        var inventory = player.getInventory();
        ItemStack refreshed = null;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty() || !isDepleted(stack)) { continue; }
            if (refreshed == null) {
                applyFreshDurability(stack);
                refreshed = stack;
            } else { inventory.setItem(i, ItemStack.EMPTY); }
        }
        return refreshed != null;
    }
}
