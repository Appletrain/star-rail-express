// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.util;
import io.wifi.starrailexpress.game.GameConstants;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
public class DeathReasonHelper {
    private static Boolean fakeRoleEnabled = null;
    public static boolean isFakeRoleEnabled() {
        if (fakeRoleEnabled == null) {
            try {
                if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("kinswathe")) {
                    fakeRoleEnabled = true;
                } else { fakeRoleEnabled = false; }
            } catch (Exception e) { fakeRoleEnabled = false; }
        }
        return fakeRoleEnabled;
    }
    public static ItemStack[] getAvailableDeathReasons() {
        return new ItemStack[] {
            new ItemStack(Items.IRON_SWORD), new ItemStack(Items.BOW), new ItemStack(Items.TNT), new ItemStack(Items.BLAZE_ROD),
            new ItemStack(Items.POTION), new ItemStack(Items.OMINOUS_BOTTLE),
        };
    }
    public static String getDeathReasonId(ItemStack stack) {
        if (stack.is(Items.IRON_SWORD)) return GameConstants.DeathReasons.KNIFE.toString();
        if (stack.is(Items.BOW)) return GameConstants.DeathReasons.GUN_SHOT.toString();
        if (stack.is(Items.TNT)) return GameConstants.DeathReasons.GRENADE.toString();
        if (stack.is(Items.BLAZE_ROD)) return GameConstants.DeathReasons.BAT.toString();
        if (stack.is(Items.POTION)) return GameConstants.DeathReasons.POISON.toString();
        if (stack.is(Items.OMINOUS_BOTTLE)) return GameConstants.DeathReasons.VOODOO.toString();
        return GameConstants.DeathReasons.GENERIC.toString();
    }
}
