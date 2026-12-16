// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

import java.util.function.BooleanSupplier;

/**
 * Procedural Antique-Brass Optical Reticle overlay for scoped rifles.
 *
 * <p>Replaces the legacy 360-iteration {@code fill} circle loop and scanline mask with a smooth
 * 64-segment {@link VectorBatch} aperture mask, dual brushed-brass optical bezel rings, soft lens
 * vignette, and crisp {@code 1px} mil-dot crosshairs while cleanly saving and restoring the player's
 * {@code options.smoothCamera} state across scope transitions.</p>
 */
@Environment(EnvType.CLIENT)
public class ScopeOverlayRenderer {
    private static final int APERTURE_SEGMENTS = 64;
    private static final int MASK_COLOR = 0xFA04070E;

    private static boolean inScopeView = false;
    private static Boolean savedSmoothCamera = null;
    private static volatile boolean auditForceScopeActive = false;

    public static boolean isInScopeView() {
        return inScopeView || auditForceScopeActive;
    }

    /**
     * Deterministic UI audit override keeping the 64-segment Antique-Brass optical reticle active
     * even when per-tick {@code InputHandler} weapon checks call {@link #setInScopeView(boolean)} with {@code false}.
     */
    public static void setAuditForceScopeActive(boolean active) {
        auditForceScopeActive = active;
    }

    public static boolean isAuditForceScopeActive() {
        return auditForceScopeActive;
    }

    public static void clearAuditOverrides() {
        auditForceScopeActive = false;
    }

    public static Boolean getSavedSmoothCamera() {
        return savedSmoothCamera;
    }

    /**
     * Transition-aware scope state toggle: captures {@code smoothCamera} ONLY on {@code false -> true}
     * and restores it ONLY on {@code true -> false}, so per-tick {@code setInScopeView(false)} calls
     * never clobber the player's F8 cinematic camera setting.
     */
    public static void applyScopeViewTransition(
            boolean nextInScopeView,
            BooleanSupplier smoothCameraGetter,
            BooleanConsumer smoothCameraSetter) {
        if (nextInScopeView == inScopeView) {
            return;
        }
        inScopeView = nextInScopeView;
        if (nextInScopeView) {
            if (smoothCameraGetter != null) {
                savedSmoothCamera = smoothCameraGetter.getAsBoolean();
            }
            if (smoothCameraSetter != null) {
                smoothCameraSetter.accept(true);
            }
        } else {
            Boolean restore = savedSmoothCamera;
            savedSmoothCamera = null;
            if (restore != null && smoothCameraSetter != null) {
                smoothCameraSetter.accept(restore);
            }
        }
    }

    static void resetStateForTest() {
        inScopeView = false;
        savedSmoothCamera = null;
        auditForceScopeActive = false;
    }

