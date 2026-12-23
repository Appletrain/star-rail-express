// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.client.gui.SleeperModalChrome.ConfirmModalLayout;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.ListModalLayout;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.PlayerModalLayout;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.RoleFactionFilter;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.RoleModalLayout;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.ScrollController;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.TitledPlayerModalLayout;
import io.wifi.starrailexpress.client.util.PinYinUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SleeperModalChromeTest {

    @AfterEach
    void resetHooks() {
        SleeperModalChrome.setLowMotionSupplier(null);
        SleeperModalChrome.setLowMotionToggleHandler(null);
    }

    @Test
    void visualTokensMatchMidnightSleeperDossierSpec() {
        assertEquals(0x59000000, SleeperModalChrome.BACKDROP_DIM);
        assertEquals(0xF4121C32, SleeperModalChrome.LEATHER_TOP);
        assertEquals(0xF8090F1D, SleeperModalChrome.LEATHER_BOTTOM);
        assertEquals(0xFF070B16, SleeperModalChrome.HEADER_BG);
        assertEquals(26, SleeperModalChrome.HEADER_HEIGHT);
        assertEquals(6, SleeperModalChrome.MAIN_CHAMFER);
        assertEquals(0xFFD0A658, SleeperModalChrome.BRASS);
        assertEquals(0x668A6A35, SleeperModalChrome.BRASS_INNER);
        assertEquals(0xFFF4EAD2, SleeperModalChrome.TEXT_CHAMPAGNE);
        assertEquals(0xB0050811, SleeperModalChrome.SEARCH_WELL_BG);
        assertEquals(0xFFD0A658, SleeperModalChrome.SEARCH_BORDER_FOCUS);
        assertEquals(0xFFD96B6B, SleeperModalChrome.SEARCH_BORDER_EMPTY);
        assertEquals(44, SleeperModalChrome.PLAYER_CARD_W);
        assertEquals(54, SleeperModalChrome.PLAYER_CARD_H);
        assertEquals(24, SleeperModalChrome.PLAYER_FACE_SIZE);
        assertEquals(96, SleeperModalChrome.ROLE_STUB_W);
        assertEquals(28, SleeperModalChrome.ROLE_STUB_H);
        assertEquals(0xFF1A2849, SleeperModalChrome.ROLE_PAPER_TOP);
        assertEquals(0xFF101930, SleeperModalChrome.ROLE_PAPER_BOTTOM);
    }

    @Test
    void pinyinSearchSupportsChineseFullPinyinAndFirstLetterInitials() {
        assertEquals("ymj", PinYinUtils.toPinyinInitials("阴谋家"));
        assertEquals("jly", PinYinUtils.toPinyinInitials("记录员"));
        assertEquals("jf", PinYinUtils.toPinyinInitials("§6教父"));

        assertTrue(PinYinUtils.contains("阴谋", "阴谋家"));
        assertTrue(PinYinUtils.contains("yinmou", "阴谋家"));
        assertTrue(PinYinUtils.contains("YINMOUJIA", "阴谋家"));
        assertTrue(PinYinUtils.contains("ymj", "阴谋家"));
        assertTrue(PinYinUtils.contains("YMJ", "阴谋家"));

        assertTrue(PinYinUtils.matches("jly", "记录员"));
        assertTrue(PinYinUtils.matches("mike", "§eMike_Player"));
        assertTrue(PinYinUtils.matches("  ", "任意角色"));
        assertTrue(PinYinUtils.matches(null, "任意角色"));
        assertFalse(PinYinUtils.matches("xyz", "阴谋家", "noellesroles:conspirator"));
    }

    @Test
    void playerModalCentersUpToEightAndActivatesHalfPeekHorizontalViewportAboveEight() {
        int[][] resolutions = {{427, 240}, {480, 270}, {640, 336}, {683, 356}, {960, 540}};
        for (int[] res : resolutions) {
            int sw = res[0];
            int sh = res[1];

            for (int count : new int[]{1, 5, 8}) {
                PlayerModalLayout centered = SleeperModalChrome.solvePlayerModalLayout(sw, sh, count, true, false, false);
                assertFalse(centered.horizontalScroll(), count + " players must be centered without scrolling at " + sw + "x" + sh);
                assertEquals(0, centered.maxScrollX());
                assertTrue(centered.modal().x() >= 0 && centered.modal().right() <= sw);
                assertTrue(centered.modal().y() >= 0 && centered.modal().bottom() <= sh);
            }

            for (int count : new int[]{12, 24, 40}) {
                PlayerModalLayout scrolled = SleeperModalChrome.solvePlayerModalLayout(sw, sh, count, true, true, true);
                assertTrue(scrolled.horizontalScroll(), count + " players must enable horizontal scissor scroll at " + sw + "x" + sh);
                assertTrue(scrolled.maxScrollX() > 0, "Overflow players must produce positive horizontal scroll range");
                assertTrue(scrolled.modal().x() >= 0 && scrolled.modal().right() <= sw,
                        "Player modal width must fit screen at " + sw + "x" + sh);
                assertTrue(scrolled.modal().y() >= 0 && scrolled.modal().bottom() <= sh,
                        "Player modal height must fit screen at " + sw + "x" + sh);

                // Verify rightmost visible column naturally peeks inside the scissor viewport
                int peekIndex = scrolled.visibleWholeCols() * scrolled.rows();
                int peekX = scrolled.cardX(peekIndex, 0.0f);
                assertTrue(peekX < scrolled.viewport().right() && peekX + SleeperModalChrome.PLAYER_CARD_W > scrolled.viewport().right(),
                        "Next column card must partially peek at right viewport edge at " + sw + "x" + sh);
            }
        }
    }

    @Test
    void titledPlayerModalFitsAllResolutionsClearsHotbarAndCentersSubsets() {
        int[][] resolutions = {{427, 240}, {480, 270}, {640, 336}, {683, 356}, {960, 540}};
        for (int[] res : resolutions) {
            int sw = res[0];
            int sh = res[1];
            int safeBottom = sh - 28;

            for (int count : new int[]{1, 4, 5, 8, 9, 12, 24, 40}) {
                TitledPlayerModalLayout layout = SleeperModalChrome.solveTitledPlayerModalLayout(
                        sw, sh, count, true, false, false);
                assertTrue(layout.modal().x() >= 0 && layout.modal().right() <= sw,
                        "Titled modal width overflow for count=" + count + " at " + sw + "x" + sh);
                assertTrue(layout.modal().y() >= 18,
                        "Titled modal top < 18 (" + layout.modal().y() + ") for count=" + count + " at " + sw + "x" + sh);
                assertTrue(layout.modal().bottom() <= safeBottom,
                        "Titled modal bottom (" + layout.modal().bottom() + ") > " + safeBottom
                                + " for count=" + count + " at " + sw + "x" + sh);

                if (sh >= 245 && count <= 8) {
                    assertFalse(layout.horizontalScroll(),
                            "Count " + count + " should center without scroll at " + sw + "x" + sh);
                    assertEquals(0, layout.maxScrollX());
                }
                if (count > 8) {
                    assertTrue(layout.horizontalScroll(),
                            "Count " + count + " must activate horizontal scroll at " + sw + "x" + sh);
                    assertTrue(layout.maxScrollX() > 0);
                    int peekIndex = layout.visibleWholeCols() * layout.rows();
                    if (peekIndex < count) {
                        int peekX = layout.cardX(peekIndex, 0.0f);
                        assertTrue(peekX < layout.viewport().right()
                                        && peekX + layout.cardW() > layout.viewport().right(),
                                "Next titled column must half-peek at right edge for count=" + count + " at " + sw + "x" + sh);
                    }
                }
            }

            // Subset centering keeps outer modal anchored while centering filtered cards inside viewport
            TitledPlayerModalLayout anchor = SleeperModalChrome.solveTitledPlayerModalLayout(sw, sh, 16, true, false, false);
            TitledPlayerModalLayout sub = SleeperModalChrome.solveTitledPlayerModalLayout(sw, sh, 2, true, false, false);
            TitledPlayerModalLayout centered = anchor.withCenteredSubset(sub);
            assertEquals(anchor.modal(), centered.modal());
            assertFalse(centered.horizontalScroll());
            assertTrue(centered.cardX(0, 0.0f) >= anchor.viewport().x());
            assertTrue(centered.cardX(1, 0.0f) + centered.cardW() <= anchor.viewport().right());
            assertTrue(centered.cardY(0) >= anchor.viewport().y());
            assertTrue(centered.cardY(0) + centered.cardH() <= anchor.viewport().bottom());
        }
    }

    @Test
    void roleModalKeepsConstantCompactBoundsAcrossAllResolutionsAndRoleCounts() {
        int[][] resolutions = {{427, 240}, {480, 270}, {640, 336}, {683, 356}, {960, 540}};
        for (int[] res : resolutions) {
            int sw = res[0];
            int sh = res[1];
            RoleModalLayout layout = SleeperModalChrome.solveRoleModalLayout(sw, sh, 72, true, true, false, 4);
            assertTrue(layout.columns() >= 3 && layout.columns() <= 4,
                    "Role stub matrix must use 3~4 columns, got " + layout.columns() + " at " + sw + "x" + sh);
            assertEquals(4, layout.factionCapsules().size());
            assertTrue(layout.modal().x() >= 0 && layout.modal().right() <= sw);
            assertTrue(layout.modal().y() >= 0 && layout.modal().bottom() <= sh,
                    "Role modal height (" + layout.modal().bottom() + ") must never overflow screen height " + sh);
            assertTrue(layout.maxScrollY() > 0, "72 roles must engage vertical scissor scrolling");

            ListModalLayout listLayout = SleeperModalChrome.solveListModalLayout(sw, sh, 20, 20);
            assertTrue(listLayout.modal().bottom() <= sh);
            assertNotNull(listLayout.searchWell());

            ConfirmModalLayout confirmLayout = SleeperModalChrome.solveConfirmModalLayout(sw, sh);
            assertTrue(confirmLayout.modal().bottom() <= sh);
        }
    }

    @Test
    void scrollControllerDampsSmoothlyAndSnapsImmediatelyInLowMotion() {
        ScrollController sc = new ScrollController();
        sc.update(1000L, 300.0f, false, 50.0f);
        assertTrue(sc.scrollBy(-1.0, 90.0f, 300.0f, 1000L));
        assertEquals(90.0f, sc.target(), 0.01f);

        sc.update(1016L, 300.0f, false, 50.0f);
        assertTrue(sc.offset() > 0.0f && sc.offset() < 90.0f, "Standard mode must interpolate smoothly");

        // After 120ms idle, proximity snap nudges target toward nearest 50px multiple (100px)
        for (long t = 1130L; t <= 1500L; t += 16L) {
            sc.update(t, 300.0f, false, 50.0f);
        }
        assertEquals(100.0f, sc.offset(), 0.6f);

        // Low-motion F6 mode snaps instantaneously and ignores GLFW_REPEAT
        AtomicBoolean toggled = new AtomicBoolean(false);
        SleeperModalChrome.setLowMotionSupplier(() -> true);
        SleeperModalChrome.setLowMotionToggleHandler(() -> toggled.set(!toggled.get()));
        assertTrue(SleeperModalChrome.isLowMotion());
        assertTrue(SleeperModalChrome.handleGlobalHotkeys(GLFW.GLFW_KEY_F6));
        assertTrue(toggled.get());
        int prevAction = io.wifi.starrailexpress.client.util.ClientKeyEdgeGuard.pushKeyEventAction(GLFW.GLFW_REPEAT);
        try {
            assertTrue(SleeperModalChrome.handleGlobalHotkeys(GLFW.GLFW_KEY_F6));
            assertTrue(toggled.get(), "GLFW_REPEAT must not flip F6 low-motion mode back");
        } finally {
            io.wifi.starrailexpress.client.util.ClientKeyEdgeGuard.popKeyEventAction(prevAction);
        }

        sc.scrollBy(-1.0, 100.0f, 300.0f, 2000L);
        sc.update(2016L, 300.0f, true, 50.0f);
        assertEquals(sc.target(), sc.offset(), 0.001f);
    }

    @Test
    void gridFocusNavigatorHandlesRowMajorAndColumnMajorDirections() {
        assertEquals(0, SleeperModalChrome.moveGridFocus(-1, 10, 4, GLFW.GLFW_KEY_DOWN, false));
        assertEquals(4, SleeperModalChrome.moveGridFocus(0, 10, 4, GLFW.GLFW_KEY_DOWN, false));
        assertEquals(5, SleeperModalChrome.moveGridFocus(4, 10, 4, GLFW.GLFW_KEY_RIGHT, false));
        assertEquals(9, SleeperModalChrome.moveGridFocus(5, 10, 4, GLFW.GLFW_KEY_END, false));

        // Column-major 2-row horizontal player strip: RIGHT advances by 2 (next column), DOWN advances by 1
        assertEquals(2, SleeperModalChrome.moveGridFocus(0, 12, 2, GLFW.GLFW_KEY_RIGHT, true));
        assertEquals(1, SleeperModalChrome.moveGridFocus(0, 12, 2, GLFW.GLFW_KEY_DOWN, true));
        assertEquals(RoleFactionFilter.PASSENGER, RoleFactionFilter.ALL.next());
    }

    @Test
    void targetScreensEliminateVanillaPaginationAndStoneButtonsInBytecode() throws Exception {
        String[] screenClasses = {
                "org/agmas/noellesroles/client/screen/ConspiratorScreen.class",
                "org/agmas/noellesroles/client/screen/GuessRoleScreen.class",
                "org/agmas/noellesroles/client/screen/RecorderScreen.class",
                "org/agmas/noellesroles/client/screen/CourierPlayerSelectScreen.class",
                "org/agmas/noellesroles/client/screen/MercenaryContractScreen.class",
                "org/agmas/noellesroles/client/screen/GodfatherRecruitScreen.class"
        };
        ClassLoader cl = SleeperModalChrome.class.getClassLoader();
        for (String res : screenClasses) {
            byte[] bytes;
            try (InputStream in = cl.getResourceAsStream(res)) {
                assertNotNull(in, "Missing compiled class " + res);
                bytes = in.readAllBytes();
            }
            String latin1 = new String(bytes, StandardCharsets.ISO_8859_1);
            assertTrue(latin1.contains("SleeperModalChrome"), res + " must integrate SleeperModalChrome");
            assertFalse(latin1.contains("Button$Builder"), res + " must not instantiate vanilla stone Button.builder");
            assertFalse(latin1.contains("prev_page"), res + " must remove legacy prev_page pagination button");
            assertFalse(latin1.contains("next_page"), res + " must remove legacy next_page pagination button");
        }
    }
}
