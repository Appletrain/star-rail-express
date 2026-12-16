// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.ConfigCompact.ui.SettingMenuScreen;
import io.wifi.ConfigCompact.ui.SettingMenuScreen.SettingModalGeometry;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.screen.NocturnalPauseConsole;
import io.wifi.starrailexpress.client.gui.screen.NocturnalPauseConsole.ConsoleLayout;
import io.wifi.starrailexpress.client.gui.screen.NocturnalPauseConsole.ShiftTelemetry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NocturnalPauseConsoleTest {

    @AfterEach
    void resetHooks() {
        NocturnalPauseConsole.setConfigCenterOpener(null);
        NocturnalPauseConsole.setConfigCenterPredicate(null);
        NocturnalPauseConsole.clearPauseAuditSeek();
        NocturnalPauseConsole.clearAuditContextOverride();
        LobbyPlayersRenderer.clearInlineCreditsLatch();
    }

    @Test
    void consoleLayoutFitsCompactViewportsAndNeverOverlapsPauseCreditsPlaque() {
        int[][] resolutions = {
                {960, 540},
                {854, 480},
                {640, 360},
                {480, 270},
                {427, 240}
        };

        for (int[] res : resolutions) {
            int sw = res[0];
            int sh = res[1];

            for (int gridRows : new int[]{3, 4}) {
                ConsoleLayout layout = NocturnalPauseConsole.solveConsoleLayout(sw, sh, gridRows, true, true);
                Rect console = layout.console();

                assertTrue(console.x() >= 8 && console.right() <= sw - 8,
                        "Console horizontal bounds must fit inside " + sw + "x" + sh);
                assertTrue(console.y() >= 8 && console.bottom() <= sh - 28,
                        "Console vertical bounds must fit inside " + sw + "x" + sh + ", got " + console);

                if (sw == 480 && sh == 270 && gridRows == 3) {
                    assertTrue(console.y() >= 10 && console.bottom() <= 236,
                            "480x270 pause console must stay strictly within y in [10, 236], got "
                                    + console.y() + ".." + console.bottom());
                    assertEquals(18, layout.rowHeight(), "480x270 must use compact 18px buttons");
                    assertEquals(3, layout.rowGap(), "480x270 must use compact 3px vertical row gaps");
                }

                // Verify internal top-to-bottom structural hierarchy inside console
                assertEquals(console.y(), layout.header().y());
                assertTrue(layout.telemetryBar().y() > layout.header().bottom());
                assertTrue(layout.buttonBay().y() > layout.telemetryBar().bottom());
                assertTrue(layout.resumeSlot().y() > layout.buttonBay().y());
                assertEquals(3, layout.quickSlots().size());
                assertTrue(layout.quickSlots().get(0).y() > layout.resumeSlot().bottom());
                assertEquals(gridRows, layout.gridRowBounds().size());
                assertNotNull(layout.disconnectSlot());
                Rect lastGrid = layout.gridRowBounds().get(gridRows - 1);
                assertTrue(layout.safetyRuleY() > lastGrid.bottom()
                                && layout.safetyRuleY() < layout.disconnectSlot().y(),
                        "Brass safety rule must separate utility grid from Velvet Garnet disconnect button");
                assertTrue(layout.disconnectSlot().bottom() < layout.buttonBay().bottom());
                assertTrue(layout.buttonBay().bottom() < console.bottom());

                // Verify zero 2D collision with bottom-left DLC attribution plaque (both CJK & wide English)
                LobbyPlayersRenderer.CreditsLayout credits =
                        LobbyPlayersRenderer.computeCreditsLayout(sw, sh, 9, 1);
                int maxScaledWidthEn = (int) Math.ceil(232 * credits.headerScale());
                Rect creditsPlaque = LobbyPlayersRenderer.computeCreditsPlaqueBounds(credits, maxScaledWidthEn);

                assertFalse(rectsIntersect(console, creditsPlaque),
                        "Central pause console " + console + " must never collide with bottom-left credits plaque "
                                + creditsPlaque + " at " + sw + "x" + sh + " (gridRows=" + gridRows + ")");
            }
        }

        // Also verify 640x360 multi-line (8 body lines) resource-pack fallback clearance
        ConsoleLayout std640 = NocturnalPauseConsole.solveConsoleLayout(640, 360, 3, true, true);
        LobbyPlayersRenderer.CreditsLayout multi640 =
                LobbyPlayersRenderer.computeCreditsLayout(640, 360, 9, 8);
        Rect multiPlaque640 = LobbyPlayersRenderer.computeCreditsPlaqueBounds(multi640, 220);
        assertFalse(rectsIntersect(std640.console(), multiPlaque640),
                "640x360 pause console must also clear 8-line credits plaque");
    }

    @Test
    void slidingBrassRailCursorMaintainsDarkVelvetClearanceFromAllButtonBorders() {
        int[][] resolutions = {{640, 360}, {480, 270}, {427, 240}};
        for (int[] res : resolutions) {
            int sw = res[0];
            int sh = res[1];
            ConsoleLayout layout = NocturnalPauseConsole.solveConsoleLayout(sw, sh, 3, true, true);
            float bayInnerLeftLip = layout.buttonBay().x() + 0.85f;

            // Column-0 full-width buttons: resumeSlot, 1-col grid row, disconnectSlot
            Rect[] col0Slots = {
                    layout.resumeSlot(),
                    layout.gridCell(0, 0, 1),
                    layout.disconnectSlot()
            };
            for (Rect slot : col0Slots) {
                assertNotNull(slot);
                float anchor = NocturnalPauseConsole.cursorAnchorX(slot.x());
                float cLeft = NocturnalPauseConsole.cursorVisualLeft(anchor);
                float cRight = NocturnalPauseConsole.cursorVisualRight(anchor);
                assertTrue(cLeft - bayInnerLeftLip >= 1.5f,
                        "Cursor left edge must clear bay sunken lip by >= 1.5px at " + sw + "x" + sh);
                assertTrue(slot.x() - cRight >= 1.5f,
                        "Cursor right tip must clear button left brass border by >= 1.5px at " + sw + "x" + sh);
            }

            // 3-column quick-access row
            for (int i = 0; i < layout.quickSlots().size(); i++) {
                Rect qSlot = layout.quickSlots().get(i);
                float anchor = NocturnalPauseConsole.cursorAnchorX(qSlot.x());
                float cLeft = NocturnalPauseConsole.cursorVisualLeft(anchor);
                float cRight = NocturnalPauseConsole.cursorVisualRight(anchor);
                float leftBound = (i == 0) ? bayInnerLeftLip : layout.quickSlots().get(i - 1).right();
                assertTrue(cLeft - leftBound >= 1.5f,
                        "Quick-slot " + i + " cursor left edge must clear neighbor/bay by >= 1.5px at " + sw + "x" + sh);
                assertTrue(qSlot.x() - cRight >= 1.5f,
                        "Quick-slot " + i + " cursor tip must clear target left border by >= 1.5px at " + sw + "x" + sh);
            }

            // 2-column utility grid row
            Rect colA = layout.gridCell(0, 0, 2);
            Rect colB = layout.gridCell(0, 1, 2);
            float anchorB = NocturnalPauseConsole.cursorAnchorX(colB.x());
            assertTrue(NocturnalPauseConsole.cursorVisualLeft(anchorB) - colA.right() >= 1.5f,
                    "Column-1 cursor left edge must clear column-0 right border by >= 1.5px at " + sw + "x" + sh);
            assertTrue(colB.x() - NocturnalPauseConsole.cursorVisualRight(anchorB) >= 1.5f,
                    "Column-1 cursor right tip must clear column-1 left border by >= 1.5px at " + sw + "x" + sh);
        }
    }

    @Test
    void settingMenuGeometryAccommodatesFullSubmoduleLabelsWithoutEllipsisTruncation() {
        SettingModalGeometry g640 = SettingMenuScreen.solveSettingModalGeometry(640, 360);
        assertTrue(g640.halfButtonW() >= 148,
                "640x360 SettingMenuScreen half-column button must be >= 148px wide, got " + g640.halfButtonW());
        assertTrue(g640.modal().x() >= 16 && g640.modal().right() <= 640 - 16);
        assertTrue(g640.modal().y() >= 16 && g640.modal().bottom() <= 360 - 28);

        SettingModalGeometry g480 = SettingMenuScreen.solveSettingModalGeometry(480, 270);
        assertTrue(g480.halfButtonW() >= 140,
                "480x270 SettingMenuScreen half-column button must be >= 140px wide (>= 130px usable text), got "
                        + g480.halfButtonW());
        assertTrue(g480.modal().x() >= 16 && g480.modal().right() <= 480 - 16);
        assertTrue(g480.modal().y() >= 14 && g480.modal().bottom() <= 270 - 24);
    }

    @Test
    void configCenterBridgeAndAuditTelemetryOverrideWorkDeterministically() {
        assertFalse(NocturnalPauseConsole.isConfigCenterAvailable());

        AtomicBoolean predicateGate = new AtomicBoolean(false);
        NocturnalPauseConsole.setConfigCenterOpener(scr -> {});
        NocturnalPauseConsole.setConfigCenterPredicate(predicateGate::get);
        assertFalse(NocturnalPauseConsole.isConfigCenterAvailable(),
                "Config center must remain gated when predicate returns false");

        predicateGate.set(true);
        assertTrue(NocturnalPauseConsole.isConfigCenterAvailable(),
                "Config center must activate when opener is registered and predicate permits");

        // Lobby audit telemetry override
        NocturnalPauseConsole.setAuditContextOverride(
                "候车大厅", "星夜干线", "经典模式", "待发车旅客", 0xD0A658);
        ShiftTelemetry lobbyTel = NocturnalPauseConsole.resolveShiftTelemetry(null);
        assertEquals("候车大厅", lobbyTel.phaseLabel());
        assertEquals(NocturnalPauseConsole.JEWEL_LOBBY, lobbyTel.phaseJewelRgb());
        assertEquals("经典模式 · 星夜干线", lobbyTel.combinedRouteAndMode());
        assertEquals("待发车旅客", lobbyTel.roleLabel());

        // Active Killer-Match audit telemetry override with dark killer crimson (HSL chroma-preserving lift)
        NocturnalPauseConsole.setAuditContextOverride(
                "航行对局", "东方快车", "疯狂列车", "阴谋家", 0x4A060D);
        ShiftTelemetry killerTel = NocturnalPauseConsole.resolveShiftTelemetry(null);
        assertEquals("航行对局", killerTel.phaseLabel());
        assertEquals("疯狂列车 · 东方快车", killerTel.combinedRouteAndMode());
        assertEquals("阴谋家", killerTel.roleLabel());
        float[] liftedHsl = NocturnalUiMotion.rgbToHsl(killerTel.liftedRoleRgb());
        assertTrue(liftedHsl[2] >= 0.55f, "Dark killer crimson wax badge must be HSL-lifted for legibility");
        assertTrue(liftedHsl[1] >= 0.67f && liftedHsl[1] <= 0.89f,
                "Lifted killer wax badge must preserve rich crimson saturation without pastel washout");

        // Audit transition seek hooks
        NocturnalPauseConsole.seekPauseTransitionForAudit(0.20f, false);
        NocturnalPauseConsole.seekPauseTransitionForAudit(0.60f, true);
        NocturnalPauseConsole.clearPauseAuditSeek();
    }

    @Test
    void pauseMixinIsPureAndConfigScreensEliminateVanillaStoneButtons() throws Exception {
        ClassLoader cl = NocturnalPauseConsole.class.getClassLoader();

        // 1. PauseScreenMixin must contain zero non-private methods (and zero non-private static helpers)
        try (InputStream in = cl.getResourceAsStream(
                "io/wifi/starrailexpress/mixin/client/ui/PauseScreenMixin.class")) {
            assertNotNull(in, "Missing PauseScreenMixin.class");
            ClassNode cn = new ClassNode();
            new ClassReader(in).accept(cn, 0);
            for (MethodNode mn : cn.methods) {
                if ("<init>".equals(mn.name) || "<clinit>".equals(mn.name)) {
                    continue;
                }
                assertTrue((mn.access & Opcodes.ACC_PRIVATE) != 0,
                        "PauseScreenMixin method must be strictly private: " + mn.name + mn.desc);
            }
        }

        // 2. SettingMenuScreen & ClientUtilScreen must integrate SleeperModalChrome and eliminate Button.builder
        String[] modernizedScreens = {
                "io/wifi/ConfigCompact/ui/SettingMenuScreen.class",
                "io/wifi/ConfigCompact/ui/ClientUtilScreen.class"
        };
        for (String res : modernizedScreens) {
            byte[] bytes;
            try (InputStream in = cl.getResourceAsStream(res)) {
                assertNotNull(in, "Missing compiled screen " + res);
                bytes = in.readAllBytes();
            }
            String latin1 = new String(bytes, StandardCharsets.ISO_8859_1);
            assertTrue(latin1.contains("SleeperModalChrome"), res + " must integrate SleeperModalChrome");
            assertFalse(latin1.contains("Button$Builder"), res + " must not instantiate vanilla stone Button.builder");
            assertFalse(latin1.contains("renderBlurredBackground"), res + " must not invoke 1.21 Gaussian blur");
        }
    }

    @Test
    void pauseAndSettingsTranslationsExistSymmetricallyAcrossAllLocales() throws Exception {
        String[] keys = {
                "screen.starrailexpress.pause.console_title",
                "screen.starrailexpress.pause.minimal_paused",
                "screen.starrailexpress.pause.minimal_hint",
                "screen.starrailexpress.pause.phase.lobby",
                "screen.starrailexpress.pause.phase.active",
                "screen.starrailexpress.pause.phase.spectating",
                "screen.starrailexpress.pause.phase.lounge",
                "screen.starrailexpress.pause.route.standby",
                "screen.starrailexpress.pause.mode.standard",
                "screen.starrailexpress.pause.role.lobby_passenger",
                "screen.starrailexpress.pause.role.spectator",
                "screen.starrailexpress.pause.quick.roles",
                "screen.starrailexpress.pause.quick.routes",
                "screen.starrailexpress.pause.quick.settings",
                "screen.starrailexpress.pause.quick.config_center",
                "screen.starrailexpress.settings.subtitle",
                "screen.starrailexpress.client_utils.subtitle"
        };
        String[] locales = {
                "assets/starrailexpress/lang/zh_cn.json",
                "assets/starrailexpress/lang/zh_tw.json",
                "assets/starrailexpress/lang/en_us.json"
        };
        for (String loc : locales) {
            JsonObject json = readLangJson(loc);
            for (String key : keys) {
                assertTrue(json.has(key) && !json.get(key).getAsString().isBlank(),
                        "Missing or blank key '" + key + "' in " + loc);
            }
        }
    }

    private static boolean rectsIntersect(Rect a, Rect b) {
        return a.x() < b.right()
                && a.right() > b.x()
                && a.y() < b.bottom()
                && a.bottom() > b.y();
    }

    private static JsonObject readLangJson(String resourcePath) throws Exception {
        try (InputStream in = NocturnalPauseConsoleTest.class.getClassLoader().getResourceAsStream(resourcePath)) {
            assertNotNull(in, "Missing lang resource: " + resourcePath);
            try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        }
    }
}
