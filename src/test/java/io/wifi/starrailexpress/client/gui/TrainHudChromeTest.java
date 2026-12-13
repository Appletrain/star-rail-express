// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrainHudChromeTest {

    @Test
    void tokensMatchSleeperTrainDesignSystem() {
        assertEquals(0xE6131F35, TrainHudChrome.SURFACE_TOP);
        assertEquals(0xEE0A1120, TrainHudChrome.SURFACE_BOTTOM);
        assertEquals(0xFFF4D894, TrainHudChrome.BRASS_HI);
        assertEquals(0xFFD0A658, TrainHudChrome.BRASS);
        assertEquals(0xFF8A6A35, TrainHudChrome.BRASS_DIM);
        assertEquals(0xFF4A3B22, TrainHudChrome.BRASS_DARK);
        assertEquals(0xFFF4EAD2, TrainHudChrome.TEXT_PRIMARY);
        assertEquals(0xFFA3B4DA, TrainHudChrome.TEXT_SECONDARY);
        assertEquals(0xFF8E8575, TrainHudChrome.TEXT_MUTED);
        assertEquals(0xFF63C795, TrainHudChrome.STATE_SAFE);
        assertEquals(0xFFE6A945, TrainHudChrome.STATE_WARN);
        assertEquals(0xFFE86A64, TrainHudChrome.STATE_DANGER);
        assertEquals(0xFF7CC6E8, TrainHudChrome.STATE_FROZEN);
    }

    @Test
    void rollingBalanceModelAvoidsFloatDecimalPhantomDigits() {
        TrainHudChrome.RollingBalanceModel model = new TrainHudChrome.RollingBalanceModel();
        model.setTarget(0f);
        assertEquals(1, model.activeDigitCount());

        model.setTarget(325f);
        assertEquals(3, model.activeDigitCount());

        model.setTarget(1000f);
        for (int i = 0; i < 40; i++) {
            model.update();
        }
        assertEquals(4, model.activeDigitCount());

        model.setTarget(5f);
        for (int i = 0; i < 60; i++) {
            model.update();
        }
        assertEquals(1, model.activeDigitCount());
    }

    @Test
    void hudAndInventoryStoreRenderersShareUnifiedBalanceState() {
        assertSame(HudStoreRenderer.view.model(), StoreRenderer.view.model(),
                "HudStoreRenderer and StoreRenderer must share unified RollingBalanceModel so opening inventory never re-rolls from zero");
        HudStoreRenderer.view.setTarget(325f);
        assertEquals(325f, StoreRenderer.view.getTarget(), 0.001f);
    }

    @Test
    void topCenterVerticalFlowPreventsClockSafeTimeAndStatusBarCollision() {
        TrainHudChrome.topCenterBottomY = -1;
        TrainHudChrome.beginTopCenterTick();
        assertEquals(8, TrainHudChrome.getTickTopCursorY());

        // Departure clock occupies y = 0..21 and advances cursor to 25
        TrainHudChrome.markTopClockRendered(25);
        assertEquals(25, TrainHudChrome.getTickTopCursorY());

        // Safe time capsule occupies y = 25..39 (height 14) and advances cursor to 40
        TrainHudChrome.advanceTickTopCursorY(40);
        TrainHudChrome.commitTopCenterTick();

        int firstBarY = TrainHudChrome.resolveStatusBarStartY(null);
        assertTrue(firstBarY >= 43, "StatusBarHUD must start strictly below SAFE_TIME capsule (25..39)");
    }

    @Test
    void signalProgressColorInterpolatesWithoutCyberNeonGreen() {
        int start = TrainHudChrome.signalProgressColor(0.0f);
        int mid = TrainHudChrome.signalProgressColor(0.5f);
        int end = TrainHudChrome.signalProgressColor(1.0f);

        assertEquals(TrainHudChrome.BRASS, start);
        assertEquals(TrainHudChrome.STATE_WARN, mid);
        assertEquals(TrainHudChrome.STATE_DANGER, end);
        assertNotEquals(0xFF00FF00, start);
        assertNotEquals(0xFF00FF00, mid);
    }

    @Test
    void topRightUnifiedStatusStripUsesLowContrastTokensAndDefaultsExpanded() throws Exception {
        int topAlpha = (TrainHudChrome.STATUS_STRIP_TOP >>> 24) & 0xFF;
        int botAlpha = (TrainHudChrome.STATUS_STRIP_BOTTOM >>> 24) & 0xFF;
        int borderAlpha = (TrainHudChrome.STATUS_STRIP_BORDER >>> 24) & 0xFF;

        assertTrue(topAlpha >= 0x80 && topAlpha <= 0xA8, "Top-right status strip top alpha should be soft ~55%");
        assertTrue(botAlpha >= 0x8C && botAlpha <= 0xAE, "Top-right status strip bottom alpha should be soft ~62%");
        assertTrue(borderAlpha <= 0x80, "Top-right status strip border must stay subtle 1px antique bronze");
        assertEquals(0x8A6A35, TrainHudChrome.STATUS_STRIP_BORDER & 0x00FFFFFF);

        assertNoellesrolesHelpDefaultsExpandedAndOmitsDeathVtInBytecode();
        assertCommonHudRendersCollapsedHelpHintInBytecode();
        assertNoWatermarkLiteralsInHudBytecode();
        assertInGameHudFramelessCoinOnlyAndInventoryFramedWithModeInBytecode();
        assertTopCenterTimeRendererFramelessInBytecode();

        org.agmas.noellesroles.client.screen.RoleIntroScreenRegistry.setSuppressDefaultInventoryIntroOverlay(true);
        assertTrue(org.agmas.noellesroles.client.screen.RoleIntroScreenRegistry.isDefaultInventoryIntroOverlaySuppressed());
        org.agmas.noellesroles.client.screen.RoleIntroScreenRegistry.setSuppressDefaultInventoryIntroOverlay(false);

        assertEquals("Orient Express",
                TrainHudChrome.extractShortLabel(net.minecraft.network.chat.Component.literal("Map: Orient Express")));
        assertEquals("东方快车",
                TrainHudChrome.extractShortLabel(net.minecraft.network.chat.Component.literal("地图：东方快车")));
        assertEquals("谋杀模式 · map2", TrainHudChrome.formatMatchHeader("谋杀模式", "map2"));
        assertEquals("谋杀模式", TrainHudChrome.formatMatchHeader("谋杀模式", " "));
        assertEquals("map2", TrainHudChrome.formatMatchHeader(null, "map2"));
        org.junit.jupiter.api.Assertions.assertNull(TrainHudChrome.formatMatchHeader(" ", null));
    }

    private static void assertInGameHudFramelessCoinOnlyAndInventoryFramedWithModeInBytecode() throws Exception {
        try (var in = TrainHudChromeTest.class.getClassLoader()
                .getResourceAsStream("io/wifi/starrailexpress/client/gui/TrainHudChrome.class")) {
            org.junit.jupiter.api.Assertions.assertNotNull(in, "TrainHudChrome.class must exist on classpath");
            org.objectweb.asm.tree.ClassNode cn = new org.objectweb.asm.tree.ClassNode();
            new org.objectweb.asm.ClassReader(in).accept(cn, 0);
            boolean checkedInGameStrip = false;
            boolean checkedInventoryPlaque = false;
            for (org.objectweb.asm.tree.MethodNode mn : cn.methods) {
                if ("renderUnifiedTopRightStatusStrip".equals(mn.name)) {
                    checkedInGameStrip = true;
                    for (var insn = mn.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                        if (insn instanceof org.objectweb.asm.tree.MethodInsnNode min) {
                            org.junit.jupiter.api.Assertions.assertNotEquals(
                                    "drawChamferPlaque",
                                    min.name,
                                    "In-game top-right HUD must NOT render decorative background plaque");
                        }
                    }
                } else if ("renderInventoryTopRightPlaque".equals(mn.name)) {
                    checkedInventoryPlaque = true;
                    boolean drawsPlaque = false;
                    for (var insn = mn.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                        if (insn instanceof org.objectweb.asm.tree.MethodInsnNode min
                                && "drawChamferPlaque".equals(min.name)) {
                            drawsPlaque = true;
                            break;
                        }
                    }
                    assertTrue(drawsPlaque, "Inventory top-right plaque must render decorative chamfer background");
                }
            }
            assertTrue(checkedInGameStrip, "renderUnifiedTopRightStatusStrip must exist");
            assertTrue(checkedInventoryPlaque, "renderInventoryTopRightPlaque must exist");
        }

        try (var in = TrainHudChromeTest.class.getClassLoader()
                .getResourceAsStream("io/wifi/starrailexpress/client/gui/StoreRenderer.class")) {
            org.junit.jupiter.api.Assertions.assertNotNull(in, "StoreRenderer.class must exist on classpath");
            org.objectweb.asm.tree.ClassNode cn = new org.objectweb.asm.tree.ClassNode();
            new org.objectweb.asm.ClassReader(in).accept(cn, 0);
            boolean resolvesHeader = false;
            boolean rendersInventoryPlaque = false;
            for (org.objectweb.asm.tree.MethodNode mn : cn.methods) {
                if (!"renderHud".equals(mn.name)) {
                    continue;
                }
                for (var insn = mn.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn instanceof org.objectweb.asm.tree.MethodInsnNode min) {
                        if ("resolveActiveMatchHeader".equals(min.name)) {
                            resolvesHeader = true;
                        } else if ("renderInventoryTopRightPlaque".equals(min.name)) {
                            rendersInventoryPlaque = true;
                        }
                    }
                }
            }
            assertTrue(resolvesHeader, "StoreRenderer.renderHud must resolve match mode header when inventory is open");
            assertTrue(rendersInventoryPlaque, "StoreRenderer.renderHud must draw the framed mode+coin plaque in inventory");
        }
    }

    private static void assertTopCenterTimeRendererFramelessInBytecode() throws Exception {
        try (var in = TrainHudChromeTest.class.getClassLoader()
                .getResourceAsStream("io/wifi/starrailexpress/client/gui/TimeRenderer.class")) {
            org.junit.jupiter.api.Assertions.assertNotNull(in, "TimeRenderer.class must exist on classpath");
            org.objectweb.asm.tree.ClassNode cn = new org.objectweb.asm.tree.ClassNode();
            new org.objectweb.asm.ClassReader(in).accept(cn, 0);
            boolean checkedRenderHud = false;
            boolean marksTopClockFlow = false;
            for (org.objectweb.asm.tree.MethodNode mn : cn.methods) {
                if (!"renderHud".equals(mn.name)) {
                    continue;
                }
                checkedRenderHud = true;
                for (var insn = mn.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn instanceof org.objectweb.asm.tree.MethodInsnNode min) {
                        org.junit.jupiter.api.Assertions.assertNotEquals(
                                "drawHangingDepartureClock",
                                min.name,
                                "Top-center in-game TimeRenderer must NOT render decorative hanging clock background plaque");
                        if ("markTopClockRendered".equals(min.name)) {
                            marksTopClockFlow = true;
                        }
                    }
                }
            }
            assertTrue(checkedRenderHud, "TimeRenderer.renderHud must exist");
            assertTrue(marksTopClockFlow, "TimeRenderer.renderHud must advance top-center vertical flow cursor");
        }
    }

    private static void assertNoellesrolesHelpDefaultsExpandedAndOmitsDeathVtInBytecode() throws Exception {
        try (var in = TrainHudChromeTest.class.getClassLoader()
                .getResourceAsStream("org/agmas/noellesroles/client/NoellesrolesClient.class")) {
            org.junit.jupiter.api.Assertions.assertNotNull(in, "NoellesrolesClient.class must exist on classpath");
            org.objectweb.asm.tree.ClassNode cn = new org.objectweb.asm.tree.ClassNode();
            new org.objectweb.asm.ClassReader(in).accept(cn, 0);
            boolean foundExpandedInit = false;
            for (org.objectweb.asm.tree.MethodNode mn : cn.methods) {
                if ("<clinit>".equals(mn.name)) {
                    for (var insn = mn.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                        if (insn instanceof org.objectweb.asm.tree.FieldInsnNode fin
                                && fin.getOpcode() == org.objectweb.asm.Opcodes.PUTSTATIC
                                && "isShowHelpDisplay".equals(fin.name)) {
                            var prev = fin.getPrevious();
                            while (prev != null && prev.getOpcode() < 0) {
                                prev = prev.getPrevious();
                            }
                            org.junit.jupiter.api.Assertions.assertNotNull(prev);
                            assertEquals(org.objectweb.asm.Opcodes.ICONST_1, prev.getOpcode(),
                                    "NoellesrolesClient.isShowHelpDisplay must initialize to true (ICONST_1)");
                            foundExpandedInit = true;
                        }
                    }
                }
                for (var insn = mn.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn instanceof org.objectweb.asm.tree.LdcInsnNode ldc && ldc.cst instanceof String s) {
                        org.junit.jupiter.api.Assertions.assertNotEquals(
                                "message.tip.for_death_vt",
                                s,
                                "Top-right HUD must not emit /vt_mode death voice tip");
                    }
                }
            }
            assertTrue(foundExpandedInit, "NoellesrolesClient.<clinit> must initialize isShowHelpDisplay");
        }
    }

    private static void assertCommonHudRendersCollapsedHelpHintInBytecode() throws Exception {
        try (var in = TrainHudChromeTest.class.getClassLoader()
                .getResourceAsStream("org/agmas/noellesroles/client/hud/CommonClientHudRenderer.class")) {
            org.junit.jupiter.api.Assertions.assertNotNull(in, "CommonClientHudRenderer.class must exist on classpath");
            org.objectweb.asm.tree.ClassNode cn = new org.objectweb.asm.tree.ClassNode();
            new org.objectweb.asm.ClassReader(in).accept(cn, 0);
            boolean readsFoldTip = false;
            boolean readsShowTip = false;
            for (org.objectweb.asm.tree.MethodNode mn : cn.methods) {
                if (!"renderMessagesBelowMoney".equals(mn.name)) {
                    continue;
                }
                for (var insn = mn.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn instanceof org.objectweb.asm.tree.FieldInsnNode fin
                            && fin.getOpcode() == org.objectweb.asm.Opcodes.GETSTATIC) {
                        if ("foldHelpDisplayTip".equals(fin.name)) {
                            readsFoldTip = true;
                        } else if ("showHelpDisplayTip".equals(fin.name)) {
                            readsShowTip = true;
                        }
                    }
                }
            }
            assertTrue(readsFoldTip, "CommonClientHudRenderer.renderMessagesBelowMoney must emit foldHelpDisplayTip when expanded");
            assertTrue(readsShowTip, "CommonClientHudRenderer.renderMessagesBelowMoney must emit showHelpDisplayTip when collapsed");
        }
    }

    private static void assertNoWatermarkLiteralsInHudBytecode() throws Exception {
        try (var in = TrainHudChromeTest.class.getClassLoader()
                .getResourceAsStream("io/wifi/starrailexpress/client/gui/RoundTextRenderer.class")) {
            org.junit.jupiter.api.Assertions.assertNotNull(in, "RoundTextRenderer.class must exist on classpath");
            org.objectweb.asm.tree.ClassNode cn = new org.objectweb.asm.tree.ClassNode();
            new org.objectweb.asm.ClassReader(in).accept(cn, 0);
            for (org.objectweb.asm.tree.MethodNode mn : cn.methods) {
                for (var insn = mn.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn instanceof org.objectweb.asm.tree.LdcInsnNode ldc && ldc.cst instanceof String s) {
                        org.junit.jupiter.api.Assertions.assertFalse(
                                s.contains("catmoon-train") || s.contains("Copyright"),
                                "RoundTextRenderer must not emit legacy copyright watermark literal: " + s);
                    }
                }
            }
        }
    }
}
