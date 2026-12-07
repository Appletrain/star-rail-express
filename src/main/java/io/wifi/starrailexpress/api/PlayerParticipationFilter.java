// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;
import net.minecraft.server.level.ServerPlayer;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
public final class PlayerParticipationFilter {
    private static final List<Predicate<ServerPlayer>> EXCLUSION_FILTERS = new CopyOnWriteArrayList<>();
    private PlayerParticipationFilter() {}
    public static void registerExclusion(Predicate<ServerPlayer> predicate) {
        EXCLUSION_FILTERS.add(Objects.requireNonNull(predicate, "predicate"));
    }
    public static boolean isExcluded(ServerPlayer player) {
        if (player == null) return true;
        for (int i = 0, n = EXCLUSION_FILTERS.size(); i < n; i++) {
            if (EXCLUSION_FILTERS.get(i).test(player)) { return true; }
        }
        return false;
    }
}
