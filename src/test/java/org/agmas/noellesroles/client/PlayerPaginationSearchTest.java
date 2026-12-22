// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;

import org.agmas.noellesroles.client.PlayerPaginationHelper.SearchLayout;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PlayerPaginationSearchTest {

    @Test
    void bottomLeftSearchBoxStaysInsidePanelAndNeverCollidesWithPaginationAcrossResolutions() {
        int[][] viewports = {
                {427, 240},
                {480, 270},
                {640, 336},
                {683, 356},
                {960, 540}
        };

        for (int[] vp : viewports) {
            int sw = vp[0];
            int sh = vp[1];
            int centerY = (sh - 32) / 2;

            for (int total : new int[]{1, 4, 8, 9, 18, 32}) {
                for (boolean hasPagination : new boolean[]{false, true}) {
                    String ctx = sw + "x" + sh + ", total=" + total + ", paging=" + hasPagination;
                    SearchLayout sl = PlayerPaginationHelper.solveSearchLayout(sw, sh, centerY, total, hasPagination);
                    assertTrue(sl.visible(), ctx);

                    // Panel strictly inside screen bounds
                    assertTrue(sl.panelLeft() >= 0, ctx);
                    assertTrue(sl.panelRight() <= sw, ctx);
                    assertTrue(sl.panelBottom() <= sh - 4, ctx);

                    // Search box anchored at bottom-left corner of the panel
                    assertTrue(sl.searchX() > sl.panelLeft(), ctx);
                    assertTrue(sl.searchX() <= sl.panelLeft() + 10, ctx);
                    assertEquals(sl.footerY(), sl.searchY(), ctx);
                    assertTrue(sl.searchBottom() <= sl.panelBottom(), ctx);
                    assertTrue(sl.searchW() >= 72, ctx);

                    // EditBox and clear button cleanly bounded inside search well
                    assertTrue(sl.editX() > sl.searchX(), ctx);
                    assertTrue(sl.editX() + sl.editW() <= sl.clearX(), ctx);
                    assertTrue(sl.clearX() + sl.clearSize() <= sl.searchRight(), ctx);

                    // Zero horizontal overlap with bottom-right pagination cluster
                    if (hasPagination) {
                        assertTrue(sl.searchRight() + 8 <= sl.prevX(),
                                "Search box must stay separated from prev pagination button: " + ctx);
                        assertTrue(sl.prevX() + sl.prevW() < sl.nextX(), ctx);
                        assertTrue(sl.nextX() + sl.nextW() <= sl.panelRight(), ctx);
                    }
                }
            }
        }
    }

    @Test
    void matchesPlayerNameSupportsCaseInsensitiveAsciiChinesePinyinAndInitials() {
        assertTrue(PlayerPaginationHelper.matchesPlayerName("", "Mike"));
        assertTrue(PlayerPaginationHelper.matchesPlayerName("   ", "Mike"));
        assertTrue(PlayerPaginationHelper.matchesPlayerName(null, "Mike"));
        assertTrue(PlayerPaginationHelper.matchesPlayerName("mike", "Mike_01"));
        assertTrue(PlayerPaginationHelper.matchesPlayerName("ALEX", "alex99"));
        assertTrue(PlayerPaginationHelper.matchesPlayerName("小明", "列车长小明"));
        assertTrue(PlayerPaginationHelper.matchesPlayerName("xiaoming", "列车长小明"));
        assertTrue(PlayerPaginationHelper.matchesPlayerName("xm", "列车长小明"));
        assertFalse(PlayerPaginationHelper.matchesPlayerName("zzz", "Mike_01"));
        assertFalse(PlayerPaginationHelper.matchesPlayerName("abc", null));
        assertFalse(PlayerPaginationHelper.matchesPlayerName("abc", ""));

        List<String> roster = List.of("Alice", "Bob", "小张", "Mike_01", "Charlie");
        assertEquals(List.of(0, 1, 2, 3, 4), PlayerPaginationHelper.filterMatchingIndices(roster, ""));
        assertEquals(List.of(3), PlayerPaginationHelper.filterMatchingIndices(roster, "mike"));
        assertEquals(List.of(2), PlayerPaginationHelper.filterMatchingIndices(roster, "xz"));
        assertEquals(List.of(0, 4), PlayerPaginationHelper.filterMatchingIndices(roster, "li"));
        assertTrue(PlayerPaginationHelper.filterMatchingIndices(roster, "nomatch").isEmpty());
    }

    @Test
    void animationsAndLowMotionFallbackBehaveDeterministically() {
        // Low-motion disables shake and sweep and snaps damping instantly
        assertEquals(0.0f, PlayerPaginationHelper.computeNoMatchShakeOffsetX(50L, true), 1.0e-5f);
        assertEquals(-1.0f, PlayerPaginationHelper.computeFocusSweepProgress(80L, true), 1.0e-5f);
        assertEquals(1.0f, PlayerPaginationHelper.stepDamped(0.0f, 1.0f, 0.016f, 16.0f, true), 1.0e-5f);

        // Animated no-match shake starts oscillating and decays to zero by NO_MATCH_SHAKE_MS
        boolean sawNonZeroShake = false;
        for (long t = 10L; t < PlayerPaginationHelper.NO_MATCH_SHAKE_MS; t += 15L) {
            float dx = PlayerPaginationHelper.computeNoMatchShakeOffsetX(t, false);
            assertTrue(Math.abs(dx) <= 2.7f);
            if (Math.abs(dx) > 0.2f) sawNonZeroShake = true;
        }
        assertTrue(sawNonZeroShake);
        assertEquals(0.0f, PlayerPaginationHelper.computeNoMatchShakeOffsetX(
                PlayerPaginationHelper.NO_MATCH_SHAKE_MS, false), 1.0e-5f);

        // Animated focus sweep rises monotonically from 0 -> 1 and ends at FOCUS_SWEEP_MS
        float prev = -0.1f;
        for (long t = 0L; t < PlayerPaginationHelper.FOCUS_SWEEP_MS; t += 32L) {
            float u = PlayerPaginationHelper.computeFocusSweepProgress(t, false);
            assertTrue(u >= prev && u <= 1.0f);
            prev = u;
        }
        assertEquals(-1.0f, PlayerPaginationHelper.computeFocusSweepProgress(
                PlayerPaginationHelper.FOCUS_SWEEP_MS, false), 1.0e-5f);

        // Exponential damping converges monotonically
        float cur = 0.0f;
        for (int i = 0; i < 30; i++) {
            float next = PlayerPaginationHelper.stepDamped(cur, 1.0f, 0.016f, 16.0f, false);
            assertTrue(next >= cur && next <= 1.0f);
            cur = next;
        }
        assertEquals(1.0f, cur, 0.02f);
    }
}
