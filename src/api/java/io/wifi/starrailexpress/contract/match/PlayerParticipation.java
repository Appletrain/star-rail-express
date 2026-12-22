package io.wifi.starrailexpress.contract.match;

import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/** Applies the round's survival and exclusion rules, including resting, split-personality, and repair-mode players. */
public final class PlayerParticipation {
    private static volatile Predicate<Player> active;
    private static volatile Predicate<ServerPlayer> excluded;

    private PlayerParticipation() {}

    public static synchronized void install(Predicate<Player> rule) {
        if (active != null) throw new IllegalStateException("Player rules already installed");
        active = Objects.requireNonNull(rule);
    }

    public static synchronized void installExclusion(Predicate<ServerPlayer> rule) {
        if (excluded != null) throw new IllegalStateException("Player exclusion rules already installed");
        excluded = Objects.requireNonNull(rule);
    }

    /** Before initialization there is no active round. */
    public static boolean isActive(@Nullable Player player) {
        var rule = active;
        return player != null && rule != null && rule.test(player);
    }

    /** Returns true for players excluded from match participation (e.g. repair mode). */
    public static boolean isExcluded(@Nullable ServerPlayer player) {
        if (player == null) return true;
        var rule = excluded;
        return rule != null && rule.test(player);
    }
}