    public static void setInScopeView(boolean nextInScopeView) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null) {
            inScopeView = nextInScopeView;
            if (!nextInScopeView) {
                savedSmoothCamera = null;
            }
            return;
        }
        applyScopeViewTransition(
                nextInScopeView,
                () -> mc.options.smoothCamera,
                val -> mc.options.smoothCamera = val);
    }

    public static void renderScopeOverlay(GuiGraphics context, DeltaTracker tickCounter) {
        if (!isInScopeView()) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getWindow() == null) {
            return;
        }
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        float cx = screenWidth * 0.5f;
        float cy = screenHeight * 0.5f;
        float r = Math.max(36.0f, Math.min(screenWidth, screenHeight) * 0.36f);

        float boxL = Math.max(0.0f, cx - r);
        float boxR = Math.min((float) screenWidth, cx + r);
        float boxT = Math.max(0.0f, cy - r);
        float boxB = Math.min((float) screenHeight, cy + r);

        VectorBatch batch = VectorBatch.begin(context);

        // 1. Outer surrounding rectangular masks outside the [cx-r..cx+r, cy-r..cy+r] bounding square
        if (boxT > 0.0f) {
            batch.rect(0.0f, 0.0f, screenWidth, boxT, MASK_COLOR);
        }
        if (boxB < screenHeight) {
            batch.rect(0.0f, boxB, screenWidth, screenHeight, MASK_COLOR);
        }
        if (boxL > 0.0f) {
            batch.rect(0.0f, boxT, boxL, boxB, MASK_COLOR);
        }
        if (boxR < screenWidth) {
            batch.rect(boxR, boxT, screenWidth, boxB, MASK_COLOR);
        }

        // 2. Smooth 64-segment circular corner fans filling [bounding square \ circle]
        int quarterSegs = APERTURE_SEGMENTS / 4;
        appendCornerMaskFan(batch, cx, cy, r, boxR, boxB, 0.0f, Mth.HALF_PI, quarterSegs);
        appendCornerMaskFan(batch, cx, cy, r, boxL, boxB, Mth.HALF_PI, Mth.PI, quarterSegs);
        appendCornerMaskFan(batch, cx, cy, r, boxL, boxT, Mth.PI, Mth.PI + Mth.HALF_PI, quarterSegs);
        appendCornerMaskFan(batch, cx, cy, r, boxR, boxT, Mth.PI + Mth.HALF_PI, Mth.TWO_PI, quarterSegs);

        // 3. Soft inner optical lens rim shadow + dual Antique-Brass bezel rings
        for (int band = 0; band < 3; band++) {
            float r0 = r - (3 - band) * 3.5f;
            float r1 = r - (2 - band) * 3.5f;
            int alpha = (band + 1) * 34;
            batch.ring(cx, cy, Math.max(0.0f, r0), r1, APERTURE_SEGMENTS, (alpha << 24) | 0x050810);
        }
        batch.ring(cx, cy, r - 0.8f, r + 2.2f, APERTURE_SEGMENTS, TrainHudChrome.activeBrassDark());
        batch.ring(cx, cy, r - 1.7f, r - 0.5f, APERTURE_SEGMENTS, TrainHudChrome.activeBrass());
        batch.ring(cx, cy, r - 4.2f, r - 3.5f, APERTURE_SEGMENTS,
                TrainHudChrome.withFixedAlpha(TrainHudChrome.activeBrassHi(), 0x88));

        // Four cardinal brass bezel rivets on the optical housing
        float rivetDist = r + 0.6f;
        batch.diamond(cx, cy - rivetDist, 1.8f, 1.8f, TrainHudChrome.activeBrassHi());
        batch.diamond(cx + rivetDist, cy, 1.8f, 1.8f, TrainHudChrome.activeBrass());
        batch.diamond(cx, cy + rivetDist, 1.8f, 1.8f, TrainHudChrome.activeBrass());
        batch.diamond(cx - rivetDist, cy, 1.8f, 1.8f, TrainHudChrome.activeBrass());
        batch.end();

        // 4. Crisp 1px integer-aligned optical mil-dot crosshairs
        int icx = Math.round(cx);
        int icy = Math.round(cy);
        int ir = Math.round(r);
        int hairCol = TrainHudChrome.withFixedAlpha(TrainHudChrome.TEXT_PRIMARY, 0xCC);
        int tickCol = TrainHudChrome.withFixedAlpha(TrainHudChrome.activeBrassHi(), 0xB8);
        int outerWireCol = TrainHudChrome.withFixedAlpha(TrainHudChrome.activeBrassDim(), 0xB0);

        int innerGap = 4;
        int fineReach = Math.min(ir - 5, 42);
        // Outer heavy rangefinder posts -> inner fine crosshair wires
        if (ir - 4 > fineReach) {
            context.fill(icx - ir + 4, icy - 1, icx - fineReach, icy + 1, outerWireCol);
            context.fill(icx + fineReach, icy - 1, icx + ir - 4, icy + 1, outerWireCol);
            context.fill(icx - 1, icy + fineReach, icx + 1, icy + ir - 4, outerWireCol);
        }
        context.fill(icx - fineReach, icy, icx - innerGap, icy + 1, hairCol);
        context.fill(icx + innerGap + 1, icy, icx + fineReach + 1, icy + 1, hairCol);
        context.fill(icx, icy - fineReach, icx + 1, icy - innerGap, hairCol);
        context.fill(icx, icy + innerGap + 1, icx + 1, icy + fineReach + 1, hairCol);
        // Center 1px amber aiming pip
        context.fill(icx, icy, icx + 1, icy + 1, TrainHudChrome.STATE_WARN);

        int step = Math.max(8, Math.round(r * 0.16f));
        for (int i = 1; i <= 3; i++) {
            int offset = i * step;
            if (offset >= fineReach - 2) {
                break;
            }
            int halfTick = (i == 2) ? 3 : 2;
            context.fill(icx - offset, icy - halfTick, icx - offset + 1, icy + halfTick + 1, tickCol);
            context.fill(icx + offset, icy - halfTick, icx + offset + 1, icy + halfTick + 1, tickCol);
            context.fill(icx - halfTick, icy + offset, icx + halfTick + 1, icy + offset + 1, tickCol);
            context.fill(icx - halfTick, icy - offset, icx + halfTick + 1, icy - offset + 1, tickCol);
        }
    }

    private static void appendCornerMaskFan(
            VectorBatch batch,
            float cx,
            float cy,
            float r,
            float cornerX,
            float cornerY,
            float aStart,
            float aEnd,
            int segs) {
        for (int i = 0; i < segs; i++) {
            float a0 = aStart + (aEnd - aStart) * (i / (float) segs);
            float a1 = aStart + (aEnd - aStart) * ((i + 1) / (float) segs);
            float x0 = Mth.clamp(cx + Mth.cos(a0) * r, Math.min(cx, cornerX), Math.max(cx, cornerX));
            float y0 = Mth.clamp(cy + Mth.sin(a0) * r, Math.min(cy, cornerY), Math.max(cy, cornerY));
            float x1 = Mth.clamp(cx + Mth.cos(a1) * r, Math.min(cx, cornerX), Math.max(cx, cornerX));
            float y1 = Mth.clamp(cy + Mth.sin(a1) * r, Math.min(cy, cornerY), Math.max(cy, cornerY));
            batch.tri(cornerX, cornerY, MASK_COLOR, x0, y0, MASK_COLOR, x1, y1, MASK_COLOR);
        }
    }
}
