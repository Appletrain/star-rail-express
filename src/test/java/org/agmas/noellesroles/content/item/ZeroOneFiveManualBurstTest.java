// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ZeroOneFiveManualBurstTest {

    @AfterEach
    void tearDown() {
        ZeroOneFiveGunItem.clearRuntimeState();
    }

    @Test
    void manualTwoShotBurstConsumesShortIntervalThenFullCooldownAndKillsOnSecondHit() {
        UUID shooter = UUID.randomUUID();
        UUID target = UUID.randomUUID();

        // Shot 1: slow + mark (non-lethal), enters short chamber interval and opens follow-up window
        assertFalse(ZeroOneFiveGunItem.recordTargetHit(shooter, target));
        assertEquals(ZeroOneFiveGunItem.SHOT_INTERVAL_TICKS, ZeroOneFiveGunItem.consumeShotSlot(shooter));
        assertTrue(ZeroOneFiveGunItem.hasPendingSecondShot(shooter));

        // Shot 2 on same target within 3s: lethal kill, closes window and enters 15s full cooldown
        assertTrue(ZeroOneFiveGunItem.recordTargetHit(shooter, target));
        assertEquals(ZeroOneFiveGunItem.getCooldown(), ZeroOneFiveGunItem.consumeShotSlot(shooter));
        assertFalse(ZeroOneFiveGunItem.hasPendingSecondShot(shooter));

        // Subsequent cycle starts cleanly on shot 1 again
        assertFalse(ZeroOneFiveGunItem.recordTargetHit(shooter, target));
        assertEquals(ZeroOneFiveGunItem.SHOT_INTERVAL_TICKS, ZeroOneFiveGunItem.consumeShotSlot(shooter));
    }

    @Test
    void hittingDifferentTargetsDoesNotKillAndStillConsumesSecondShot() {
        UUID shooter = UUID.randomUUID();
        UUID targetA = UUID.randomUUID();
        UUID targetB = UUID.randomUUID();

        assertFalse(ZeroOneFiveGunItem.recordTargetHit(shooter, targetA));
        assertEquals(ZeroOneFiveGunItem.SHOT_INTERVAL_TICKS, ZeroOneFiveGunItem.consumeShotSlot(shooter));

        assertFalse(ZeroOneFiveGunItem.recordTargetHit(shooter, targetB));
        assertEquals(ZeroOneFiveGunItem.getCooldown(), ZeroOneFiveGunItem.consumeShotSlot(shooter));
        assertFalse(ZeroOneFiveGunItem.hasPendingSecondShot(shooter));
    }

    @Test
    void unusedSecondShotWindowExpiresAfterThreeSecondsAndReportsShooterForFullCooldown() {
        UUID shooter = UUID.randomUUID();
        UUID target = UUID.randomUUID();

        assertFalse(ZeroOneFiveGunItem.recordTargetHit(shooter, target));
        assertEquals(ZeroOneFiveGunItem.SHOT_INTERVAL_TICKS, ZeroOneFiveGunItem.consumeShotSlot(shooter));

        for (int i = 0; i < ZeroOneFiveGunItem.HIT_MARK_DURATION - 1; i++) {
            ZeroOneFiveGunItem.tickCleanup();
            assertTrue(ZeroOneFiveGunItem.tickWindowExpirations().isEmpty());
        }
        ZeroOneFiveGunItem.tickCleanup();
        List<UUID> expired = ZeroOneFiveGunItem.tickWindowExpirations();
        assertEquals(List.of(shooter), expired);
        assertFalse(ZeroOneFiveGunItem.hasPendingSecondShot(shooter));

        // Hit mark also expired after 3s -> hitting target again is a fresh non-lethal first hit
        assertFalse(ZeroOneFiveGunItem.recordTargetHit(shooter, target));
    }

    @Test
    void clearPlayerDataRemovesPendingWindowAndMarks() {
        UUID shooter = UUID.randomUUID();
        UUID target = UUID.randomUUID();

        ZeroOneFiveGunItem.recordTargetHit(shooter, target);
        ZeroOneFiveGunItem.consumeShotSlot(shooter);
        assertTrue(ZeroOneFiveGunItem.hasPendingSecondShot(shooter));

        ZeroOneFiveGunItem.clearPlayerData(shooter);
        assertFalse(ZeroOneFiveGunItem.hasPendingSecondShot(shooter));
        assertFalse(ZeroOneFiveGunItem.recordTargetHit(shooter, target));
    }
}
