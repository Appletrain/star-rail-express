package io.wifi.starrailexpress.api.registry;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Inventory and actor constraints shared by item ownership, effects, and active role behaviors.
 * Mutating hooks return true when they handled the operation. Vanilla remains the fallback.
 */
public interface InventoryRules {
    /** Also guard this item when the actor has no matching custom_slot_handler, e.g. after a role swap. */
    default boolean protectsItem(ItemStack stack) { return false; }
    default int capacity(Player player, ItemStack stack) { return stack.getCount(); }
    default boolean handleBundle(ItemStack pouch, ItemStack candidate, Slot slot, Player player,
                                 @org.jetbrains.annotations.Nullable SlotAccess cursor) { return false; }
    default boolean tooltip(ItemStack stack, List<Component> lines) { return false; }
    default int barWidth(ItemStack stack, int width) { return width; }
    default float fullness(ItemStack stack, float value) { return value; }
    default boolean beforeClick(AbstractContainerMenu menu, Player player, int slot, int button, ClickType type) { return false; }
    /** Reconcile bound items after any menu changes, including transfers by other roles. */
    default void afterClick(ServerPlayer player) {}
    default boolean blockDrop(ServerPlayer player, ItemStack stack, boolean selected, boolean randomly, boolean retain) { return false; }
}
