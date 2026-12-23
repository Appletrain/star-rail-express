// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.stats;

import io.wifi.starrailexpress.client.stats.ClientPlayerStatsCache;
import io.wifi.starrailexpress.contract.match.PlayerMatchStats;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlayerMatchStatsContractTest {

    @AfterEach
    void tearDown() {
        PlayerStatsManager.resetForTest();
        ClientPlayerStatsCache.clear();
    }

    @Test
    void nonAllocatingLookupsReturnZeroForUnknownAndClampNegativeValues() {
        UUID unknown = UUID.randomUUID();
        assertEquals(0, PlayerStatsManager.getTotalGamesPlayed(null));
        assertEquals(0, PlayerStatsManager.getTotalGamesPlayed(unknown));
        assertEquals(0, ClientPlayerStatsCache.getTotalGamesPlayed(null));
        assertEquals(0, ClientPlayerStatsCache.getTotalGamesPlayed(unknown));

        UUID tracked = UUID.randomUUID();
        PlayerStatsManager.get(tracked).setTotalGamesPlayed(1450);
        assertEquals(1450, PlayerStatsManager.getTotalGamesPlayed(tracked));

        PlayerStatsManager.get(tracked).setTotalGamesPlayed(-5);
        assertEquals(0, PlayerStatsManager.getTotalGamesPlayed(tracked));

        ClientPlayerStatsCache.getOrEmpty(tracked).setTotalGamesPlayed(2026);
        assertEquals(2026, ClientPlayerStatsCache.getTotalGamesPlayed(tracked));
    }

    @Test
    void contractDelegatesWhenInstalled() {
        UUID player = UUID.randomUUID();
        try {
            PlayerMatchStats.installTotalGamesPlayed(PlayerStatsManager::getTotalGamesPlayed);
        } catch (IllegalStateException ignored) {
            // Already installed by another test in the same JVM.
        }
        PlayerStatsManager.get(player).setTotalGamesPlayed(105);
        assertEquals(105, PlayerMatchStats.totalGamesPlayed(player));
        assertEquals(0, PlayerMatchStats.totalGamesPlayed(null));
    }
}
