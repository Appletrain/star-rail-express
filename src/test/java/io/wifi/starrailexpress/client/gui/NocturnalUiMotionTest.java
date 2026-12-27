// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.Spring1D;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NocturnalUiMotionTest {

    @AfterEach
    void cleanupHooks() {
        NocturnalUiMotion.resetUiAlpha();
        SleeperModalChrome.setLowMotionSupplier(null);
        SleeperModalChrome.clearAuditSeek();
    }

    @Test
    void lightweightShellFadesWithoutStaggerAndClosesOnceFromItsCurrentOpacity() {
        SleeperModalChrome.setLowMotionSupplier(() -> true);
        ModalTransition mt = SleeperModalChrome.newModalTransition();
        mt.update(100L, true);
        float first = mt.alpha();
        mt.update(145L, true);
        float partial = mt.alpha();
        assertTrue(first > 0.0f && first < partial && partial < 1.0f);
        assertEquals(1.0f, SleeperModalChrome.computeCardStaggerAlpha(mt, 9));
        assertEquals(0, SleeperModalChrome.computeCardStaggerOffsetY(mt, 9));
        int[] closed = {0};
        mt.beginClose(() -> closed[0]++, true);
        assertEquals(partial, mt.alpha(), 1.0e-5f);
        mt.step(0.07f, true);
        assertTrue(mt.alpha() > 0.0f && mt.alpha() < partial);
        assertEquals(0, closed[0]);
        mt.step(0.07f, true);
        mt.forceFinishClose();
        assertEquals(1, closed[0]);
        assertEquals(0.0f, mt.alpha());

        mt.open(true);
        for (int i = 0; i < 5; i++) mt.step(0.04f, true);
        assertEquals(1.0f, mt.alpha());
        mt.step(0.01f, false);
        mt.step(0.01f, true);
        assertEquals(1.0f, mt.alpha());
        SleeperModalChrome.resetSessionState();
    }

    @Test
    void chamferInsetConstantProducesExactUniformPerpendicularBevelThickness() {
        float expectedK = 2.0f - (float) Math.sqrt(2.0);
        assertEquals(expectedK, NocturnalUiMotion.CHAMFER_INSET_K, 1.0e-6f);
        assertEquals(0.58578644f, NocturnalUiMotion.CHAMFER_INSET_K, 1.0e-6f);

        // Verify perpendicular distance between outer 45-deg bevel (x + y = c)
        // and inner 45-deg bevel ((x - d) + (y - d) = c_in  =>  x + y = 2d + c_in) equals d exactly!
        float[][] cases = {
                {6.0f, 1.15f},
                {6.0f, 2.50f},
                {3.0f, 1.00f},
                {3.0f, 2.00f}
        };
        float invSqrt2 = (float) (1.0 / Math.sqrt(2.0));
        for (float[] pair : cases) {
            float outerC = pair[0];
            float thickness = pair[1];
            float innerC = NocturnalUiMotion.innerChamfer(outerC, thickness);
            assertTrue(innerC > 0.0f);
            float lineOffsetDelta = (2.0f * thickness + innerC) - outerC;
            float perpendicularThickness = lineOffsetDelta * invSqrt2;
            assertEquals(thickness, perpendicularThickness, 1.0e-5f,
                    "45-degree bevel perpendicular thickness must match horizontal/vertical thickness with zero bulge/pinch");
        }

        // Degenerate large inset clamps safely to 0.0f without negative chamfer inversion
        assertEquals(0.0f, NocturnalUiMotion.innerChamfer(2.0f, 10.0f), 1.0e-6f);
    }

    @Test
    void materialElevationTokensMatchNocturnalBrassPalette() {
        assertEquals(0xEE060A14, NocturnalUiMotion.GROOVE_TOP);
        assertEquals(0xEE0B1324, NocturnalUiMotion.GROOVE_BOT);
        assertEquals(0xF4121C32, NocturnalUiMotion.LEATHER_TOP);
        assertEquals(0xF8090F1D, NocturnalUiMotion.LEATHER_BOT);
        assertEquals(0x20273D6B, NocturnalUiMotion.LEATHER_SHEEN);
        assertEquals(0xFF070B16, NocturnalUiMotion.NAMEPLATE_BG);
        assertEquals(0xFFF4D894, NocturnalUiMotion.BRASS_HI);
        assertEquals(0xFFD0A658, NocturnalUiMotion.BRASS);
        assertEquals(0xFF8A6A35, NocturnalUiMotion.BRASS_DIM);
        assertEquals(0xFF47371F, NocturnalUiMotion.BRASS_SHADOW);
    }

    @Test
    void spring1DSubstepsAtMost2msWith30Vs240FpsParityAndContinuousMomentumReversal() {
        assertTrue(Spring1D.MAX_SUBSTEP_SEC <= 0.002f, "Substep must be <= 2ms");

        Spring1D fps30 = new Spring1D(0.0f);
        Spring1D fps240 = new Spring1D(0.0f);
        float omega = 24.0f;
        float zeta = 0.88f;

        // T = 0.10s: 3 frames at 30 FPS vs 24 frames at 240 FPS
        for (int i = 0; i < 3; i++) {
            fps30.step(1.0f, 1.0f / 30.0f, omega, zeta, false);
        }
        for (int i = 0; i < 24; i++) {
            fps240.step(1.0f, 1.0f / 240.0f, omega, zeta, false);
        }
        assertTrue(fps240.pos() > 0.55f && fps240.pos() < 1.0f, "Spring should be actively mid-flight at t=100ms");
        assertEquals(fps240.pos(), fps30.pos(), 1.0e-3f,
                "30 FPS and 240 FPS positions must match within 0.001 at t=100ms");
        assertEquals(fps240.vel(), fps30.vel(), 1.5e-2f,
                "30 FPS and 240 FPS velocities must match closely at t=100ms");

        // Advance another 0.20s (total 0.30s): 6 frames at 30 FPS vs 48 frames at 240 FPS -> settled near 1.0
        for (int i = 0; i < 6; i++) {
            fps30.step(1.0f, 1.0f / 30.0f, omega, zeta, false);
        }
        for (int i = 0; i < 48; i++) {
            fps240.step(1.0f, 1.0f / 240.0f, omega, zeta, false);
        }
        assertEquals(1.0f, fps240.pos(), 5.0e-3f);
        assertEquals(fps240.pos(), fps30.pos(), 1.0e-3f);

        // Mid-flight target reversal preserves forward momentum continuously (no velocity reset)
        Spring1D reversing = new Spring1D(0.0f);
        reversing.step(1.0f, 0.045f, omega, zeta, false);
        float posBeforeFlip = reversing.pos();
        float velBeforeFlip = reversing.vel();
        assertTrue(velBeforeFlip > 2.0f, "Expected strong positive forward velocity mid-flight");

        // Flip target to 0.0f and advance a 2ms slice: inertia still carries pos slightly forward while decelerating
        reversing.step(0.0f, 0.002f, omega, zeta, false);
        assertTrue(reversing.pos() > posBeforeFlip,
                "Forward momentum must carry position smoothly across mid-flight target reversal");
        assertTrue(reversing.vel() > 0.0f && reversing.vel() < velBeforeFlip,
                "Velocity must decelerate continuously without discontinuous sign reset");

        for (int i = 0; i < 25; i++) {
            reversing.step(0.0f, 0.016f, omega, zeta, false);
        }
        assertEquals(0.0f, reversing.pos(), 2.0e-3f);

        // Extreme dt lag-spike clamping (dt = 3.0s clamped to 0.1s)
        Spring1D clampedA = new Spring1D(0.0f);
        Spring1D clampedB = new Spring1D(0.0f);
        clampedA.step(1.0f, 3.0f, omega, zeta, false);
        clampedB.step(1.0f, 0.1f, omega, zeta, false);
        assertEquals(clampedB.pos(), clampedA.pos(), 1.0e-6f);

        // Low-motion mode snaps instantaneously to target with zero residual velocity
        Spring1D low = new Spring1D(0.2f);
        low.step(1.0f, 0.03f, omega, zeta, false);
        assertTrue(Math.abs(low.vel()) > 0.1f);
        low.step(0.0f, 0.016f, omega, zeta, true);
        assertEquals(0.0f, low.pos(), 0.0f);
        assertEquals(0.0f, low.vel(), 0.0f);
    }

    @Test
    void modalTransitionSupportsStaggerAsymmetricExitAndDeterministicAuditSeek() {
        ModalTransition mt = new ModalTransition();
        mt.open(false);

        // Deterministic audit seek at t=20% entry (+10px -> 0px vertical travel)
        mt.seekForAudit(0.20f, false);
        assertTrue(mt.isAuditFrozen());
        assertFalse(mt.isClosing());
        assertTrue(mt.alpha() > 0.15f && mt.alpha() < 0.75f, "20% entry keyframe should be mid-transition");
        assertTrue(mt.yOffsetPx() >= 4 && mt.yOffsetPx() <= 9, "20% entry keyframe must translate vertically on +10px -> 0px");
        float s0 = mt.stagger(0, 28.0f, 150.0f);
        float s1 = mt.stagger(1, 28.0f, 150.0f);
        float s2 = mt.stagger(2, 28.0f, 150.0f);
        assertTrue(s0 > s1 && s1 > s2, "28ms stagger must cascade monotonically across cards 0, 1, 2");

        // Deterministic audit seek at t=60% exit (135ms asymmetric exit, 0px -> +6px vertical travel + clear mid-exit fade)
        mt.seekForAudit(0.60f, true);
        assertTrue(mt.isClosing());
        assertEquals(1.0f - (0.6f * 0.6f * 0.6f), mt.visualProgress(), 1.0e-4f);
        assertTrue(mt.alpha() > 0.15f && mt.alpha() < 0.55f, "60% exit keyframe must be visibly translucent");
        assertTrue(mt.yOffsetPx() >= 2 && mt.yOffsetPx() <= 5, "60% exit keyframe must translate downward toward +6px");
        mt.seekForAudit(1.0f, true);
        assertEquals(6, mt.yOffsetPx());
        assertEquals(0.0f, mt.alpha(), 1.0e-5f);

        // Interactive 135ms close completion callback
        mt.open(false);
        for (int i = 0; i < 20; i++) {
            mt.step(0.016f, false);
        }
        AtomicBoolean closed = new AtomicBoolean(false);
        mt.beginClose(() -> closed.set(true), false);
        assertFalse(closed.get());
        mt.step(0.080f, false);
        assertFalse(closed.get(), "Must not close before 135ms exit completes");
        mt.step(0.070f, false);
        assertTrue(closed.get(), "Must invoke onClosed callback once 135ms exit completes");

        // Low-motion close completes instantaneously
        ModalTransition lowMt = new ModalTransition();
        lowMt.open(true);
        assertEquals(1.0f, lowMt.alpha(), 1.0e-5f);
        assertEquals(1.0f, lowMt.stagger(5, 28.0f, 150.0f), 1.0e-5f);
        AtomicBoolean lowClosed = new AtomicBoolean(false);
        lowMt.beginClose(() -> lowClosed.set(true), true);
        assertTrue(lowClosed.get(), "Low-motion beginClose must complete immediately");
    }

    @Test
    void liftColorHslPreservesKillerCrimsonHueAndHighSaturationWithoutPastelWashout() {
        int darkKillerCrimson = 0x4A060D; // Very dark blood crimson (L ~ 0.157, S ~ 0.847)
        float[] origHsl = NocturnalUiMotion.rgbToHsl(darkKillerCrimson);
        assertTrue(origHsl[2] < 0.20f, "Original crimson fixture should be dark");

        int lifted = NocturnalUiMotion.liftColorHsl(darkKillerCrimson, 0.54f, 0.68f, 0.88f);
        assertEquals(0xFF, (lifted >>> 24) & 0xFF, "24-bit RGB input should receive opaque 0xFF alpha");

        float[] liftedHsl = NocturnalUiMotion.rgbToHsl(lifted);
        float hueDiff = Math.abs(origHsl[0] - liftedHsl[0]);
        hueDiff = Math.min(hueDiff, 1.0f - hueDiff); // circular hue distance

        assertTrue(hueDiff < 0.015f,
                "Crimson hue must be preserved within ~5 degrees, got delta=" + hueDiff);
        assertTrue(liftedHsl[2] >= 0.53f && liftedHsl[2] <= 0.60f,
                "Lightness must lift to readable range >= 0.54, got " + liftedHsl[2]);
        assertTrue(liftedHsl[1] >= 0.67f && liftedHsl[1] <= 0.89f,
                "Saturation must stay vivid in [0.68, 0.88] rather than washing into pastel pink, got " + liftedHsl[1]);

        int r = (lifted >>> 16) & 0xFF;
        int g = (lifted >>> 8) & 0xFF;
        int b = lifted & 0xFF;
        assertTrue(r >= 190 && (r - g) >= 120 && (r - b) >= 110,
                "Lifted killer crimson must keep dominant red chroma instead of pastel pink");

        // Hyper-saturated neon (#FF0022, S=1.0) gets tamed to <= maxSaturation
        int tamed = NocturnalUiMotion.liftColorHsl(0xFFFF0022, 0.54f, 0.68f, 0.85f);
        float[] tamedHsl = NocturnalUiMotion.rgbToHsl(tamed);
        assertTrue(tamedHsl[1] <= 0.86f, "Hyper-saturated neon must clamp to maxSaturation");

        // Pure dark neutral gray (#262626, S=0) lifts lightness without inventing phantom red saturation
        int liftedGray = NocturnalUiMotion.liftColorHsl(0xFF262626, 0.55f, 0.68f, 0.88f);
        float[] grayHsl = NocturnalUiMotion.rgbToHsl(liftedGray);
        assertTrue(grayHsl[1] < 0.03f, "Achromatic dark gray must not gain artificial red chroma");
        assertTrue(grayHsl[2] >= 0.54f);
    }

    @Test
    void textAlphaGuardBlocksMinecraftFontOpaqueFlashAndMonospaceAdvancesStayConstant() {
        for (int a = 0; a < 8; a++) {
            int unsafeArgb = (a << 24) | 0x00F4EAD2;
            assertFalse(NocturnalUiMotion.isRenderableTextAlpha(unsafeArgb),
                    "Alpha " + a + " (< 8) must be blocked to prevent Font.adjustColor 100% opaque flash");
        }
        assertTrue(NocturnalUiMotion.isRenderableTextAlpha(0x08F4EAD2));
        assertTrue(NocturnalUiMotion.isRenderableTextAlpha(0xFFF4EAD2));

        // Very low fade factor (2% of 255 = 5 < 8) zeroes alpha cleanly so it is never rendered
        int fadedOut = NocturnalUiMotion.withSafeTextAlpha(0xFFF4EAD2, 0.02f);
        assertEquals(0, fadedOut >>> 24);
        assertFalse(NocturnalUiMotion.isRenderableTextAlpha(fadedOut));
        assertEquals(0xF4EAD2, fadedOut & 0x00FFFFFF);

        // Mid fade factor (50% of 255 = 128 >= 8) preserves exact RGB and renderable alpha
        int halfAlpha = NocturnalUiMotion.withSafeTextAlpha(0xFFF4EAD2, 0.5f);
        assertTrue(NocturnalUiMotion.isRenderableTextAlpha(halfAlpha));
        assertEquals(128, (halfAlpha >>> 24) & 0xFF, 1);
        assertEquals(0xF4EAD2, halfAlpha & 0x00FFFFFF);

        // Monospace cell widths remain invariant across narrow '1' and wide '8'/'0' digits
        int wA = NocturnalUiMotion.monospaceWidth(null, "00:00");
        int wB = NocturnalUiMotion.monospaceWidth(null, "11:11");
        int wC = NocturnalUiMotion.monospaceWidth(null, "89:57");
        assertEquals(27, wA);
        assertEquals(wA, wB);
        assertEquals(wA, wC);
        assertEquals(NocturnalUiMotion.monospaceWidth(null, "-12.5%"),
                NocturnalUiMotion.monospaceWidth(null, "-80.9%"));
    }

    @Test
    void compact480x270ModalLayoutsClearTopHudAndBottomBrassHotbar() {
        assertEquals(3.5f, NocturnalUiMotion.TOOLTIP_CHAMFER, 1.0e-6f);
        int sw = 480;
        int sh = 270;
        int maxBottom = sh - 28; // >= 6px clear gap above 22px bottom brass hotbar

        for (int count : new int[]{1, 5, 8, 12, 24}) {
            var pStd = SleeperModalChrome.solvePlayerModalLayout(sw, sh, count, true, false, false);
            assertTrue(pStd.modal().y() >= 18, "Player modal top must be >= 18 at 480x270, got " + pStd.modal().y());
            assertTrue(pStd.modal().bottom() <= maxBottom,
                    "Player modal bottom must clear hotbar (<= 242) at 480x270, got " + pStd.modal().bottom());

            var pFull = SleeperModalChrome.solvePlayerModalLayout(sw, sh, count, true, true, true);
            assertTrue(pFull.modal().y() >= 18, "Dense player modal top must be >= 18 at 480x270");
            assertTrue(pFull.modal().bottom() <= maxBottom,
                    "Dense player modal bottom must clear hotbar (<= 242) at 480x270, got " + pFull.modal().bottom());
        }

        var rPhase1 = SleeperModalChrome.solveRoleModalLayout(sw, sh, 72, true, true, false, 4);
        assertTrue(rPhase1.modal().y() >= 18);
        assertTrue(rPhase1.modal().bottom() <= maxBottom);

        var rGodfather = SleeperModalChrome.solveRoleModalLayout(sw, sh, 6, false, false, true, 3);
        assertTrue(rGodfather.modal().y() >= 18);
        assertTrue(rGodfather.modal().bottom() <= maxBottom);

        var listLayout = SleeperModalChrome.solveListModalLayout(sw, sh, 20, 20);
        assertTrue(listLayout.modal().y() >= 18);
        assertTrue(listLayout.modal().bottom() <= maxBottom);

        var confirmLayout = SleeperModalChrome.solveConfirmModalLayout(sw, sh);
        assertTrue(confirmLayout.modal().y() >= 18);
        assertTrue(confirmLayout.modal().bottom() <= maxBottom);
    }
}
