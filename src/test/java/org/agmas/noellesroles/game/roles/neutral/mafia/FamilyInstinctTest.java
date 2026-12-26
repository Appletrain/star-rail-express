// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.mafia;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FamilyInstinctTest {
    @Test
    void anonymousFamilyColorsBypassRangeInBothDirections() {
        assertEquals(0xFF87CEEB, FamilyInstinct.color(true, false));
        assertEquals(0xFF87CEEB, FamilyInstinct.color(false, true));
        assertEquals(0xFF8B4513, FamilyInstinct.color(false, false));
        for (int color : new int[] {0xFF87CEEB, 0xFF8B4513}) {
            assertEquals(color, FamilyInstinct.highlight(color, 64 * 64).getContent().orElseThrow());
        }
    }

    @Test
    void outsidersAndUnrelatedMarksKeepTwentyBlockLimit() {
        assertTrue(FamilyInstinct.highlight(null, 400).isPass());
        assertTrue(FamilyInstinct.highlight(null, 400.01).isFalse());
        assertTrue(FamilyInstinct.highlight(0xFFFF0000, 401).isFalse());
    }
}
