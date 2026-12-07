// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item.charge_item;
import io.wifi.starrailexpress.api.ChargeableItem;
import io.wifi.starrailexpress.client.StaminaRenderer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import java.awt.*;
public class BowenBadgeChargeItem implements ChargeableItem {
    @Override public int getMaxChargeTime(ItemStack itemStack, Player player) { return 2 * 20; }
    @Override public boolean hasSpecialVisualEffects(ItemStack stack, Player player) { return true; }
    @Override public float getMaxStamina(ItemStack stack, Player player) { return 2 * 20; }
    @Environment(EnvType.CLIENT)
    @Override public void onFullyCharged(ItemStack stack, Player player) {
        StaminaRenderer.triggerScreenEdgeEffect(Color.YELLOW.getRGB(), 300L, 0.5f);
    }
    @Override public float getChargePercentage(ItemStack stack, Player player, int ticksUsingItem) {
        return Math.min((float) ticksUsingItem / getMaxChargeTime(stack, player), 1f);
    }
}
