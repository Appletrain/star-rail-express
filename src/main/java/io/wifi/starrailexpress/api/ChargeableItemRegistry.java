// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import java.util.HashMap;
import java.util.Map;
public class ChargeableItemRegistry {
    private static final Map<Item, ChargeableItem> CHARGEABLE_ITEMS = new HashMap<>();
    public static void register(Item item, ChargeableItem chargeableItem) { CHARGEABLE_ITEMS.put(item, chargeableItem); }
    public static boolean isChargeable(Item item) {
        return CHARGEABLE_ITEMS.containsKey(item) || item instanceof ChargeableItem;
    }
    public static ChargeableItem getChargeable(Item item) {
        if (item instanceof ChargeableItem t)
            return t;
        return CHARGEABLE_ITEMS.get(item);
    }
    public static boolean isChargeableStack(ItemStack stack) {
        return stack != null && !stack.isEmpty() && isChargeable(stack.getItem());
    }
    public static ChargeInfo getChargeInfo(ItemStack stack, Player player) {
        if (!isChargeableStack(stack)) { return null; }
        ChargeableItem chargeable = getChargeable(stack.getItem());
        if (chargeable == null) { return null; }
        int maxChargeTime = chargeable.getMaxChargeTime(stack, player);
        int ticksUsingItem = player.getTicksUsingItem();
        float chargePercentage = chargeable.getChargePercentage(stack, player, ticksUsingItem);
        return new ChargeInfo(maxChargeTime, ticksUsingItem, chargePercentage, chargeable.getMaxStamina(stack, player),
                chargeable.hasSpecialVisualEffects(stack, player));
    }
    public static boolean hasSpecialVisualEffects(ItemStack stack, Player player) {
        if (!isChargeableStack(stack)) { return false; }
        ChargeableItem chargeable = getChargeable(stack.getItem());
        if (chargeable == null) { return false; }
        return chargeable.hasSpecialVisualEffects(stack, player);
    }
    public static void onFullyCharged(ItemStack stack, Player player) {
        if (!isChargeableStack(stack)) { return; }
        ChargeableItem chargeable = getChargeable(stack.getItem());
        if (chargeable != null) { chargeable.onFullyCharged(stack, player); }
    }
    public static class ChargeInfo {
        public final int maxChargeTime;
        public final int currentTicksUsing;
        public final float chargePercentage;
        public final float maxStamina;
        public final boolean hasSpecialVisualEffects;
        public ChargeInfo(int maxChargeTime, int currentTicksUsing, float chargePercentage,
                float maxStamina, boolean hasSpecialVisualEffects) {
            this.maxChargeTime = maxChargeTime;
            this.currentTicksUsing = currentTicksUsing;
            this.chargePercentage = chargePercentage;
            this.maxStamina = maxStamina;
            this.hasSpecialVisualEffects = hasSpecialVisualEffects;
        }
    }
}
