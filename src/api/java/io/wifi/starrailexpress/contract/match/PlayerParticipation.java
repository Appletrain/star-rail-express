package io.wifi.starrailexpress.contract.match;

import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/** Applies the round's survival rules, including resting and split-personality players. */
public final class PlayerParticipation {
    private static volatile Predicate<Player> active;

    private PlayerParticipation() {}

    public static synchronized void install(Predicate<Player> rule) {
        if (active != null) throw new IllegalStateException("Player rules already installed");
        active = Objects.requireNonNull(rule);
    }

    /** Before initialization there is no active round. */
    public static boolean isActive(@Nullable Player player) {
        var rule = active;
        return player != null && rule != null && rule.test(player);
    }
}
