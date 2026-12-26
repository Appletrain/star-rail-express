// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.init;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FoolPrayerPacketGuardTest {

    @Test
    void deadFoolInsideActiveTarotMeetingCanOpenVoteScreen() {
        // Alive player still passes via canCombatAction.
        assertTrue(ModPacketsReciever.allowFoolPrayerPacket(true, false, false, true, true, false, false, false));

        // Dead Fool participating in an active Tarot assembly bypasses alive-only combat check.
        assertTrue(ModPacketsReciever.allowFoolPrayerPacket(false, false, false, true, true, true, true, true));

        // Dead Fool outside a meeting or not a participant is still rejected.
        assertFalse(ModPacketsReciever.allowFoolPrayerPacket(false, false, false, true, true, true, false, true));
        assertFalse(ModPacketsReciever.allowFoolPrayerPacket(false, false, false, true, true, true, true, false));

        // Dead non-Fool participant cannot bypass combat action guard.
        assertFalse(ModPacketsReciever.allowFoolPrayerPacket(false, false, false, true, true, false, true, true));

        // Hard skill/time/match blocks still reject dead Fool.
        assertFalse(ModPacketsReciever.allowFoolPrayerPacket(false, true, false, true, true, true, true, true));
        assertFalse(ModPacketsReciever.allowFoolPrayerPacket(false, false, true, true, true, true, true, true));
        assertFalse(ModPacketsReciever.allowFoolPrayerPacket(false, false, false, false, true, true, true, true));
        assertFalse(ModPacketsReciever.allowFoolPrayerPacket(false, false, false, true, false, true, true, true));
    }
}
