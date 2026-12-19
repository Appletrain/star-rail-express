// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.init;

import io.wifi.starrailexpress.api.registry.RoleFileDefinition.Spawn;
import java.util.List;
import org.agmas.noellesroles.config.SpawnInfoConfig.SpawnInfo;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RoleSpawnRulesTest {
    private static final Spawn BASE = new Spawn(100, 10, 1, List.of());

    @Test
    void reloadUpdatesUntouchedDefaultsWithoutChangingRareChanceOrTheStoredConfig() {
        var original = new SpawnInfo(10, 30, 1, 1).addMaps("train");
        var effective = InitModRolesMax.roundSettings(original, BASE, 6, 3);
        assertEquals(6, effective.minEnabledPlayer);
        assertEquals(3, effective.maxSpawn);
        assertEquals(30, effective.maxEnabledPlayer);
        assertEquals(1, effective.enableChance);
        assertEquals(List.of("train"), effective.map);
        effective.map.clear();
        assertEquals(List.of("train"), original.map);
        assertEquals(1, original.maxSpawn);
        assertEquals(10, original.minEnabledPlayer);
    }

    @Test
    void stricterLimitsAndExplicitDisableAreNeverBypassed() {
        var disabled = new SpawnInfo(16, -1, 6000, 0);
        var capped = InitModRolesMax.roundSettings(disabled, BASE, 8, 2);
        assertEquals(16, capped.minEnabledPlayer);
        assertEquals(0, capped.maxSpawn);
        var permissive = new SpawnInfo(3, -1, 6000, 6);
        capped = InitModRolesMax.roundSettings(permissive, BASE, 12, 0);
        assertEquals(12, capped.minEnabledPlayer);
        assertEquals(0, capped.maxSpawn);
    }

    @Test
    void absentPackMinimumPreservesLegacyNoMinimumSentinels() {
        var base = new Spawn(100, 4, 1, List.of());
        for (int sentinel : List.of(-1, 0)) {
            var defaults = new SpawnInfo(sentinel, -1, 7500, 1);
            assertEquals(sentinel, InitModRolesMax.roundSettings(defaults, base, sentinel, 1).minEnabledPlayer);
            assertEquals(15, InitModRolesMax.roundSettings(defaults, base, 15, 1).minEnabledPlayer);
        }
    }
}
