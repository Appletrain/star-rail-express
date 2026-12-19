package io.wifi.starrailexpress.api.registry;

import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import java.util.*;

/** Project an immutable menu over the live callbacks, retaining custom purchases and stack metadata. */
public final class RoleShops {
    private RoleShops() {}

    public static List<ShopEntry> project(ResourceLocation id, List<ShopEntry> original) {
        var rule = RolePacks.components(id).get(RoleComponents.SHOP);
        if (rule == null) return RolePacks.loaded() ? List.of() : original;
        List<ShopEntry> result = new ArrayList<>();
        List<ShopEntry> remaining = original == null ? new ArrayList<>() : new ArrayList<>(original);
        for (var row : rule.entries()) {
            var item = BuiltInRegistries.ITEM.get(row.item());
            ShopEntry found = null;
            for (var it = remaining.iterator(); it.hasNext();) {
                var candidate = it.next();
                if (candidate.stack().is(item)) {
                    found = candidate;
                    it.remove();
                    break;
                }
            }
            if (found == null) result.add(new ShopEntry(new ItemStack(item), row.cost(), ShopEntry.Type.TOOL));
            else if (found.price() == row.cost()) result.add(found);
            else result.add(reprice(found, row.cost()));
        }
        return List.copyOf(result);
    }

    private static ShopEntry reprice(ShopEntry original, int cost) {
        return new ShopEntry(original.stack(), cost, original.type(), original.currency(), original.weight()) {
            @Override public boolean canDisplay(Player p) { return original.canDisplay(p); }
            @Override public boolean canBuy(Player p) {
                original.setFailedMessage(null);
                boolean allowed = original.canBuy(p);
                setFailedMessage(original.getFailedMessage());
                return allowed;
            }
            @Override public boolean onBuy(Player p) { return original.onBuy(p); }
            @Override public boolean grantStack(Player p, ItemStack stack) { return original.grantStack(p, stack); }
            @Override public boolean isSafeTime(Player p) { return original.isSafeTime(p); }
            @Override public int getPurchaseCooldownTicks() { return original.getPurchaseCooldownTicks(); }
            @Override public boolean usesItemCooldownAsShopCooldown() { return original.usesItemCooldownAsShopCooldown(); }
        };
    }
}
