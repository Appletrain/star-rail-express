// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;

import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.entity.player.Player;

import io.wifi.starrailexpress.contract.client.BalanceDisplayMaskApi;
import java.util.OptionalInt;
import java.util.function.Predicate;

/** Client presentation only. Purchases and ability checks must use the actual currency balance. */
@Environment(EnvType.CLIENT)
public final class CoinDisplayApi {
    private CoinDisplayApi() {}

    /** Register once at client initialization. Rules must query live state without retaining a player. */
    public static void registerMask(Predicate<Player> mask) {
        BalanceDisplayMaskApi.registerMask(mask);
    }

    public static boolean isMasked(Player player) {
        return BalanceDisplayMaskApi.isMasked(player);
    }

    /** Empty distinguishes a hidden wallet from a visible zero, including during digit animation. */
    public static OptionalInt getDisplayedBalance(Player player) {
        if (isMasked(player)) return OptionalInt.empty();
        var shop = SREPlayerShopComponent.KEY.getNullable(player);
        return shop == null ? OptionalInt.empty() : OptionalInt.of(shop.balance);
    }
}
