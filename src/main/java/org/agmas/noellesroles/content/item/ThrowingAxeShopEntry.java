// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.cca.DynamicShopComponent;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.NotNull;
public class ThrowingAxeShopEntry extends ShopEntry {
    public static final int DISCOUNT_PERCENT = 70;
    public ThrowingAxeShopEntry() {
        super(ModItems.THROWING_AXE.getDefaultInstance(), SREConfig.instance().knifePrice, ShopEntry.Type.WEAPON);
    }
    @Override public boolean onBuy(@NotNull Player player) {
        boolean success = super.onBuy(player);
        if (success) { applyRepurchaseDiscount(player); }
        return success;
    }
    private void applyRepurchaseDiscount(@NotNull Player player) {
        DynamicShopComponent dynamicShop = DynamicShopComponent.KEY.get(player);
        ResourceLocation axeId = BuiltInRegistries.ITEM.getKey(this.stack().getItem());
        if (dynamicShop.getPurchaseCount(axeId) == 0) { dynamicShop.setPercentDiscount(axeId, DISCOUNT_PERCENT); }
        dynamicShop.recordPurchase(axeId);
    }
}
