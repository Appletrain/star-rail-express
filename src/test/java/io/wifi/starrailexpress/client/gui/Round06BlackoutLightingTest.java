// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.client.gui.NocturnalBlackoutLighting.FallbackChoreography;
import io.wifi.starrailexpress.client.gui.NocturnalBlackoutLighting.Phase;
import io.wifi.starrailexpress.client.gui.TrainHudChrome.KeyPromptLayout;
import io.wifi.starrailexpress.client.gui.TrainHudChrome.KeyPromptParts;
import org.agmas.noellesroles.client.TimeStopShader;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Round06BlackoutLightingTest {

    @AfterEach
    void cleanupClientBlackoutState() {
        SleeperModalChrome.setLowMotionSupplier(null);
        TimeRenderer.setAuditForceClockVisible(false);
        NocturnalBlackoutLighting.reset();
        TrainHudChrome.resetEmergencyBlackoutState();
    }

    @Test
    void trainHudChromeCompileTimeConstantsStay100PercentUnchanged() {
        assertEquals(0xE6131F35, TrainHudChrome.SURFACE_TOP);
        assertEquals(0xEE0A1120, TrainHudChrome.SURFACE_BOTTOM);
        assertEquals(0xB8131F35, TrainHudChrome.SURFACE_SUB_TOP);
        assertEquals(0xC80A1120, TrainHudChrome.SURFACE_SUB_BOTTOM);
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
        assertEquals(0x8C121D31, TrainHudChrome.STATUS_STRIP_TOP);
        assertEquals(0xA0090F1C, TrainHudChrome.STATUS_STRIP_BOTTOM);
        assertEquals(0x788A6A35, TrainHudChrome.STATUS_STRIP_BORDER);
    }

    @Test
    void trainHudChromeOxidizesToEmergencyColdBronzeAndOxidizesHotbarSelection() {
        TrainHudChrome.resetEmergencyBlackoutState();
        assertEquals(0.0f, TrainHudChrome.getEmergencyBlackoutBlend(), 1.0e-5f);
        assertEquals(0.0f, TrainHudChrome.getReignitionSheenProgress(), 1.0e-5f);
        assertFalse(TrainHudChrome.isHunterNightVisionMode());
        assertEquals(TrainHudChrome.SURFACE_TOP, TrainHudChrome.activeSurfaceTop());
        assertEquals(TrainHudChrome.BRASS_HI, TrainHudChrome.activeBrassHi());
        assertEquals(TrainHudChrome.BRASS, TrainHudChrome.activeBrass());
        assertEquals(TrainHudChrome.BRASS_HI, TrainHudChrome.activeSelectionBrassHi());
        assertEquals(TrainHudChrome.BRASS, TrainHudChrome.activeSelectionBrass());
        assertEquals(0, TrainHudChrome.activeEmergencyCornerAccent());

        // Below 0.25 threshold: corner rivets stay suppressed
        TrainHudChrome.setEmergencyBlackoutState(0.20f, 0.0f, false);
        assertEquals(0, TrainHudChrome.activeEmergencyCornerAccent());

        // Full passenger blackout: deep abyssal leather + cold oxidized emergency bronze + warm antique selection bronze
        TrainHudChrome.setEmergencyBlackoutState(1.0f, 0.0f, false);
        assertEquals(0xEC090E1A, TrainHudChrome.activeSurfaceTop());
        assertEquals(0xF4050810, TrainHudChrome.activeSurfaceBottom());
        assertEquals(0xFF826A40, TrainHudChrome.activeBrassHi());
        assertEquals(0xFF5C4928, TrainHudChrome.activeBrass());
        assertEquals(0xFF3A2D18, TrainHudChrome.activeBrassDim());
        assertEquals(0xFF241B0E, TrainHudChrome.activeBrassDark());
        assertEquals(0xFF9E7838, TrainHudChrome.activeSelectionBrassHi());
        assertEquals(0xFF6B5024, TrainHudChrome.activeSelectionBrass());
        assertEquals(0xFFB83A38, TrainHudChrome.activeEmergencyCornerAccent());

        // Full hunter / killer night-vision blackout: cold hunter cyan-silver rivets + slate-tinted selection bronze
        TrainHudChrome.setEmergencyBlackoutState(1.0f, 0.0f, true);
        assertTrue(TrainHudChrome.isHunterNightVisionMode());
        assertEquals(0xFF8EB8C8, TrainHudChrome.activeEmergencyCornerAccent());
        assertNotEquals(0xFF9E7838, TrainHudChrome.activeSelectionBrassHi());

        // Partial blackout (>= 0.25f) scales corner accent alpha by blackoutBlend
        TrainHudChrome.setEmergencyBlackoutState(0.50f, 0.0f, true);
        int halfHunter = TrainHudChrome.activeEmergencyCornerAccent();
        assertEquals(0x8EB8C8, halfHunter & 0x00FFFFFF);
        int alpha = (halfHunter >>> 24) & 0xFF;
        assertTrue(alpha >= 126 && alpha <= 129, "Half-blend corner accent alpha should scale ~0.5 * 255, got " + alpha);

        // Act 3 ballast re-ignition sheen suppressed immediately under F6 low-motion
        TrainHudChrome.setEmergencyBlackoutState(0.15f, 0.55f, false);
        assertEquals(0.55f, TrainHudChrome.getReignitionSheenProgress(), 1.0e-4f);
        SleeperModalChrome.setLowMotionSupplier(() -> true);
        assertEquals(0.0f, TrainHudChrome.getReignitionSheenProgress(), 1.0e-5f);
    }

    @Test
    void multiCharacterKeycapPillSizesDynamicallyWithFourPixelGapAndZeroOverlap() {
        // Simulated font width: CJK char = 9px, ASCII char = 6px, space = 4px
        ToIntFunction<String> mockWidth = s -> {
            int w = 0;
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                w += (c > 127) ? 9 : (c == ' ' ? 4 : 6);
            }
            return w;
        };

        // 1) zh_cn "杀手直觉切换 %s" with multi-char "左Alt"
        KeyPromptParts zhKiller = TrainHudChrome.splitKeyTemplate("杀手直觉切换 %s", "左Alt");
        assertNotNull(zhKiller);
        assertEquals("杀手直觉切换", zhKiller.prefix());
        assertEquals("左Alt", zhKiller.keyText());
        assertEquals("", zhKiller.suffix());

        int rightEdge = 632; // 640 - 8
        KeyPromptLayout zhLayout = TrainHudChrome.computeRightAlignedKeyPromptLayout(
                rightEdge, zhKiller.prefix(), zhKiller.keyText(), zhKiller.suffix(), mockWidth);
        int expectedKeyW = mockWidth.applyAsInt("左Alt"); // 9 + 6 + 6 + 6 = 27
        assertEquals(expectedKeyW + 6, zhLayout.pillW(), "Keycap pill must dynamically size to font.width(keyText) + 6");
        assertEquals(rightEdge, zhLayout.pillX() + zhLayout.pillW(), "Trailing keycap pill must flush-align to rightEdge");
        assertEquals(zhLayout.pillX() - 4, zhLayout.prefixX() + zhLayout.prefixW(),
                "Prompt label must sit strictly 4px to the left of keycap pill with zero overlap");
        assertTrue(zhLayout.keyTextX() >= zhLayout.pillX() + 3
                        && zhLayout.keyTextX() + zhLayout.keyTextW() <= zhLayout.pillX() + zhLayout.pillW() - 3,
                "Key text must stay centered inside keycap pill with 3px padding on both sides");

        // 2) en_us "Press %s to toggle Killer Instinct" with multi-word "Left Alt"
        KeyPromptParts enKiller = TrainHudChrome.splitKeyTemplate("Press %s to toggle Killer Instinct", "Left Alt");
        assertNotNull(enKiller);
        assertEquals("Press", enKiller.prefix());
        assertEquals("Left Alt", enKiller.keyText());
        assertEquals("to toggle Killer Instinct", enKiller.suffix());

        KeyPromptLayout enLayout = TrainHudChrome.computeRightAlignedKeyPromptLayout(
                rightEdge, enKiller.prefix(), enKiller.keyText(), enKiller.suffix(), mockWidth);
        assertEquals(mockWidth.applyAsInt("Left Alt") + 6, enLayout.pillW());
        assertEquals(enLayout.suffixX() - 4, enLayout.pillX() + enLayout.pillW(),
                "Keycap pill must keep 4px gap before suffix text");
        assertEquals(enLayout.pillX() - 4, enLayout.prefixX() + enLayout.prefixW(),
                "Prefix text must keep 4px gap before keycap pill");

        // 3) zh_cn "按下 %s 折叠帮助信息" with single-char "H"
        KeyPromptParts foldTip = TrainHudChrome.splitKeyTemplate("按下 %s 折叠帮助信息", "H");
        assertNotNull(foldTip);
        KeyPromptLayout foldLayout = TrainHudChrome.computeRightAlignedKeyPromptLayout(
                rightEdge, foldTip.prefix(), foldTip.keyText(), foldTip.suffix(), mockWidth);
        assertEquals(mockWidth.applyAsInt("H") + 6, foldLayout.pillW());
        assertEquals(foldLayout.suffixX() - 4, foldLayout.pillX() + foldLayout.pillW());
        assertEquals(foldLayout.pillX() - 4, foldLayout.prefixX() + foldLayout.prefixW());
    }

    @Test
    void timeRendererHarmonizesNormalClockTypographyWithBlackoutAndPreservesSemanticStates() {
        assertEquals(TrainHudChrome.TEXT_PRIMARY,
                TimeRenderer.resolveClockDigitColor(TrainHudChrome.TEXT_PRIMARY, false, 0.0f));
        assertEquals(0xFFD2C3A3,
                TimeRenderer.resolveClockDigitColor(TrainHudChrome.TEXT_PRIMARY, false, 1.0f));
        assertEquals(TrainHudChrome.STATE_FROZEN,
                TimeRenderer.resolveClockDigitColor(TrainHudChrome.TEXT_PRIMARY, true, 1.0f));
        assertEquals(TrainHudChrome.STATE_DANGER,
                TimeRenderer.resolveClockDigitColor(TrainHudChrome.STATE_DANGER, false, 1.0f));

        assertEquals(TrainHudChrome.BRASS_HI, TimeRenderer.resolveClockColonColor(false, 0.0f));
        assertEquals(TimeRenderer.EMERGENCY_CLOCK_COLON, TimeRenderer.resolveClockColonColor(false, 1.0f));
        assertEquals(TrainHudChrome.STATE_FROZEN, TimeRenderer.resolveClockColonColor(true, 1.0f));

        assertFalse(TimeRenderer.isAuditForceClockVisible());
        TimeRenderer.setAuditForceClockVisible(true);
        assertTrue(TimeRenderer.isAuditForceClockVisible());
    }

    @Test
    void lightmapGradingEnforcesPhotosensitiveLuminanceBoundsAndZeroWhiteFlash() {
        Vector3f midWhite = new Vector3f(0.60f, 0.60f, 0.60f);
        float lum0 = NocturnalBlackoutLighting.luminance(midWhite.x, midWhite.y, midWhite.z);
        NocturnalBlackoutLighting.gradeLightmapRgb(midWhite, 0.25f, 0.85f, 0.0f, false, false);
        float lum1 = NocturnalBlackoutLighting.luminance(midWhite.x, midWhite.y, midWhite.z);
        assertTrue(midWhite.x > midWhite.z, "Act 1 tungsten collapse must shift warm 2700K amber (R > B)");
        assertTrue(lum1 <= lum0 + 1.0e-5f, "Act 1 must never exceed pre-collapse luminance ceiling (zero flash)");

        float[] samples = {0.0f, 0.08f, 0.25f, 0.55f, 0.80f, 1.0f};
        for (float r : samples) {
            for (float g : samples) {
                for (float b : samples) {
                    float baseLum = NocturnalBlackoutLighting.luminance(r, g, b);

                    Vector3f act1 = new Vector3f(r, g, b);
                    NocturnalBlackoutLighting.gradeLightmapRgb(act1, 0.35f, 1.0f, 0.0f, false, false);
                    assertRgbInUnitCube(act1);
                    float act1Lum = NocturnalBlackoutLighting.luminance(act1.x, act1.y, act1.z);
                    assertTrue(act1Lum <= baseLum + 1.0e-4f,
                            "Act 1 luminance exceeded base ceiling for (" + r + "," + g + "," + b + ")");

                    Vector3f act2Passenger = new Vector3f(r, g, b);
                    NocturnalBlackoutLighting.gradeLightmapRgb(act2Passenger, 1.0f, 0.0f, 0.0f, false, false);
                    assertRgbInUnitCube(act2Passenger);
                    float act2Lum = NocturnalBlackoutLighting.luminance(act2Passenger.x, act2Passenger.y, act2Passenger.z);
                    assertTrue(act2Lum <= baseLum + 1.0e-4f,
                            "Act 2 passenger luminance exceeded base ceiling for (" + r + "," + g + "," + b + ")");

                    Vector3f act3Surge = new Vector3f(r, g, b);
                    NocturnalBlackoutLighting.gradeLightmapRgb(act3Surge, 0.1f, 0.0f, 1.0f, false, false);
                    assertRgbInUnitCube(act3Surge);
                }
            }
        }

        Vector3f pitchDark = new Vector3f(0.0f, 0.0f, 0.0f);
        NocturnalBlackoutLighting.gradeLightmapRgb(pitchDark, 1.0f, 0.5f, 0.5f, false, false);
        assertEquals(0.0f, pitchDark.x, 1.0e-6f);
        assertEquals(0.0f, pitchDark.y, 1.0e-6f);
        assertEquals(0.0f, pitchDark.z, 1.0e-6f);

        Vector3f dimAmbient = new Vector3f(0.20f, 0.20f, 0.20f);
        NocturnalBlackoutLighting.gradeLightmapRgb(dimAmbient, 1.0f, 0.0f, 0.0f, false, false);
        assertTrue(dimAmbient.z > dimAmbient.x, "Passenger Act 2 dim ambient should shift toward cold nocturnal indigo (B > R)");

        Vector3f hunterNv = new Vector3f(0.80f, 0.80f, 0.80f);
        NocturnalBlackoutLighting.gradeLightmapRgb(hunterNv, 1.0f, 0.0f, 0.0f, true, false);
        assertEquals(0.74f, hunterNv.x, 1.0e-3f);
        assertEquals(0.86f, hunterNv.y, 1.0e-3f);
        assertEquals(0.93f, hunterNv.z, 1.0e-3f);

        Vector3f normalMotion = new Vector3f(0.50f, 0.50f, 0.50f);
        Vector3f lowMotion = new Vector3f(0.50f, 0.50f, 0.50f);
        NocturnalBlackoutLighting.gradeLightmapRgb(normalMotion, 0.0f, 0.0f, 1.0f, false, false);
        NocturnalBlackoutLighting.gradeLightmapRgb(lowMotion, 0.0f, 0.0f, 1.0f, false, true);
        assertTrue(normalMotion.x > 0.525f && normalMotion.x > normalMotion.z,
                "Normal-motion Act 3 should apply warm 2700K ballast surge");
        assertEquals(0.50f, lowMotion.x, 1.0e-6f);
        assertEquals(0.50f, lowMotion.y, 1.0e-6f);
        assertEquals(0.50f, lowMotion.z, 1.0e-6f);
    }

    @Test
    void fallbackChoreographyExecutesThreeActsAndGuaranteesF6MonotonicSafety() {
        FallbackChoreography choreo = new FallbackChoreography();
        choreo.step(false, false, 0.016f, false);
        assertEquals(Phase.IDLE, choreo.phase());
        assertEquals(0.0f, choreo.blackoutBlend(), 1.0e-5f);

        choreo.step(true, false, 0.15f, false);
        assertEquals(Phase.ACT1_COLLAPSE, choreo.phase());
        assertTrue(choreo.act1FilamentAmberPulse() > 0.30f);
        assertTrue(choreo.blackoutBlend() > 0.0f && choreo.blackoutBlend() < 1.0f);

        for (int i = 0; i < 5; i++) {
            choreo.step(true, false, 0.08f, false);
        }
        assertEquals(Phase.ACT2_SUSTAINED, choreo.phase());
        assertEquals(1.0f, choreo.blackoutBlend(), 1.0e-5f);
        assertEquals(0.0f, choreo.act1FilamentAmberPulse(), 1.0e-5f);

        choreo.step(false, false, 0.10f, false);
        assertEquals(Phase.ACT3_REIGNITION, choreo.phase());
        assertTrue(choreo.act3BallastSurge() > 0.25f);
        assertTrue(choreo.reignitionSheenProgress() >= 0.01f && choreo.reignitionSheenProgress() <= 0.99f);

        for (int i = 0; i < 5; i++) {
            choreo.step(false, false, 0.08f, false);
        }
        assertEquals(Phase.IDLE, choreo.phase());
        assertEquals(0.0f, choreo.blackoutBlend(), 1.0e-5f);
        assertEquals(0.0f, choreo.act3BallastSurge(), 1.0e-5f);
        assertEquals(0.0f, choreo.reignitionSheenProgress(), 1.0e-5f);

        FallbackChoreography lowMotionChoreo = new FallbackChoreography();
        lowMotionChoreo.step(false, true, 0.016f, true);
        float prevBlend = lowMotionChoreo.blackoutBlend();
        for (int i = 0; i < 25; i++) {
            lowMotionChoreo.step(true, true, 0.016f, true);
            assertTrue(lowMotionChoreo.blackoutBlend() >= prevBlend - 1.0e-6f, "F6 fade-in must be strictly monotonic");
            assertEquals(0.0f, lowMotionChoreo.act1FilamentAmberPulse(), 1.0e-6f);
            assertEquals(0.0f, lowMotionChoreo.act3BallastSurge(), 1.0e-6f);
            assertEquals(0.0f, lowMotionChoreo.reignitionSheenProgress(), 1.0e-6f);
            prevBlend = lowMotionChoreo.blackoutBlend();
        }
        assertEquals(1.0f, prevBlend, 1.0e-5f);
        for (int i = 0; i < 25; i++) {
            lowMotionChoreo.step(false, true, 0.016f, true);
            assertTrue(lowMotionChoreo.blackoutBlend() <= prevBlend + 1.0e-6f, "F6 fade-out must be strictly monotonic");
            assertEquals(0.0f, lowMotionChoreo.act1FilamentAmberPulse(), 1.0e-6f);
            assertEquals(0.0f, lowMotionChoreo.act3BallastSurge(), 1.0e-6f);
            assertEquals(0.0f, lowMotionChoreo.reignitionSheenProgress(), 1.0e-6f);
            prevBlend = lowMotionChoreo.blackoutBlend();
        }
        assertEquals(0.0f, prevBlend, 1.0e-5f);
    }

    @Test
    void timeStopShaderDeltaTimeIsFrameRateInvariantAcross30And60And240Fps() {
        assertEquals(0.0f, TimeStopShader.computeClampedDeltaSeconds(0L, 1_000_000L), 1.0e-6f);
        assertEquals(0.0f, TimeStopShader.computeClampedDeltaSeconds(5_000_000L, 4_000_000L), 1.0e-6f);
        assertEquals(1.0f / 60.0f,
                TimeStopShader.computeClampedDeltaSeconds(1_000_000_000L, 1_016_666_667L),
                1.0e-5f);
        assertEquals(0.1f,
                TimeStopShader.computeClampedDeltaSeconds(1_000_000_000L, 1_850_000_000L),
                1.0e-6f);

        assertEquals(0.02f, TimeStopShader.stepBlackScreenStrength(0.0f, true, 1.0f / 60.0f), 1.0e-5f);

        float at30 = simulateBlackScreen(0.0f, true, 30, 0.5f);
        float at60 = simulateBlackScreen(0.0f, true, 60, 0.5f);
        float at240 = simulateBlackScreen(0.0f, true, 240, 0.5f);
        assertEquals(0.60f, at30, 1.0e-3f);
        assertEquals(0.60f, at60, 1.0e-3f);
        assertEquals(0.60f, at240, 1.0e-3f);
        assertEquals(at60, at240, 1.0e-3f);

        float out30 = simulateBlackScreen(1.0f, false, 30, 0.5f);
        float out60 = simulateBlackScreen(1.0f, false, 60, 0.5f);
        float out240 = simulateBlackScreen(1.0f, false, 240, 0.5f);
        assertEquals(0.40f, out30, 1.0e-3f);
        assertEquals(0.40f, out60, 1.0e-3f);
        assertEquals(0.40f, out240, 1.0e-3f);
    }

    @Test
    void lightmapMixinPurityAndHudBytecodeContractsHold() throws Exception {
        // 1) TrueDarknessLightmapTextureManagerMixin must expose ZERO non-private or static methods
        try (InputStream in = Round06BlackoutLightingTest.class.getClassLoader()
                .getResourceAsStream("io/wifi/starrailexpress/mixin/client/TrueDarknessLightmapTextureManagerMixin.class")) {
            assertNotNull(in, "TrueDarknessLightmapTextureManagerMixin.class must exist on classpath");
            ClassNode cn = new ClassNode();
            new ClassReader(in).accept(cn, 0);
            boolean callsGradeLightmap = false;
            for (MethodNode mn : cn.methods) {
                if ("<init>".equals(mn.name)) {
                    continue;
                }
                boolean isPrivate = (mn.access & Opcodes.ACC_PRIVATE) != 0;
                boolean isStatic = (mn.access & Opcodes.ACC_STATIC) != 0;
                assertTrue(isPrivate, "Mixin method must be strictly private: " + mn.name);
                assertFalse(isStatic, "Mixin method must NOT be static: " + mn.name);
                for (AbstractInsnNode insn = mn.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn instanceof MethodInsnNode min
                            && "io/wifi/starrailexpress/client/gui/NocturnalBlackoutLighting".equals(min.owner)
                            && "gradeLightmapRgb".equals(min.name)) {
                        callsGradeLightmap = true;
                    }
                }
            }
            assertTrue(callsGradeLightmap, "Lightmap mixin must route texels through NocturnalBlackoutLighting.gradeLightmapRgb");
        }

        // 2) FakeGuiGraphics paths in TrainHudChrome must ONLY invoke approved primitives and keep top-right strip frameless
        Set<String> allowedFakeCalls = Set.of("fill", "fillGradient", "drawString", "guiWidth", "guiHeight",
                "enableScissor", "disableScissor", "pose");
        try (InputStream in = Round06BlackoutLightingTest.class.getClassLoader()
                .getResourceAsStream("io/wifi/starrailexpress/client/gui/TrainHudChrome.class")) {
            assertNotNull(in, "TrainHudChrome.class must exist on classpath");
            ClassNode cn = new ClassNode();
            new ClassReader(in).accept(cn, 0);
            Set<String> checkedMethods = new HashSet<>();
            for (MethodNode mn : cn.methods) {
                if ("renderUnifiedTopRightStatusStrip".equals(mn.name)
                        || "renderUnifiedTopRightStatusStripEntries".equals(mn.name)) {
                    for (AbstractInsnNode insn = mn.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                        if (insn instanceof MethodInsnNode min) {
                            assertNotEquals("drawChamferPlaque", min.name,
                                    mn.name + " must remain frameless without calling drawChamferPlaque");
                        }
                    }
                }
                if (!mn.desc.contains("FakeGuiGraphics")) {
                    continue;
                }
                checkedMethods.add(mn.name);
                for (AbstractInsnNode insn = mn.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn instanceof MethodInsnNode min) {
                        assertFalse(min.owner.contains("Tesselator") || min.owner.contains("BufferBuilder"),
                                "FakeGuiGraphics path must never invoke raw Tesselator/BufferBuilder in " + mn.name);
                        if ("io/wifi/utils/client/betterrender/FakeGuiGraphics".equals(min.owner)) {
                            assertTrue(allowedFakeCalls.contains(min.name),
                                    "Disallowed FakeGuiGraphics call '" + min.name + "' in " + mn.name);
                        }
                    }
                }
            }
            assertTrue(checkedMethods.contains("drawChamferPlaque"));
            assertTrue(checkedMethods.contains("drawInlineKeycapBadge"));
            assertTrue(checkedMethods.contains("drawBorderReignitionSheenFake"));
        }

        // 3) CommonClientHudRenderer.renderMessagesBelowMoney must preserve foldHelpDisplayTip & showHelpDisplayTip reads
        try (InputStream in = Round06BlackoutLightingTest.class.getClassLoader()
                .getResourceAsStream("org/agmas/noellesroles/client/hud/CommonClientHudRenderer.class")) {
            assertNotNull(in, "CommonClientHudRenderer.class must exist on classpath");
            ClassNode cn = new ClassNode();
            new ClassReader(in).accept(cn, 0);
            boolean readsFold = false;
            boolean readsShow = false;
            boolean buildsKeyPrompts = false;
            for (MethodNode mn : cn.methods) {
                if (!"renderMessagesBelowMoney".equals(mn.name)) {
                    continue;
                }
                for (AbstractInsnNode insn = mn.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn instanceof FieldInsnNode fin && fin.getOpcode() == Opcodes.GETSTATIC) {
                        if ("foldHelpDisplayTip".equals(fin.name)) {
                            readsFold = true;
                        } else if ("showHelpDisplayTip".equals(fin.name)) {
                            readsShow = true;
                        }
                    } else if (insn instanceof MethodInsnNode min && "createTelegraphEntry".equals(min.name)) {
                        buildsKeyPrompts = true;
                    }
                }
            }
            assertTrue(readsFold, "renderMessagesBelowMoney must keep GETSTATIC foldHelpDisplayTip");
            assertTrue(readsShow, "renderMessagesBelowMoney must keep GETSTATIC showHelpDisplayTip");
            assertTrue(buildsKeyPrompts, "renderMessagesBelowMoney must extract structured keycap prompts via createTelegraphEntry");
        }
    }

    private static float simulateBlackScreen(float initial, boolean active, int fps, float totalSeconds) {
        int frames = Math.round(fps * totalSeconds);
        float dt = 1.0f / fps;
        float strength = initial;
        for (int i = 0; i < frames; i++) {
            strength = TimeStopShader.stepBlackScreenStrength(strength, active, dt);
        }
        return strength;
    }

    private static void assertRgbInUnitCube(Vector3f v) {
        assertTrue(Float.isFinite(v.x) && v.x >= 0.0f && v.x <= 1.0f, "R out of [0,1]: " + v.x);
        assertTrue(Float.isFinite(v.y) && v.y >= 0.0f && v.y <= 1.0f, "G out of [0,1]: " + v.y);
        assertTrue(Float.isFinite(v.z) && v.z >= 0.0f && v.z <= 1.0f, "B out of [0,1]: " + v.z);
    }
}
