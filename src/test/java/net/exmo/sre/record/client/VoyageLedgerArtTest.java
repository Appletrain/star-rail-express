// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.record.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VoyageLedgerArtTest {

    @Test
    void factionColorsUseLowSaturationVintagePalette() {
        assertEquals(0xFF47B384, VoyageLedgerArt.factionInkColor(1));
        assertEquals(0xFFE0A445, VoyageLedgerArt.factionInkColor(2));
        assertEquals(0xFFA978D4, VoyageLedgerArt.factionInkColor(3));
        assertEquals(0xFFD45560, VoyageLedgerArt.factionInkColor(4));
        assertEquals(0xFF4FA7C4, VoyageLedgerArt.factionInkColor(5));
        assertEquals(0xFF9A8258, VoyageLedgerArt.factionInkColor(0));
    }

    @Test
    void remapRgbEliminatesVanillaNeonGreenAndRed() {
        assertEquals(0x47B384, VoyageLedgerArt.remapRgbToVintage(0x55FF55));
        assertEquals(0x47B384, VoyageLedgerArt.remapRgbToVintage(0x00FF00));
        assertEquals(0xD45560, VoyageLedgerArt.remapRgbToVintage(0xFF5555));
        assertEquals(0xE0A445, VoyageLedgerArt.remapRgbToVintage(0xFFFF55));
        assertEquals(0x4FA7C4, VoyageLedgerArt.remapRgbToVintage(0x55FFFF));
        assertEquals(0xA978D4, VoyageLedgerArt.remapRgbToVintage(0xFF55FF));
    }

    @Test
    void eventNodeClassificationDistinguishesKillsPurchasesAndSystemPhases() {
        VoyageLedgerArt.EventNodeVisual kill = VoyageLedgerArt.classifyEventNode("PLAYER_KILL", false);
        assertEquals(VoyageLedgerArt.INK_KILLER, kill.color());
        assertTrue(kill.diamond());

        VoyageLedgerArt.EventNodeVisual buy = VoyageLedgerArt.classifyEventNode("STORE_BUY", true);
        assertEquals(VoyageLedgerArt.INK_NEUTRAL, buy.color());
        assertTrue(buy.diamond());

        VoyageLedgerArt.EventNodeVisual phase = VoyageLedgerArt.classifyEventNode("CHANGE_ROLE", false);
        assertEquals(VoyageLedgerArt.INK_VIGILANTE, phase.color());
        assertTrue(phase.diamond());

        VoyageLedgerArt.EventNodeVisual action = VoyageLedgerArt.classifyEventNode("DOOR_PRY", false);
        assertEquals(VoyageLedgerArt.BRASS, action.color());
        assertFalse(action.diamond());
    }

    @Test
    void shellAndDockTokensMeetHighOpacityAndChromeSpec() {
        assertTrue((VoyageLedgerArt.SHELL_TOP >>> 24) >= 235, "SHELL_TOP must be >= 92% opaque");
        assertTrue((VoyageLedgerArt.SHELL_BOTTOM >>> 24) >= 235, "SHELL_BOTTOM must be >= 92% opaque");
        assertEquals(0x59, VoyageLedgerArt.BACKDROP_DIM_ALPHA);
        assertEquals(0xB8060A14, VoyageLedgerArt.DOCK_BG_TOP);
    }

    @Test
    void remapRgbPreservesVintageTokensAndSoftensCustomNeonsAndDarkText() {
        // Exact bit-for-bit preservation of vintage ink palette
        assertEquals(0x47B384, VoyageLedgerArt.remapRgbToVintage(0x47B384));
        assertEquals(0x4FA7C4, VoyageLedgerArt.remapRgbToVintage(0x4FA7C4));
        assertEquals(0xE0A445, VoyageLedgerArt.remapRgbToVintage(0xE0A445));
        assertEquals(0xA978D4, VoyageLedgerArt.remapRgbToVintage(0xA978D4));
        assertEquals(0xD45560, VoyageLedgerArt.remapRgbToVintage(0xD45560));

        // Desaturates arbitrary third-party neon colors (e.g. #00FF99)
        int softened = VoyageLedgerArt.remapRgbToVintage(0x00FF99);
        int sr = (softened >>> 16) & 0xFF;
        int sg = (softened >>> 8) & 0xFF;
        int sb = softened & 0xFF;
        int max = Math.max(sr, Math.max(sg, sb));
        int min = Math.min(sr, Math.min(sg, sb));
        float sat = (max - min) / (float) max;
        assertTrue(sat <= 0.70f, "Expected custom neon saturation <= 0.70, got " + sat);

        // Lifts overly dark legacy colors (such as #1A1008 or #000000) to readable luminance on dark indigo
        int lifted = VoyageLedgerArt.remapRgbToVintage(0x1A1008);
        int lr = (lifted >>> 16) & 0xFF;
        int lg = (lifted >>> 8) & 0xFF;
        int lb = lifted & 0xFF;
        assertTrue(Math.max(lr, Math.max(lg, lb)) >= 120, "Expected dark color to lift to readable brightness");
    }

    @Test
    void responsiveShellGeometryClearsLobbyHudStaminaAndHotbarAcrossAllScales() {
        // 1920x1080 @ GUI Scale 3 & 1280x720 @ GUI Scale 2 => 640x360
        MatchRecordsScreen.ShellGeometry std = MatchRecordsScreen.computeShellGeometry(640, 360, 0);
        assertFalse(std.compact());
        assertTrue(std.shellY() >= 37, "Must clear top LobbyPlayersRenderer HUD line 2 (bottom y=33)");
        assertTrue(std.shellY() + std.shellH() <= 360 - 28, "Must clear bottom stamina bar (h-27) and hotbar (h-22)");
        float stdRatio = std.leftW() / (float) (std.leftW() + std.rightW());
        assertTrue(stdRatio >= 0.31f && stdRatio <= 0.355f, "Left index column ratio out of spec: " + stdRatio);

        // Docked 16-block nearby replay table strip (expanded 24px and collapsed 15px)
        MatchRecordsScreen.ShellGeometry docked = MatchRecordsScreen.computeShellGeometry(640, 360, 24);
        assertEquals(std.shellY(), docked.shellY());
        assertEquals(std.shellH(), docked.shellH(), "Docked banner must push inner columns, never outer shell");
        assertTrue(docked.bannerSlotY() >= docked.shellY() + docked.headerH() + 3,
                "Docked banner must clear header bottom divider diamond");
        assertTrue(docked.panelY() > std.panelY());
        assertTrue(docked.panelH() < std.panelH() && docked.panelH() >= 180);

        // 1920x1080 @ GUI Scale 4 => 480x270 compact viewport
        MatchRecordsScreen.ShellGeometry compact = MatchRecordsScreen.computeShellGeometry(480, 270, 0);
        assertTrue(compact.compact());
        assertTrue(compact.shellY() >= 37, "Compact viewport must clear top lobby HUD (y=33)");
        assertTrue(compact.shellY() + compact.shellH() <= 270 - 28,
                "Compact viewport must clear bottom stamina gauge (y=243) and hotbar (y=248)");
    }

    @Test
    void fixedClockFormatProducesPaddedMinutesAndSeconds() {
        assertEquals("00:00", RecordClientUtil.formatFixedClock(0L));
        assertEquals("01:23", RecordClientUtil.formatFixedClock(83_400L));
        assertEquals("12:05", RecordClientUtil.formatFixedClock(725_000L));
    }
}
