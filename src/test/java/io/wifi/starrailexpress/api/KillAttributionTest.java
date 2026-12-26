// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;

import io.wifi.starrailexpress.event.OnPlayerKilledPlayer;
import io.wifi.starrailexpress.event.OnPlayerKilledPlayerIdentifier;
import io.wifi.starrailexpress.rules.PoisonRules;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class KillAttributionTest {
    @Test
    void onlyPendingRealPoisonCanOverrideAnAttack() {
        UUID poisoner = UUID.randomUUID();
        UUID attacker = UUID.randomUUID();
        assertEquals(poisoner, PoisonRules.attribution(poisoner, 1, false, attacker, false));
        assertEquals(poisoner, PoisonRules.attribution(poisoner, 1, false, null, false));
        assertNull(PoisonRules.attribution(poisoner, 1, true, attacker, false));
        assertNull(PoisonRules.attribution(poisoner, 1, true, null, false));
        assertNull(PoisonRules.attribution(poisoner, 0, false, attacker, false));
        assertNull(PoisonRules.attribution(poisoner, -1, false, attacker, false));
        assertNull(PoisonRules.attribution(null, 100, false, attacker, false));
        assertNull(PoisonRules.attribution(poisoner, 100, false, poisoner, false));
        assertNull(PoisonRules.attribution(poisoner, 100, false, attacker, true));
    }

    @Test
    void repeatedDoseCannotSkipServerExpirationTick() {
        for (int reduction = 100; reduction <= 300; reduction++) {
            assertEquals(1, PoisonRules.accelerate(1, reduction, 1400));
            assertEquals(1, PoisonRules.accelerate(100, reduction, 1400));
            assertEquals(301 - reduction, PoisonRules.accelerate(301, reduction, 1400));
        }
        assertEquals(1400, PoisonRules.accelerate(1600, 100, 1400));
        assertEquals(1, PoisonRules.accelerate(2, 2, Integer.MAX_VALUE));
    }

    @Test
    void hitsAndConfirmedKillsHaveSeparateChannelsWithTheSameReasonMapping() {
        assertNotSame(OnPlayerKilledPlayer.EVENT, OnPlayerKilledPlayer.CONFIRMED);
        assertNotSame(OnPlayerKilledPlayerIdentifier.EVENT, OnPlayerKilledPlayerIdentifier.CONFIRMED);
        for (var shot : new String[]{"gun_shot", "revolver_shot", "derringer_shot"}) {
            assertEquals(OnPlayerKilledPlayer.DeathReason.GUN_SHOOT,
                    GameMode.eventReason(ResourceLocation.fromNamespaceAndPath("test", shot)));
        }
        assertEquals(OnPlayerKilledPlayer.DeathReason.KNIFE,
                GameMode.eventReason(ResourceLocation.fromNamespaceAndPath("test", "knife_stab")));
        assertEquals(OnPlayerKilledPlayer.DeathReason.UNKNOWN,
                GameMode.eventReason(ResourceLocation.fromNamespaceAndPath("test", "custom_death")));
    }
}
