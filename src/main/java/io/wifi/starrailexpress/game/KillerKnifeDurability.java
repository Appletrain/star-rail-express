// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.api.RoundRules;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
public final class KillerKnifeDurability {
    public static final int MAX_DURABILITY = 3;
    private KillerKnifeDurability() {
    }
    public static boolean isMurderMode(@NotNull Level level) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        return game != null && game.getGameMode() instanceof SREMurderGameMode;
    }
    public static boolean isDurabilityModeEnabled(@NotNull Level level) {
        return RoundRules.active().knifeDurability(SREConfig.instance().knifeDurabilityMode) && isMurderMode(level);
    }
    public static boolean isMarkedKnife(@NotNull ItemStack stack) {
        return stack.is(TMMItems.KNIFE) && stack.has(DataComponents.MAX_DAMAGE);
    }
    public static boolean isDepleted(@NotNull ItemStack stack) {
        return isMarkedKnife(stack) && stack.getDamageValue() >= stack.getMaxDamage();
    }
    public static void applyFreshDurability(@NotNull ItemStack stack) {
        stack.set(DataComponents.MAX_DAMAGE, MAX_DURABILITY);
        stack.set(DataComponents.DAMAGE, 0);
        RoundRules.active().prepareKnife(stack);
    }
    public static boolean consumeOne(@NotNull ItemStack stack, ServerPlayer player) {
        if (!isMarkedKnife(stack)) { return false; }
        int next = Math.min(stack.getMaxDamage(), stack.getDamageValue() + 1);
        if (SREConfig.instance().knifeBrokenWhenNotAvailable) {
            stack.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        } else { stack.setDamageValue(next); }
        return next >= stack.getMaxDamage();
    }
    @Nullable
    public static ItemStack findDepletedKnife(@NotNull Player player) {
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && isDepleted(stack)) { return stack; }
        }
        return null;
    }
    public static boolean refreshDepletedKnives(@NotNull Player player) {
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
