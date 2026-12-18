// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.role.touhou;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.TouhouRole;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.OnShopRegister;
import io.wifi.starrailexpress.game.KillerKnifeShopEntry;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.game.roles.innocence.ayayaya.AyayayaPlayerComponent;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.touhou.roles.THRinnosukeRole;
import org.jetbrains.annotations.NotNull;
import java.awt.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
public class MountainRoles {
    public static final String NAMESPACE = "th_mount";
    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(NAMESPACE, path); }
    public static final ResourceLocation NITORI_ID = id("kawashiro_nitori");
    public static final ResourceLocation AYA_ID = id("ayayaya");
    public static final ResourceLocation HATATE_ID = id("hatate");
    private static final AtomicBoolean DYNAMIC_SHOPS_REGISTERED = new AtomicBoolean(false);
    private static volatile List<ShopEntry> ayaShop = List.of();
    public static List<ShopEntry> buildAyaShop() {
        return List.of(
                new ShopEntry(ModItems.DELIVERY_BOX.getDefaultInstance(), 100, ShopEntry.Type.TOOL),
                new ShopEntry(Items.BUNDLE.getDefaultInstance(), 150, ShopEntry.Type.TOOL),
                new ShopEntry(ModItems.NEWSPAPER.getDefaultInstance(), 50, ShopEntry.Type.TOOL),
                new KillerKnifeShopEntry(SREConfig.instance().knifePrice),
                new ShopEntry(TMMItems.REVOLVER.getDefaultInstance(),
                        (int) ((float) SREConfig.instance().revolverPrice * 1.005f), ShopEntry.Type.WEAPON),
                new ShopEntry(TMMItems.GRENADE.getDefaultInstance(),
                        SREConfig.instance().grenadePrice, ShopEntry.Type.WEAPON),
                new ShopEntry(ModItems.SHORT_SHOTGUN.getDefaultInstance(),
                        SREConfig.instance().shortShotgunPrice, ShopEntry.Type.WEAPON),
                new ShopEntry(TMMItems.PSYCHO_MODE.getDefaultInstance(),
                        SREConfig.instance().psychoModePrice, ShopEntry.Type.WEAPON) {
                    @Override public boolean canBuy(@NotNull Player player) {
                        if (player.getCooldowns().isOnCooldown(TMMItems.PSYCHO_MODE)) { return false; }
                        return super.canBuy(player);
                    }
                    @Override public boolean onBuy(@NotNull Player player) {
                        if (player.getCooldowns().isOnCooldown(TMMItems.PSYCHO_MODE)) { return false; }
                        return SREPlayerShopComponent.usePsychoMode(player);
                    }
                },
                new ShopEntry(TMMItems.FIRECRACKER.getDefaultInstance(),
                        SREConfig.instance().firecrackerPrice, ShopEntry.Type.TOOL),
                new ShopEntry(TMMItems.LOCKPICK.getDefaultInstance(),
                        SREConfig.instance().lockpickPrice, ShopEntry.Type.TOOL),
                new ShopEntry(TMMItems.CROWBAR.getDefaultInstance(),
                        SREConfig.instance().crowbarPrice, ShopEntry.Type.TOOL),
                new ShopEntry(TMMItems.BODY_BAG.getDefaultInstance(),
                        SREConfig.instance().bodyBagPrice, ShopEntry.Type.TOOL),
                new ShopEntry(TMMItems.BLACKOUT.getDefaultInstance(),
                        SREConfig.instance().blackoutPrice, ShopEntry.Type.TOOL) {
                    @Override public boolean onBuy(@NotNull Player player) { return SREPlayerShopComponent.useBlackout(player); }
                },
                new ShopEntry(new ItemStack(TMMItems.NOTE, 4), SREConfig.instance().notePrice, ShopEntry.Type.TOOL)
        );
    }
    public static void registerDynamicShops() {
        if (!DYNAMIC_SHOPS_REGISTERED.compareAndSet(false, true)) { return; }
        OnShopRegister.EVENT.register(() -> {
            List<ShopEntry> refreshed = buildAyaShop();
            ayaShop = refreshed;
            ShopContent.customEntries.put(AYA_ID, refreshed);
        });
    }
    public static SRERole NITORI = TMMRoles.registerBuiltin(new THRinnosukeRole(NITORI_ID, new Color(162, 221, 233).getRGB(), false,
            false, SRERole.MoodType.REAL, Integer.MAX_VALUE, true) {
        private static final List<ShopEntry> NITORI_SHOP = List.of(
                new ShopEntry(ModItems.DEALER_PACKAGE.getDefaultInstance(), 100, ShopEntry.Type.TOOL));
        @Override public List<ShopEntry> getShopEntries() { return NITORI_SHOP; }
    }, "th_mountain").setNeutrals(true).setDefaultEnableNeededPlayerCount(12).setDefaultEnableChance(100)
            .setCanUseInstinctAndNightVision(false).setCanPickUpRevolver(false);
    public static SRERole AYA = TMMRoles.registerBuiltin(new TouhouRole(AYA_ID, new Color(26, 42, 58).getRGB(), false, true,
            SRERole.MoodType.FAKE, Integer.MAX_VALUE, true) {
        @Override public List<ItemStack> getDefaultItems() { return List.of(); }
        @Override public List<ShopEntry> getShopEntries() {
            if (ayaShop.isEmpty()) { ayaShop = buildAyaShop(); }
            return ayaShop;
        }
        @Override public InteractionResult onDropItem(Player player, ItemStack item) { return InteractionResult.PASS; }
    }.setHiddenForRoleRotation(true).setComponentKey(AyayayaPlayerComponent.KEY), "th_mountain");
    public static SRERole HATATE = TMMRoles.registerBuiltin(new TouhouRole(HATATE_ID, new Color(123, 63, 158).getRGB(), true, false,
            SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    ) {
        private static final List<ShopEntry> HATATE_SHOP = List.of(
                new ShopEntry(ModItems.DELIVERY_BOX.getDefaultInstance(), 100, ShopEntry.Type.TOOL),
                new ShopEntry(Items.BUNDLE.getDefaultInstance(), 150, ShopEntry.Type.TOOL),
                new ShopEntry(ModItems.NEWSPAPER.getDefaultInstance(), 50, ShopEntry.Type.TOOL)
        );
        @Override public List<ItemStack> getDefaultItems() { return List.of(); }
        @Override public List<ShopEntry> getShopEntries() { return HATATE_SHOP; }
        @Override public InteractionResult onDropItem(Player player, ItemStack item) { return InteractionResult.PASS; }
    }.setHiddenForRoleRotation(true).setComponentKey(AyayayaPlayerComponent.KEY), "th_mountain");
    public static void init() { }
}
