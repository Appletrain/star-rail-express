package io.wifi.starrailexpress.contract.client;

import net.minecraft.world.entity.player.Player;

import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/** Presentation-only filters shared by the HUD, inventory and ticket shop. */
public final class BalanceDisplayMaskApi {
    private static final CopyOnWriteArrayList<Predicate<Player>> MASKS = new CopyOnWriteArrayList<>();

    private static volatile java.util.function.LongFunction<String> debtFormatter = Long::toString;

    /** The formatter receives a signed value after masking. */
    public static void registerDebtFormatter(java.util.function.LongFunction<String> formatter) {
        debtFormatter = Objects.requireNonNull(formatter);
    }

    public static String formatDebt(long value) {
        return debtFormatter.apply(value);
    }

    private BalanceDisplayMaskApi() {}

    public static void registerMask(Predicate<Player> mask) {
        MASKS.addIfAbsent(Objects.requireNonNull(mask));
    }

    public static boolean isMasked(Player player) {
        for (var mask : MASKS) {
            if (mask.test(player)) return true;
        }
        return false;
    }
}
