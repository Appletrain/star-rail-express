package io.wifi.starrailexpress.contract.match;

import java.util.Objects;
import java.util.UUID;
import java.util.function.ToIntFunction;
import org.jetbrains.annotations.Nullable;

/** Read-only player match counters supplied by the SRE runtime without exposing storage internals. */
public final class PlayerMatchStats {
    private static volatile ToIntFunction<UUID> totalGamesPlayedProvider;

    private PlayerMatchStats() {}

    public static synchronized void installTotalGamesPlayed(ToIntFunction<UUID> provider) {
        if (totalGamesPlayedProvider != null) {
            throw new IllegalStateException("Player match stats already installed");
        }
        totalGamesPlayedProvider = Objects.requireNonNull(provider);
    }

    /** Returns the player's authoritative server-side total matches played, or 0 if unavailable. */
    public static int totalGamesPlayed(@Nullable UUID playerId) {
        if (playerId == null) {
            return 0;
        }
        var provider = totalGamesPlayedProvider;
        return provider == null ? 0 : Math.max(0, provider.applyAsInt(playerId));
    }
}
