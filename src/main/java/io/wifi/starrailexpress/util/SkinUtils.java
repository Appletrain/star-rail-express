// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;
import io.wifi.starrailexpress.content.item.SkinableItem;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
public class SkinUtils {
    public static void setItemSkin(Player player, ItemStack itemStack, String skinName) {
        if (itemStack.getItem() instanceof SkinableItem) itemStack.set(SREDataComponentTypes.SKIN, skinName);
    }
    public static boolean isItemSkinnable(ItemStack itemStack) { return itemStack.getItem() instanceof SkinableItem; }
    public static String getPlayerSkinStats(Player player) { return "Equipped: 0, Unlocked: 0"; }
    public static void resetPlayerSkins(Player player) {}
    public static ResourceLocation getItemTypeResourceLocation(Item item) { return BuiltInRegistries.ITEM.getKey(item); }
    public static ResourceLocation getItemTypeResourceLocation(ItemStack itemStack) { return BuiltInRegistries.ITEM.getKey(itemStack.getItem()); }
    public static String getItemTypeName(ItemStack itemStack) { return BuiltInRegistries.ITEM.getKey(itemStack.getItem()).getPath().toLowerCase(); }
}
