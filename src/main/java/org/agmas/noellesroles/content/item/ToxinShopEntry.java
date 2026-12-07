// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.cca.DynamicShopComponent;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.NotNull;
public class ToxinShopEntry extends ShopEntry {
    public ToxinShopEntry(int price) { super(ModItems.TOXIN.getDefaultInstance(), price, ShopEntry.Type.POISON); }
    @Override public boolean onBuy(@NotNull Player player) {
        boolean success;
        if (ToxinDurability.refreshDepletedToxins(player)) {
            success = true;
        } else { success = super.onBuy(player); }
        if (success) { applyFirstPurchaseDiscount(player); }
        return success;
    }
    private void applyFirstPurchaseDiscount(@NotNull Player player) {
        DynamicShopComponent dynamicShop = DynamicShopComponent.KEY.get(player);
        ResourceLocation toxinId = BuiltInRegistries.ITEM.getKey(this.stack().getItem());
        if (dynamicShop.getPurchaseCount(toxinId) == 0) { dynamicShop.setPercentDiscount(toxinId, 50); }
        dynamicShop.recordPurchase(toxinId);
    }
}
