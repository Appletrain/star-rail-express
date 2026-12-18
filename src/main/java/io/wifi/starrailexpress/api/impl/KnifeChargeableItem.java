// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.impl;
import io.wifi.starrailexpress.contract.combat.ItemCooldownModifierApi;
import java.awt.Color;
import io.wifi.starrailexpress.api.ChargeableItem;
import io.wifi.starrailexpress.client.StaminaRenderer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.init.ModEffects;
public class KnifeChargeableItem implements ChargeableItem {
    @Override public int getMaxChargeTime(ItemStack stack, Player player) {
        int base = player.hasEffect(ModEffects.TWO_DIMENSIONAL_CAMERA) ? 4 : 8;
        return ItemCooldownModifierApi.MODIFY_CHARGE_DURATION.invoker().ticks(player, stack.getItem(), base);
    }
    @Override public float getChargePercentage(ItemStack stack, Player player, int ticksUsingItem) {
        return Math.min((float) ticksUsingItem / getMaxChargeTime(stack, player), 1f);
    }
    @Override public float getMaxStamina(ItemStack stack, Player player) { return getMaxChargeTime(stack, player); }
    @Override public boolean hasSpecialVisualEffects(ItemStack stack, Player player) { return true; }
    @Override public void onFullyCharged(ItemStack stack, Player player) {
        StaminaRenderer.triggerScreenEdgeEffect(Color.WHITE.getRGB(), 300L, 0.5f);
    }
}
