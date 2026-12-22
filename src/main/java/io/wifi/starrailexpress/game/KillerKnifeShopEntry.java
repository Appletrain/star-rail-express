// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;
import io.wifi.starrailexpress.cca.DynamicShopComponent;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
public class KillerKnifeShopEntry extends ShopEntry {
    public int discount = 50;
    public KillerKnifeShopEntry(int price) { this(TMMItems.KNIFE.getDefaultInstance(), price); }
    public KillerKnifeShopEntry(ItemStack stack, int price) { this(stack, price, 50); }
    public KillerKnifeShopEntry(ItemStack stack, int price, int discount) {
        super(stack, price, ShopEntry.Type.WEAPON);
        this.discount = discount;
    }
    @Override public boolean onBuy(@NotNull Player player) {
        boolean murder = KillerKnifeDurability.isMurderMode(player.level());
        boolean durabilityMode = KillerKnifeDurability.isDurabilityModeEnabled(player.level());
        boolean success;
        if (stack().is(TMMItems.KNIFE) && durabilityMode) {
            if (KillerKnifeDurability.refreshDepletedKnives(player)) {
                success = true;
            } else {
                ItemStack fresh = this.stack().copy();
                KillerKnifeDurability.applyFreshDurability(fresh);
                success = RoleUtils.insertStackInFreeSlot(player, fresh);
            }
        } else { success = super.onBuy(player); }
        if (success && murder) { applyFirstPurchaseDiscount(player); }
        if (success && player.level() instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            io.wifi.starrailexpress.api.RoleVisibilityService.get(serverLevel).markInstinctDirty();
        }
        return success;
    }
    private void applyFirstPurchaseDiscount(@NotNull Player player) {
        if (this.stack().is(TMMItems.KNIFE) && !KillerKnifeDurability.isDurabilityModeEnabled(player.level())) { return; }
        DynamicShopComponent dynamicShop = DynamicShopComponent.KEY.get(player);
        ResourceLocation knifeId = BuiltInRegistries.ITEM.getKey(this.stack().getItem());
        if (dynamicShop.getPurchaseCount(knifeId) == 0) { dynamicShop.setPercentDiscount(knifeId, discount); }
        dynamicShop.recordPurchase(knifeId);
    }
}
