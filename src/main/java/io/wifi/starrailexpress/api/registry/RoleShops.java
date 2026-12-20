package io.wifi.starrailexpress.api.registry;

import io.wifi.starrailexpress.util.ShopEntry;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.RoleCatalog;
import io.wifi.starrailexpress.game.ShopContent;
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
        return project(rule, RolePacks.packagedShop(id), original);
    }

    static void validate(ResourceLocation roleId, SRERole role, RoleComponents.Shop rule) {
        if (rule == null || rule.entries().isEmpty()) return;
        var base = ShopContent.sourceEntries(roleId, role);
        bindings(rule, RolePacks.packagedShop(roleId), RoleCatalog.active().resolvedShop(roleId, base));
    }

    private static List<OfferBindings.Binding> bindings(RoleComponents.Shop rule, RoleComponents.Shop packaged,
                                                        List<ShopEntry> original) {
        List<OfferBindings.Source> callbacks = new ArrayList<>();
        if (original != null) for (var source : original) {
            callbacks.add(new OfferBindings.Source(BuiltInRegistries.ITEM.getKey(source.stack().getItem()),
                    source.price(), source.offerId()));
        }
        return OfferBindings.bind(rule.entries(), packaged == null ? List.of() : packaged.entries(), callbacks);
    }

    static List<ShopEntry> project(RoleComponents.Shop rule, RoleComponents.Shop packaged, List<ShopEntry> original) {
        var bindings = bindings(rule, packaged, original);
        List<ShopEntry> result = new ArrayList<>();
        for (int i = 0; i < bindings.size(); i++) {
            var binding = bindings.get(i);
            var row = rule.entries().get(i);
            if (binding.source() < 0) {
                result.add(new ShopEntry(binding.id(), new ItemStack(BuiltInRegistries.ITEM.get(row.item())),
                        row.cost(), ShopEntry.Type.TOOL));
            } else {
                var source = original.get(binding.source());
                result.add(source.price() == row.cost() && binding.id().equals(source.offerId())
                        ? source : bind(source, binding.id(), row.cost()));
            }
        }
        return List.copyOf(result);
    }

    private static ShopEntry bind(ShopEntry original, String id, int cost) {
        return new ShopEntry(id, original.stack(), cost, original.type(), original.currency(), original.weight()) {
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
