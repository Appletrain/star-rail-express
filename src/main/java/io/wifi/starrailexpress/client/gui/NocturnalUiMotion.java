// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.Arrays;

/**
 * Core procedural 2D mitered geometry, 4-tier nocturnal material elevation primitives,
 * fixed {@code <= 2ms} sub-stepped 2nd-order spring choreography, and integer-pixel
 * typography guards for the Star-Night Express UI design system.
 *
 * <p>Zero texture-atlas footprint: 100% immediate-mode {@link DefaultVertexFormat#POSITION_COLOR}
 * vector geometry and integer-aligned typography.</p>
 */
@Environment(EnvType.CLIENT)
public final class NocturnalUiMotion {

    // ==================== 1. Exact 45-Degree Chamfer & Miter Constants ====================

    /**
     * Exact inward chamfer reduction factor {@code 2 - sqrt(2)} ({@code 0.58578644f}) for a
     * 45-degree beveled octagon inset by perpendicular thickness {@code d}:
     * {@code c_inner = max(0, c_outer - d * CHAMFER_INSET_K)}.
     */
    public static final float CHAMFER_INSET_K = 2.0f - (float) Math.sqrt(2.0);

    // ==================== 2. Four-Tier Material Elevation Palette ====================

    /** Level -1: Recessed velvet groove / tray surface gradient. */
    public static final int GROOVE_TOP = 0xEE060A14;
    public static final int GROOVE_BOT = 0xEE0B1324;
    public static final int GUILLOCHE_BRASS_INK = 0x10D0A658;
    public static final int GUILLOCHE_STEEL_INK = 0x0C6E87B8;

    /** Level 0: Midnight Morocco Leather casket & obsidian nameplate beam. */
    public static final int LEATHER_TOP = 0xF4121C32;
    public static final int LEATHER_BOT = 0xF8090F1D;
    public static final int LEATHER_SHEEN = 0x20273D6B;
    public static final int NAMEPLATE_BG = 0xFF070B16;

    /** Dual-layer antique brushed brass border & directional lighting tokens. */
    public static final int BRASS_HI = 0xFFF4D894;
    public static final int BRASS = 0xFFD0A658;
    public static final int BRASS_DIM = 0xFF8A6A35;
    public static final int BRASS_SHADOW = 0xFF47371F;
    public static final int BRASS_INNER_HAIRLINE = 0x668A6A35;

    /** Level 0+ Floating Tooltip Morocco Leather card tokens. */
    public static final int TOOLTIP_LEATHER_TOP = 0xF6131F36;
    public static final int TOOLTIP_LEATHER_BOT = 0xFA090F1D;
    public static final int TOOLTIP_DROP_SHADOW = 0x66000000;
    public static final float TOOLTIP_CHAMFER = 3.5f;

    /** Typography & fixed monospace digit cell advances. */
    public static final int MIN_RENDERABLE_TEXT_ALPHA = 8;
    public static final int MONO_DIGIT_CELL_W = 6;
    public static final int MONO_PUNCT_NARROW_W = 3;
    public static final int MONO_SIGN_CELL_W = 5;

    private static final String[] ASCII_CHAR_TABLE = new String[128];
    private static final float[] BAYER_4X4_NORM = new float[16];

    static {
        for (int i = 0; i < ASCII_CHAR_TABLE.length; i++) {
            ASCII_CHAR_TABLE[i] = String.valueOf((char) i);
        }
        int[] rawBayer = {
                0, 8, 2, 10,
                12, 4, 14, 6,
                3, 11, 1, 9,
                15, 7, 13, 5
        };
        for (int i = 0; i < 16; i++) {
            BAYER_4X4_NORM[i] = ((rawBayer[i] + 0.5f) / 16.0f) - 0.5f;
        }
    }

    // ==================== 3. Scoped UI Opacity Stack ====================

    private static final float[] UI_ALPHA_STACK = new float[16];
    private static int uiAlphaDepth = 0;

    static {
        UI_ALPHA_STACK[0] = 1.0f;
    }

    private NocturnalUiMotion() {
    }

    public static void pushUiAlpha(float alphaMultiplier) {
        float current = UI_ALPHA_STACK[uiAlphaDepth];
        float next = current * Mth.clamp(alphaMultiplier, 0.0f, 1.0f);
        if (uiAlphaDepth + 1 < UI_ALPHA_STACK.length) {
            UI_ALPHA_STACK[++uiAlphaDepth] = next;
        }
    }

    public static void popUiAlpha() {
        if (uiAlphaDepth > 0) {
            uiAlphaDepth--;
        }
    }

    public static void resetUiAlpha() {
        uiAlphaDepth = 0;
        UI_ALPHA_STACK[0] = 1.0f;
    }

    /**
     * Pure width-bounded string truncation appending {@code "..."} without touching Minecraft registries.
     */
    public static String ellipsizeThreeDots(
            @org.jetbrains.annotations.Nullable String raw,
            int maxWidth,
            java.util.function.ToIntFunction<String> widthFn,
            java.util.function.BiFunction<String, Integer, String> substrFn
    ) {
        if (raw == null || raw.isEmpty() || maxWidth <= 0) {
            return "";
        }
        if (widthFn.applyAsInt(raw) <= maxWidth) {
            return raw;
        }
        final String dots = "...";
        int dw = widthFn.applyAsInt(dots);
        if (maxWidth <= dw) {
            return substrFn.apply(raw, maxWidth);
        }
        String prefix = substrFn.apply(raw, maxWidth - dw);
        while (!prefix.isEmpty() && widthFn.applyAsInt(prefix) + dw > maxWidth) {
            prefix = prefix.substring(0, prefix.length() - 1);
        }
        return prefix + dots;
    }

    public static float currentUiAlpha() {
        return UI_ALPHA_STACK[uiAlphaDepth];
    }

    public static int modulateArgb(int argb) {
        float mul = UI_ALPHA_STACK[uiAlphaDepth];
        if (mul >= 0.999f) {
            return argb;
        }
        int baseA = (argb >>> 24) & 0xFF;
        int outA = Mth.clamp(Math.round(baseA * mul), 0, 255);
        return (outA << 24) | (argb & 0x00FFFFFF);
    }

    // ==================== 4. Mitered 45-Degree Chamfer Geometry ====================

    /**
     * Computes the exact parallel inner 45-degree chamfer leg when an outer chamfered octagon
     * is inset by perpendicular distance {@code inset}.
     */
    public static float innerChamfer(float outerChamfer, float inset) {
        return Math.max(0.0f, outerChamfer - inset * CHAMFER_INSET_K);
    }

    /**
     * Computes the exact parallel outer 45-degree chamfer leg when a base chamfered octagon
     * is expanded outward by perpendicular distance {@code outset}.
     */
    public static float outerChamfer(float baseChamfer, float outset) {
        return Math.max(0.0f, baseChamfer + outset * CHAMFER_INSET_K);
    }

    public static void fillChamferOctagon(
            GuiGraphics g, float x, float y, float w, float h, float chamfer, int argb) {
        VectorBatch batch = VectorBatch.begin(g);
        batch.fillChamferOctagon(x, y, w, h, chamfer, argb);
        batch.end();
    }

    public static void fillChamferGradientOctagon(
            GuiGraphics g, float x, float y, float w, float h, float chamfer, int topArgb, int bottomArgb) {
        VectorBatch batch = VectorBatch.begin(g);
        batch.fillChamferGradientOctagon(x, y, w, h, chamfer, topArgb, bottomArgb);
        batch.end();
    }

    public static void strokeChamferOctagonRing(
            GuiGraphics g, float x, float y, float w, float h, float chamfer, float thickness, int argb) {
        strokeChamferOctagonRing(g, x, y, w, h, chamfer, thickness, argb, argb, argb);
    }

    /**
     * Draws a watertight 8-quad outer-to-inner mitered octagon border ring where
     * {@code (x, y, w, h)} is the outer boundary, {@code chamfer} is the outer 45-degree bevel leg,
     * and the inner boundary is inset by {@code thickness} with {@link #innerChamfer(float, float)}.
     */
    public static void strokeChamferOctagonRing(
            GuiGraphics g,
            float x,
            float y,
            float w,
            float h,
            float chamfer,
            float thickness,
            int topLeftArgb,
            int midArgb,
            int bottomRightArgb
    ) {
        VectorBatch batch = VectorBatch.begin(g);
        batch.strokeChamferOctagonRing(x, y, w, h, chamfer, thickness, topLeftArgb, midArgb, bottomRightArgb);
        batch.end();
    }

    // ==================== 5. Four-Tier Material Elevation Helpers ====================

    /**
     * Level -1: Recessed velvet well with low-contrast sinusoidal guilloche security waves,
     * inner top/left sunken shadow, and mitered recessed brass lip.
     */
    public static void drawRecessedVelvetWell(GuiGraphics g, float x, float y, float w, float h, float chamfer) {
        drawRecessedVelvetWell(g, x, y, w, h, chamfer, GROOVE_TOP, GROOVE_BOT, 0x4C8A6A35);
    }

    public static void drawRecessedVelvetWell(
            GuiGraphics g,
            float x,
            float y,
            float w,
            float h,
            float chamfer,
            int topArgb,
            int botArgb,
            int borderArgb
    ) {
        if (w <= 2.0f || h <= 2.0f) {
            return;
        }
        VectorBatch batch = VectorBatch.begin(g);
        batch.fillChamferGradientOctagon(x, y, w, h, chamfer, topArgb, botArgb);

        // Sinusoidal guilloche security waves
        appendGuillocheWaves(batch, x, y, w, h, GUILLOCHE_BRASS_INK);

        // Inner top & left recessed shadow
        float ic = innerChamfer(chamfer, 0.8f);
        float sx0 = x + 0.8f + ic;
        float sx1 = x + w - 0.8f - ic;
        if (sx1 > sx0) {
            batch.rectV(sx0, y + 0.8f, sx1, Math.min(y + h - 0.8f, y + 3.4f), 0x5C000000, 0x00000000);
        }
        float sy0 = y + 0.8f + ic;
        float sy1 = y + h - 0.8f - ic;
        if (sy1 > sy0) {
            batch.rectH(x + 0.8f, sy0, Math.min(x + w - 0.8f, x + 2.8f), sy1, 0x3C000000, 0x00000000);
        }

        // Sunken lip border: darker top-left recessed shadow, soft antique brass bottom-right catchlight
        int topLip = lerpArgb(borderArgb, 0x7014100A, 0.35f);
        int botLip = lerpArgb(borderArgb, 0x78D0A658, 0.22f);
        batch.strokeChamferOctagonRing(x, y, w, h, chamfer, 0.85f, topLip, borderArgb, botLip);
        batch.end();
    }

    /**
     * Appends subtle low-contrast sinusoidal guilloche security waves clipped cleanly inside a recessed well.
     */
    public static void appendGuillocheWaves(
            VectorBatch batch, float x, float y, float w, float h, int primaryWaveArgb) {
        float marginX = Math.max(5.0f, Math.min(w * 0.25f, 7.0f));
        float xStart = x + marginX;
        float xEnd = x + w - marginX;
        if (xEnd - xStart < 14.0f || h < 14.0f) {
            return;
        }
        float pitchY = 11.0f;
        float segW = 9.0f;
        float amp = 1.05f;
        float freq = 0.21f;
        int secondaryArgb = GUILLOCHE_STEEL_INK;

        int row = 0;
        for (float baseY = y + 8.5f; baseY < y + h - 6.5f; baseY += pitchY, row++) {
            float phaseOffset = (row & 1) * 1.5707964f;
            float curX = xStart;
            while (curX < xEnd - 0.5f) {
                float nextX = Math.min(xEnd, curX + segW);
                float y0a = baseY + amp * Mth.sin((curX - xStart) * freq + phaseOffset);
                float y1a = baseY + amp * Mth.sin((nextX - xStart) * freq + phaseOffset);
                batch.line(curX, y0a, nextX, y1a, 0.55f, primaryWaveArgb);

                // Counter-phase fine security thread every second row
                if ((row & 1) == 0) {
                    float y0b = baseY - amp * 0.78f * Mth.sin((curX - xStart) * freq + phaseOffset + 0.65f);
                    float y1b = baseY - amp * 0.78f * Mth.sin((nextX - xStart) * freq + phaseOffset + 0.65f);
                    batch.line(curX, y0b, nextX, y1b, 0.45f, secondaryArgb);
                }
                curX = nextX;
            }
        }
    }

    /**
     * Level 0: Midnight Morocco Leather box with optional {@code #070B16} dark nameplate beam,
     * cold blue sheen, dual-layer mitered antique brushed brass border, and restrained 4-corner rivets.
     */
    public static void drawMoroccoLeatherBox(
            GuiGraphics g,
            float x,
            float y,
            float w,
            float h,
            float chamfer,
            float nameplateHeight,
            boolean cornerRivets
    ) {
        if (w <= 4.0f || h <= 4.0f) {
            return;
        }
        VectorBatch batch = VectorBatch.begin(g);

        // Soft bounded ambient shadow
        for (int i = 3; i >= 1; i--) {
            float sp = i * 1.8f;
            int sa = Math.round(32.0f * (4 - i) / 3.0f);
            batch.fillChamferOctagon(
                    x - sp * 0.4f, y + sp * 0.6f + 0.8f, w + sp * 0.8f, h + sp * 0.55f,
                    outerChamfer(chamfer, sp * 0.4f), sa << 24);
        }

        // Main Morocco leather fill
        batch.fillChamferGradientOctagon(x, y, w, h, chamfer, LEATHER_TOP, LEATHER_BOT);

        if (nameplateHeight > 0.0f && nameplateHeight < h - 4.0f) {
            float crownC = innerChamfer(chamfer, 1.0f);
            batch.topCrownOctagonV(x + 1.0f, y + 1.0f, w - 2.0f, nameplateHeight - 1.0f, crownC,
                    NAMEPLATE_BG, 0xFF0A1020);
            batch.rectV(x + 2.0f, y + nameplateHeight, x + w - 2.0f,
                    Math.min(y + h - 2.0f, y + nameplateHeight + 13.0f), LEATHER_SHEEN, 0x00121C32);
            float hy = y + nameplateHeight;
            batch.rect(x + 2.5f, hy - 0.5f, x + w - 2.5f, hy + 0.45f, 0xC4D0A658);
            batch.rect(x + 2.5f, hy + 0.45f, x + w - 2.5f, hy + 1.35f, 0x66000000);
            batch.rect(x + 6.0f, hy + 1.35f, x + w - 6.0f, hy + 1.95f, 0x528A6A35);
            batch.diamond(x + w * 0.5f, hy + 0.25f, 2.6f, 2.4f, BRASS_HI);
        } else {
            float sheenC = innerChamfer(chamfer, 1.2f);
            batch.topCrownOctagonV(x + 1.2f, y + 1.2f, w - 2.4f, Math.min(12.0f, h * 0.35f), sheenC,
                    LEATHER_SHEEN, 0x00121C32);
        }

        // Dual-layer mitered antique brushed brass border
        batch.strokeChamferOctagonRing(x, y, w, h, chamfer, 1.15f, BRASS_HI, BRASS, BRASS_SHADOW);
        if (w > 10.0f && h > 10.0f) {
            float inset = 2.5f;
            batch.strokeChamferOctagonRing(
                    x + inset, y + inset, w - inset * 2.0f, h - inset * 2.0f,
                    innerChamfer(chamfer, inset), 0.72f,
                    BRASS_INNER_HAIRLINE, BRASS_INNER_HAIRLINE, 0x4C47371F);
        }

        if (cornerRivets && w >= 28.0f && h >= 28.0f) {
            float ro = Math.max(4.8f, chamfer * 0.92f + 1.8f);
            appendCornerBrassRivet(batch, x + ro, y + ro, true);
            appendCornerBrassRivet(batch, x + w - ro, y + ro, true);
            appendCornerBrassRivet(batch, x + ro, y + h - ro, false);
            appendCornerBrassRivet(batch, x + w - ro, y + h - ro, false);
        }

        batch.end();
    }

    public static void appendCornerBrassRivet(VectorBatch batch, float cx, float cy, boolean upperHighlight) {
        batch.diamond(cx, cy + 0.35f, 2.0f, 2.0f, BRASS_SHADOW);
        batch.diamond(cx, cy, 1.4f, 1.4f, upperHighlight ? BRASS_HI : BRASS);
    }

    /**
     * Level +1: HSL Chroma-Preserving Faction Color Brightener.
     *
     * <p>Converts {@code rgb} to HSL, strictly preserves original hue, boosts dark colors
     * (such as deep killer crimson) up to {@code minLightness} while maintaining controlled
     * saturation in {@code [minSaturation, maxSaturation]} so red never washes out into pastel pink.
     * Near-achromatic grays ({@code S < 0.08}) preserve their neutral saturation without inventing hue.</p>
     */
    public static int liftColorHsl(int rgb, float minLightness, float minSaturation, float maxSaturation) {
        int outAlpha = (rgb >>> 24) == 0 ? 0xFF000000 : (rgb & 0xFF000000);
        float[] hsl = rgbToHsl(rgb);
        float h = hsl[0];
        float s = hsl[1];
        float l = hsl[2];

        float safeMinL = Mth.clamp(minLightness, 0.0f, 0.95f);
        float safeMinS = Mth.clamp(minSaturation, 0.0f, 1.0f);
        float safeMaxS = Mth.clamp(Math.max(safeMinS, maxSaturation), 0.0f, 1.0f);

        float liftedL = Math.max(l, safeMinL);
        float adjustedS;
        if (s < 0.08f) {
            // Preserve true neutral/achromatic grays without fabricating a red hue
            adjustedS = Math.min(s, safeMaxS);
        } else {
            adjustedS = Mth.clamp(s, safeMinS, safeMaxS);
            // Guard against overly high lightness washing high-chroma colors into white/pastel
            if (liftedL > 0.80f && l <= 0.80f) {
                liftedL = 0.80f;
            }
        }
        return outAlpha | (hslToRgb(h, adjustedS, liftedL) & 0x00FFFFFF);
    }

    /**
     * Standard Nocturnal role-accent HSL brightener ({@code L >= 0.56}, {@code S in [0.66, 0.88]}),
     * keeping dark crimson killer hues vivid on dark Morocco-leather & velvet ticket surfaces.
     */
    public static int liftRoleColorHsl(int rgb) {
        return liftColorHsl(rgb, 0.56f, 0.66f, 0.88f);
    }

    /**
     * Converts 24-bit or 32-bit RGB into {@code [hue (0..1), saturation (0..1), lightness (0..1)]}.
     */
    public static float[] rgbToHsl(int rgb) {
        float r = ((rgb >>> 16) & 0xFF) / 255.0f;
        float g = ((rgb >>> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;

        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float delta = max - min;
        float l = 0.5f * (max + min);

        if (delta <= 1.0e-5f) {
            return new float[]{0.0f, 0.0f, l};
        }

        float denom = 1.0f - Math.abs(2.0f * l - 1.0f);
        float s = denom <= 1.0e-5f ? 0.0f : Mth.clamp(delta / denom, 0.0f, 1.0f);

        float h;
        if (max == r) {
            h = ((g - b) / delta) % 6.0f;
        } else if (max == g) {
            h = ((b - r) / delta) + 2.0f;
        } else {
            h = ((r - g) / delta) + 4.0f;
        }
        h /= 6.0f;
        if (h < 0.0f) {
            h += 1.0f;
        }
        return new float[]{h, s, l};
    }

    /**
     * Converts {@code (h, s, l)} in {@code [0..1]} back into 24-bit {@code 0x00RRGGBB}.
     */
    public static int hslToRgb(float h, float s, float l) {
        float cs = Mth.clamp(s, 0.0f, 1.0f);
        float cl = Mth.clamp(l, 0.0f, 1.0f);
        if (cs <= 1.0e-5f) {
            int gray = Mth.clamp(Math.round(cl * 255.0f), 0, 255);
            return (gray << 16) | (gray << 8) | gray;
        }
        float wh = h - (float) Math.floor(h);
        float c = (1.0f - Math.abs(2.0f * cl - 1.0f)) * cs;
        float hp = wh * 6.0f;
        float x = c * (1.0f - Math.abs((hp % 2.0f) - 1.0f));
        float m = cl - 0.5f * c;

        float rf;
        float gf;
        float bf;
        int sector = (int) Math.floor(hp);
        switch (sector) {
            case 0 -> { rf = c; gf = x; bf = 0.0f; }
            case 1 -> { rf = x; gf = c; bf = 0.0f; }
            case 2 -> { rf = 0.0f; gf = c; bf = x; }
            case 3 -> { rf = 0.0f; gf = x; bf = c; }
            case 4 -> { rf = x; gf = 0.0f; bf = c; }
            default -> { rf = c; gf = 0.0f; bf = x; }
        }
        int ri = Mth.clamp(Math.round((rf + m) * 255.0f), 0, 255);
        int gi = Mth.clamp(Math.round((gf + m) * 255.0f), 0, 255);
        int bi = Mth.clamp(Math.round((bf + m) * 255.0f), 0, 255);
        return (ri << 16) | (gi << 8) | bi;
    }

    /**
     * Level +2: Anti-Banding Micro-Dithered Backdrop (zero 1.21 Gaussian blur).
     *
     * <p>Subdivides the screen into a fine multi-band concentric/vertical grid and applies
     * deterministic Bayer + interleaved-gradient spatial alpha dithering ({@code +-2/255})
     * across vertex alphas so dark-blue/black dim gradients exhibit zero 8-bit Mach banding.</p>
     */
    public static void drawDitheredBackdrop(
            GuiGraphics g, int width, int height, float baseAlpha, float vignetteExtraAlpha) {
        if (width <= 0 || height <= 0) {
            return;
        }
        float bA = Mth.clamp(baseAlpha, 0.0f, 0.98f);
        float vA = Mth.clamp(vignetteExtraAlpha, 0.0f, 0.98f);
        if (bA <= 0.001f && vA <= 0.001f) {
            return;
        }

        int cols = 12;
        int rows = 10;
        int[] nodeColors = new int[(cols + 1) * (rows + 1)];

        for (int iy = 0; iy <= rows; iy++) {
            float ny = iy / (float) rows;
            float dy = (ny - 0.5f) * 2.0f;
            for (int ix = 0; ix <= cols; ix++) {
                float nx = ix / (float) cols;
                float dx = (nx - 0.5f) * 2.0f;

                // Concentric + vertical peripheral vignette profile (0.0 at center -> 1.0 at corners)
                float edge = Mth.clamp(0.68f * dy * dy + 0.32f * dx * dx, 0.0f, 1.0f);
                float rawA255 = Mth.clamp(bA + vA * edge, 0.0f, 0.98f) * 255.0f;

                // Deterministic spatial Bayer + interleaved noise dither within [-2.0, +2.0] (/255)
                float bayer = BAYER_4X4_NORM[((iy & 3) << 2) | (ix & 3)];
                float ign = fract(52.9829189f * fract(0.06711056f * ix + 0.00583715f * iy)) - 0.5f;
                float dither = (0.65f * bayer + 0.35f * ign) * 4.0f; // +-2/255 peak amplitude

                int aInt = rawA255 <= 0.4f ? 0 : Mth.clamp(Math.round(rawA255 + (rawA255 > 2.5f ? dither : 0.0f)), 0, 252);
                // Keep center strictly neutral black (0x000000) while outer vignette carries subtle nocturnal ink
                int rTint = Math.round(2.0f * edge);
                int gTint = Math.round(4.0f * edge);
                int bTint = Math.round(9.0f * edge);
                nodeColors[iy * (cols + 1) + ix] = (aInt << 24) | (rTint << 16) | (gTint << 8) | bTint;
            }
        }

        VectorBatch batch = VectorBatch.begin(g);
        for (int iy = 0; iy < rows; iy++) {
            float y0 = (height * iy) / (float) rows;
            float y1 = (height * (iy + 1)) / (float) rows;
            int rowOff0 = iy * (cols + 1);
            int rowOff1 = (iy + 1) * (cols + 1);
            for (int ix = 0; ix < cols; ix++) {
                float x0 = (width * ix) / (float) cols;
                float x1 = (width * (ix + 1)) / (float) cols;
                batch.quadRaw(
                        x0, y0, nodeColors[rowOff0 + ix],
                        x1, y0, nodeColors[rowOff0 + ix + 1],
                        x1, y1, nodeColors[rowOff1 + ix + 1],
                        x0, y1, nodeColors[rowOff1 + ix]
                );
            }
        }
        batch.end();
    }

    /**
     * Level +2: Soft multi-ring warm tungsten ambient glow (zero shader blur).
     */
    public static void drawWarmTungstenGlow(
            GuiGraphics g, float cx, float cy, float radiusX, float radiusY, float intensity) {
        float k = Mth.clamp(intensity, 0.0f, 1.0f);
        if (k <= 0.005f || radiusX <= 1.0f || radiusY <= 1.0f) {
            return;
        }
        int rings = 6;
        VectorBatch batch = VectorBatch.begin(g);
        for (int i = rings; i >= 1; i--) {
            float frac = i / (float) rings;
            float rx = radiusX * frac;
            float ry = radiusY * frac;
            float falloff = (1.0f - frac * 0.82f);
            float dither = BAYER_4X4_NORM[i & 15] * 2.0f;
            int a = Mth.clamp(Math.round(22.0f * k * falloff + dither), 0, 64);
            if (a > 0) {
                float ch = Math.min(rx, ry) * 0.42f;
                batch.fillChamferOctagon(cx - rx, cy - ry, rx * 2.0f, ry * 2.0f, ch, (a << 24) | 0x00D8AC5E);
            }
        }
        batch.end();
    }

    private static float fract(float v) {
        return v - (float) Math.floor(v);
    }

    private static int lerpArgb(int c1, int c2, float t) {
        float k = Mth.clamp(t, 0.0f, 1.0f);
        int a1 = (c1 >>> 24) & 0xFF, r1 = (c1 >>> 16) & 0xFF, g1 = (c1 >>> 8) & 0xFF, b1 = c1 & 0xFF;
        int a2 = (c2 >>> 24) & 0xFF, r2 = (c2 >>> 16) & 0xFF, g2 = (c2 >>> 8) & 0xFF, b2 = c2 & 0xFF;
        int a = Math.round(a1 + (a2 - a1) * k);
        int r = Math.round(r1 + (r2 - r1) * k);
        int g = Math.round(g1 + (g2 - g1) * k);
        int b = Math.round(b1 + (b2 - b1) * k);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    // ==================== 6. Nocturnal Morocco Leather Tooltip Card ====================

    public static boolean isNocturnalTooltipScreen(@Nullable Screen screen) {
        if (screen == null) {
            return false;
        }
        if (screen instanceof LimitedInventoryScreen || screen instanceof PauseScreen) {
            return true;
        }
        String name = screen.getClass().getName();
        return name.startsWith("io.wifi.")
                || name.startsWith("org.agmas.")
                || name.startsWith("net.exmo.")
                || name.startsWith("pro.fazeclan.")
                || name.contains("habitrain");
    }

    /**
     * Renders a Midnight Morocco Leather & Dual-Line Antique Brass Chamfered Tooltip Card
     * at vertex depth {@code z} (replacing the legacy dark-brown rectangle).
     */
    public static void renderNocturnalTooltipFrame(
            GuiGraphics graphics, int x, int y, int width, int height, int z) {
        // Expand 5px around tight vanilla text bounds (x, y, width, height) so inner hairline at inset=2.0f
        // leaves a clean ~3px dark Morocco leather breathing margin on all 4 sides of the glyphs.
        float fx = x - 5.0f;
        float fy = y - 5.0f;
        float fw = width + 10.0f;
        float fh = height + 10.0f;
        float c = TOOLTIP_CHAMFER; // 3.5px 45-degree chamfer

        VectorBatch batch = VectorBatch.begin(graphics, (float) z);

        // 1) Subtle +2px drop shadow (soft 0x66000000)
        batch.fillChamferOctagon(fx + 2.0f, fy + 2.0f, fw, fh, outerChamfer(c, 0.3f), TOOLTIP_DROP_SHADOW);

        // 2) 3.5px 45-degree chamfered Level 0 Morocco leather fill (#131F36 -> #090F1D) + subtle cold sheen
        batch.fillChamferGradientOctagon(fx, fy, fw, fh, c, TOOLTIP_LEATHER_TOP, TOOLTIP_LEATHER_BOT);
        if (fh >= 14.0f) {
            batch.topCrownOctagonV(fx + 1.0f, fy + 1.0f, fw - 2.0f, Math.min(7.5f, fh * 0.35f),
                    innerChamfer(c, 1.0f), LEATHER_SHEEN, 0x00131F36);
        }

        // 3) Exact CHAMFER_INSET_K outer antique brass border (#F4D894 top-left -> #D0A658 mid -> #8A6A35 bottom-right)
        batch.strokeChamferOctagonRing(fx, fy, fw, fh, c, 1.0f, BRASS_HI, BRASS, BRASS_DIM);

        // 4) Inner recessed dark-brass hairline at inset = 2.0f (0x668A6A35), leaving clean 3px margin to (x, y, w, h)
        float innerInset = 2.0f;
        if (fw > innerInset * 2.0f + 4.0f && fh > innerInset * 2.0f + 4.0f) {
            batch.strokeChamferOctagonRing(
                    fx + innerInset,
                    fy + innerInset,
                    fw - innerInset * 2.0f,
                    fh - innerInset * 2.0f,
                    innerChamfer(c, innerInset),
                    0.72f,
                    BRASS_INNER_HAIRLINE,
                    BRASS_INNER_HAIRLINE,
                    BRASS_INNER_HAIRLINE
            );
        }

        // 5) Optional subtle horizontal brass hair-rule in the inter-line gap after line 0 (y + 10..11) for multi-line tooltips
        // Vanilla TooltipRenderUtil places line 0 at [y .. y+9] (+2px title gap) and line 1 at [y+12 ..], so y+10.3..10.85 never touches descenders.
        if (height >= 20 && width >= 12) {
            batch.rect(x - 1.0f, y + 10.25f, x + width + 1.0f, y + 10.85f, 0x2ED0A658);
        }

        // 6) Micro brass corner pins seated strictly inside the outer-to-inner bevel channel (never crossing x-2.2 / y-2.2)
        if (fw >= 20.0f && fh >= 16.0f) {
            appendTooltipCornerTick(batch, fx + 2.2f, fy + 2.2f, 1.0f, 1.0f, BRASS_HI);
            appendTooltipCornerTick(batch, fx + fw - 2.2f, fy + 2.2f, -1.0f, 1.0f, BRASS);
            appendTooltipCornerTick(batch, fx + 2.2f, fy + fh - 2.2f, 1.0f, -1.0f, BRASS);
            appendTooltipCornerTick(batch, fx + fw - 2.2f, fy + fh - 2.2f, -1.0f, -1.0f, BRASS_DIM);
        }

        batch.end();
    }

    private static void appendTooltipCornerTick(
            VectorBatch batch, float ox, float oy, float dx, float dy, int color) {
        int tickCol = (0xB8 << 24) | (color & 0x00FFFFFF);
        batch.line(ox, oy, ox + dx * 2.2f, oy, 0.6f, tickCol);
        batch.line(ox, oy, ox, oy + dy * 2.2f, 0.6f, tickCol);
        batch.diamond(ox + dx * 0.25f, oy + dy * 0.25f, 0.75f, 0.75f, color);
    }

    // ==================== 7. Fixed <= 2ms Sub-Stepped 2nd-Order Spring & Modal Choreography ====================

    public static float easeInCubic(float t) {
        float u = Mth.clamp(t, 0.0f, 1.0f);
        return u * u * u;
    }

    public static float easeOutCubic(float t) {
        float u = 1.0f - Mth.clamp(t, 0.0f, 1.0f);
        return 1.0f - u * u * u;
    }

    /**
     * Frame-rate independent 1D damped harmonic spring integrated with a fixed {@code <= 2ms}
     * 2nd-order midpoint (RK2) sub-step loop so {@code 30 FPS} and {@code 240 FPS} converge
     * identically while preserving continuous velocity across mid-flight target reversals.
     */
    public static final class Spring1D {
        public static final float MAX_SUBSTEP_SEC = 0.002f;
        public static final float MAX_DT_SEC = 0.1f;

        private float pos;
        private float vel;

        public Spring1D() {
            this(0.0f);
        }

        public Spring1D(float initialPos) {
            this.pos = initialPos;
            this.vel = 0.0f;
        }

        public float pos() {
            return pos;
        }

        public float vel() {
            return vel;
        }

        public void snap(float value) {
            this.pos = value;
            this.vel = 0.0f;
        }

        public boolean isAtRest(float target, float posEps, float velEps) {
            return Math.abs(target - pos) <= posEps && Math.abs(vel) <= velEps;
        }

        public float step(float target, float dtSec, float omega, float zeta, boolean lowMotion) {
            if (lowMotion || omega <= 0.0f) {
                this.pos = target;
                this.vel = 0.0f;
                return this.pos;
            }
            if (Float.isNaN(dtSec) || dtSec <= 0.0f) {
                return this.pos;
            }
            float totalDt = Math.min(dtSec, MAX_DT_SEC);
            int substeps = Math.max(1, (int) Math.ceil(totalDt / MAX_SUBSTEP_SEC));
            float h = totalDt / substeps;
            float w2 = omega * omega;
            float twoZetaW = 2.0f * Math.max(0.0f, zeta) * omega;

            float x = this.pos;
            float v = this.vel;
            for (int i = 0; i < substeps; i++) {
                float a0 = -w2 * (x - target) - twoZetaW * v;
                float xMid = x + 0.5f * h * v;
                float vMid = v + 0.5f * h * a0;
                float aMid = -w2 * (xMid - target) - twoZetaW * vMid;
                x += h * vMid;
                v += h * aMid;
            }

            if (Math.abs(target - x) < 1.0e-4f && Math.abs(v) < 1.0e-3f) {
                x = target;
                v = 0.0f;
            }
            this.pos = x;
            this.vel = v;
            return this.pos;
        }
    }

    /**
     * Asymmetric modal transition & card stagger choreographer:
     * <ul>
     *   <li>Agile entrance spring ({@code omega = 24.0f, zeta = 0.88f});</li>
     *   <li>Crisp {@code 135ms} {@code easeInCubic} exit on {@link #beginClose(Runnable)};</li>
     *   <li>Per-item stagger ({@code 25..35ms} step, default {@code 28ms});</li>
     *   <li>Deterministic {@link #seekForAudit(float, boolean)} keyframe hook.</li>
     * </ul>
     */
    public static final class ModalTransition {
        public static final float ENTRY_OMEGA = 24.0f;
        public static final float ENTRY_ZETA = 0.88f;
        public static final float EXIT_DURATION_SEC = 0.135f;
        public static final float DEFAULT_STAGGER_STEP_MS = 28.0f;
        public static final float DEFAULT_STAGGER_ITEM_MS = 150.0f;
        public static final float AUDIT_ENTRY_REF_SEC = 0.240f;
        private static final int MAX_STAGGER_SLOTS = 12;

        private final Spring1D entrySpring = new Spring1D(0.0f);
        private float elapsedEntrySec = 0.0f;
        private boolean closing = false;
        private boolean closeCompleted = false;
        private float exitElapsedSec = 0.0f;
        private float exitStartVisual = 1.0f;
        private @Nullable Runnable onClosedCallback = null;
        private long lastFrameMs = -1L;
        private boolean auditFrozen = false;

        public ModalTransition() {
            this.entrySpring.snap(0.0f);
        }

        public void open(boolean lowMotion) {
            this.closing = false;
            this.closeCompleted = false;
            this.onClosedCallback = null;
            this.exitElapsedSec = 0.0f;
            this.exitStartVisual = 1.0f;
            this.lastFrameMs = -1L;
            this.auditFrozen = false;
            if (lowMotion) {
                this.entrySpring.snap(1.0f);
                this.elapsedEntrySec = 10.0f;
            } else {
                this.entrySpring.snap(0.0f);
                this.elapsedEntrySec = 0.0f;
            }
        }

        public void retriggerStagger(boolean lowMotion) {
            if (!closing && !auditFrozen) {
                this.elapsedEntrySec = lowMotion ? 10.0f : 0.0f;
            }
        }

        public void update(long nowMs, boolean lowMotion) {
            if (auditFrozen) {
                return;
            }
            if (lastFrameMs < 0L) {
                lastFrameMs = nowMs;
                // Advance an initial 8ms slice on first render frame so entrance begins immediately without a blank frame
                step(lowMotion ? 0.0f : 0.008f, lowMotion);
                return;
            }
            float dt = Mth.clamp((nowMs - lastFrameMs) / 1000.0f, 0.0f, Spring1D.MAX_DT_SEC);
            lastFrameMs = nowMs;
            step(dt, lowMotion);
        }

        public void step(float dtSec, boolean lowMotion) {
            if (auditFrozen || closeCompleted) {
                return;
            }
            if (lowMotion) {
                if (closing) {
                    exitElapsedSec = EXIT_DURATION_SEC;
                    entrySpring.snap(0.0f);
                    fireCloseComplete();
                } else {
                    entrySpring.snap(1.0f);
                    elapsedEntrySec = 10.0f;
                }
                return;
            }
            float dt = Mth.clamp(dtSec, 0.0f, Spring1D.MAX_DT_SEC);
            if (!closing) {
                elapsedEntrySec += dt;
                entrySpring.step(1.0f, dt, ENTRY_OMEGA, ENTRY_ZETA, false);
            } else {
                exitElapsedSec += dt;
                if (exitElapsedSec >= EXIT_DURATION_SEC) {
                    exitElapsedSec = EXIT_DURATION_SEC;
                    fireCloseComplete();
                }
            }
        }

        public void beginClose(@Nullable Runnable onClosed) {
            beginClose(onClosed, SleeperModalChrome.isLowMotion());
        }

        public void beginClose(@Nullable Runnable onClosed, boolean lowMotion) {
            if (closeCompleted) {
                return;
            }
            this.auditFrozen = false;
            if (lowMotion) {
                this.closing = true;
                this.exitStartVisual = 0.0f;
                this.exitElapsedSec = EXIT_DURATION_SEC;
                this.onClosedCallback = onClosed;
                fireCloseComplete();
                return;
            }
            if (this.closing) {
                if (onClosed != null) {
                    this.onClosedCallback = onClosed;
                }
                return;
            }
            this.closing = true;
            this.exitElapsedSec = 0.0f;
            this.exitStartVisual = Mth.clamp(visualProgress(), 0.08f, 1.0f);
            this.onClosedCallback = onClosed;
        }

        public void forceFinishClose() {
            if (!closeCompleted) {
                this.auditFrozen = false;
                this.closing = true;
                this.exitElapsedSec = EXIT_DURATION_SEC;
                fireCloseComplete();
            }
        }

        private void fireCloseComplete() {
            if (closeCompleted) {
                return;
            }
            closeCompleted = true;
            Runnable cb = this.onClosedCallback;
            this.onClosedCallback = null;
            if (cb != null) {
                cb.run();
            }
        }

        public boolean isClosing() {
            return closing;
        }

        public boolean isCloseCompleted() {
            return closeCompleted;
        }

        public boolean isAuditFrozen() {
            return auditFrozen;
        }

        public float visualProgress() {
            if (!closing) {
                return Mth.clamp(entrySpring.pos(), 0.0f, 1.08f);
            }
            float u = Mth.clamp(exitElapsedSec / EXIT_DURATION_SEC, 0.0f, 1.0f);
            return exitStartVisual * (1.0f - easeInCubic(u));
        }

        public float alpha() {
            if (!closing) {
                return Mth.clamp(visualProgress(), 0.0f, 1.0f);
            }
            float u = Mth.clamp(exitElapsedSec / EXIT_DURATION_SEC, 0.0f, 1.0f);
            float fade = (1.0f - u) * (1.0f - 0.35f * u);
            return Mth.clamp(exitStartVisual * fade, 0.0f, 1.0f);
        }

        /**
         * Integer-pixel vertical offset (slides up from {@code +10px -> 0px} on entry,
         * drops {@code 0px -> +6px} on exit) so all fonts maintain 100% crisp 1.0f integer scale.
         */
        public int yOffsetPx() {
            if (!closing) {
                return Math.round((1.0f - Mth.clamp(visualProgress(), 0.0f, 1.08f)) * 10.0f);
            }
            float u = Mth.clamp(exitElapsedSec / EXIT_DURATION_SEC, 0.0f, 1.0f);
            float drop = Mth.clamp(0.50f * u + 0.50f * easeInCubic(u), 0.0f, 1.0f);
            return Math.round(drop * 6.0f);
        }

        public float stagger(int index) {
            return stagger(index, DEFAULT_STAGGER_STEP_MS, DEFAULT_STAGGER_ITEM_MS);
        }

        public float stagger(int index, float stepMs, float itemDurationMs) {
            if (closing) {
                return alpha();
            }
            if (elapsedEntrySec >= 9.0f) {
                return 1.0f;
            }
            int safeIndex = Mth.clamp(index, 0, MAX_STAGGER_SLOTS);
            float elapsedMs = elapsedEntrySec * 1000.0f;
            float delayMs = safeIndex * Math.max(0.0f, stepMs);
            float durationMs = Math.max(1.0f, itemDurationMs);
            float raw = Mth.clamp((elapsedMs - delayMs) / durationMs, 0.0f, 1.0f);
            return easeOutCubic(raw);
        }

        /**
         * Deterministically seeks and freezes the transition at {@code normalizedPhase} in {@code [0..1]}
         * (e.g. {@code seekForAudit(0.20f, false)} for 20% entry or {@code seekForAudit(0.60f, true)} for 60% exit).
         */
        public void seekForAudit(float normalizedPhase, boolean exiting) {
            float p = Mth.clamp(normalizedPhase, 0.0f, 1.0f);
            this.auditFrozen = true;
            this.closeCompleted = false;
            if (!exiting) {
                this.closing = false;
                this.exitElapsedSec = 0.0f;
                this.exitStartVisual = 1.0f;
                this.entrySpring.snap(0.0f);
                float targetTime = p * AUDIT_ENTRY_REF_SEC;
                this.elapsedEntrySec = targetTime;
                float rem = targetTime;
                while (rem > 1.0e-6f) {
                    float chunk = Math.min(rem, 0.05f);
                    this.entrySpring.step(1.0f, chunk, ENTRY_OMEGA, ENTRY_ZETA, false);
                    rem -= chunk;
                }
            } else {
                this.closing = true;
                this.entrySpring.snap(1.0f);
                this.elapsedEntrySec = AUDIT_ENTRY_REF_SEC;
                this.exitStartVisual = 1.0f;
                this.exitElapsedSec = p * EXIT_DURATION_SEC;
            }
        }

        public void clearAuditFreeze() {
            this.auditFrozen = false;
            this.lastFrameMs = -1L;
        }
    }

    // ==================== 8. Typography Alpha Guard & Fixed-Cell Monospace Digits ====================

    /**
     * Guards against Minecraft {@code Font.adjustColor}'s {@code (argb & 0xFC000000) == 0} trap,
     * which renders {@code alpha < 4} as 100% opaque {@code 0xFF}!
     */
    public static boolean isRenderableTextAlpha(int argb) {
        return (argb >>> 24) >= MIN_RENDERABLE_TEXT_ALPHA;
    }

    /**
     * Modulates {@code rgbOrArgb} by {@code alpha} ({@code 0..1}) while zeroing out unsafe
     * {@code alpha < 8} values so fading strings never flash opaque.
     */
    public static int withSafeTextAlpha(int rgbOrArgb, float alpha) {
        int baseA = (rgbOrArgb >>> 24) == 0 ? 255 : ((rgbOrArgb >>> 24) & 0xFF);
        int outA = Mth.clamp(Math.round(baseA * Mth.clamp(alpha, 0.0f, 1.0f)), 0, 255);
        if (outA < MIN_RENDERABLE_TEXT_ALPHA) {
            return rgbOrArgb & 0x00FFFFFF;
        }
        return (outA << 24) | (rgbOrArgb & 0x00FFFFFF);
    }

    public static void drawSafeString(
            GuiGraphics g, Font font, @Nullable String text, int x, int y, int argb, boolean shadow) {
        if (text == null || text.isEmpty()) {
            return;
        }
        int effective = withSafeTextAlpha(argb, currentUiAlpha());
        if (!isRenderableTextAlpha(effective)) {
            return;
        }
        g.drawString(font, text, x, y, effective, shadow);
    }

    public static void drawSafeString(
            GuiGraphics g, Font font, @Nullable Component text, int x, int y, int argb, boolean shadow) {
        if (text == null) {
            return;
        }
        int effective = withSafeTextAlpha(argb, currentUiAlpha());
        if (!isRenderableTextAlpha(effective)) {
            return;
        }
        g.drawString(font, text, x, y, effective, shadow);
    }

    public static int monospaceCellAdvance(@Nullable Font font, char ch) {
        if (ch >= '0' && ch <= '9') {
            return MONO_DIGIT_CELL_W; // Fixed 6px integer cell advance for digits 0..9
        }
        return switch (ch) {
            case ':', '.' -> MONO_PUNCT_NARROW_W;
            case '-', '+' -> MONO_SIGN_CELL_W;
            case '%' -> MONO_DIGIT_CELL_W;
            case ' ' -> 4;
            default -> font != null ? font.width(charToString(ch)) : MONO_DIGIT_CELL_W;
        };
    }

    public static int monospaceWidth(@Nullable Font font, @Nullable String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (int i = 0; i < text.length(); i++) {
            total += monospaceCellAdvance(font, text.charAt(i));
        }
        return total;
    }

    /**
     * Renders digits {@code 0..9}, {@code :}, {@code -}, {@code .}, {@code %} on fixed integer cell
     * advances ({@code 6px} for digits) so countdowns, prices, and distances never jitter horizontally.
     * Skips rendering whenever {@code (argb >>> 24) < 8}.
     */
    public static int drawMonospaceString(
            GuiGraphics g, Font font, @Nullable String text, int x, int y, int argb, boolean shadow) {
        if (text == null || text.isEmpty()) {
            return x;
        }
        int effective = withSafeTextAlpha(argb, currentUiAlpha());
        if (!isRenderableTextAlpha(effective)) {
            return x;
        }
        int cursorX = x;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            int cellW = monospaceCellAdvance(font, ch);
            if (ch != ' ') {
                String glyph = charToString(ch);
                int glyphW = font.width(glyph);
                int dx = (cellW - glyphW) / 2;
                g.drawString(font, glyph, cursorX + dx, y, effective, shadow);
            }
            cursorX += cellW;
        }
        return cursorX;
    }

    /**
     * {@link FakeGuiGraphics} companion overload for 20-TPS cached HUD numeric strings.
     */
    public static int drawMonospaceString(
            FakeGuiGraphics g, Font font, @Nullable String text, int x, int y, int argb, boolean shadow) {
        if (text == null || text.isEmpty() || !isRenderableTextAlpha(argb)) {
            return x;
        }
        int cursorX = x;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            int cellW = monospaceCellAdvance(font, ch);
            if (ch != ' ') {
                String glyph = charToString(ch);
                int glyphW = font.width(glyph);
                int dx = (cellW - glyphW) / 2;
                g.drawString(font, glyph, cursorX + dx, y, argb, shadow);
            }
            cursorX += cellW;
        }
        return cursorX;
    }

    private static String charToString(char ch) {
        return ch < ASCII_CHAR_TABLE.length ? ASCII_CHAR_TABLE[ch] : String.valueOf(ch);
    }

    // ==================== 9. Immediate-Mode 2D Mitered Vector Batch ====================

    public static final class VectorBatch {
        private final Matrix4f pose;
        private final float z;
        private final float alphaMul;
        private float[] pos = new float[256];
        private int[] col = new int[128];
        private int count;

        private VectorBatch(GuiGraphics g, float z) {
            g.flush();
            this.pose = new Matrix4f(g.pose().last().pose());
            this.z = z;
            this.alphaMul = currentUiAlpha();
        }

        public static VectorBatch begin(GuiGraphics g) {
            return new VectorBatch(g, 0.0f);
        }

        public static VectorBatch begin(GuiGraphics g, float z) {
            return new VectorBatch(g, z);
        }

        public void end() {
            if (count == 0) {
                return;
            }
            BufferBuilder builder = Tesselator.getInstance()
                    .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i < count; i++) {
                builder.addVertex(pose, pos[i * 2], pos[i * 2 + 1], z).setColor(col[i]);
            }
            MeshData mesh = builder.build();
            if (mesh == null) {
                return;
            }
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            RenderSystem.disableDepthTest();
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            try {
                BufferUploader.drawWithShader(mesh);
            } finally {
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                RenderSystem.enableCull();
                RenderSystem.disableDepthTest();
                RenderSystem.disableBlend();
            }
        }

        private int modAlpha(int argb) {
            if (alphaMul >= 0.999f) {
                return argb;
            }
            int a = Math.round(((argb >>> 24) & 0xFF) * alphaMul);
            return (Mth.clamp(a, 0, 255) << 24) | (argb & 0x00FFFFFF);
        }

        private void v(float x, float y, int argb) {
            vRaw(x, y, modAlpha(argb));
        }

        private void vRaw(float x, float y, int rawArgb) {
            if (count == col.length) {
                col = Arrays.copyOf(col, col.length * 2);
                pos = Arrays.copyOf(pos, pos.length * 2);
            }
            pos[count * 2] = x;
            pos[count * 2 + 1] = y;
            col[count++] = rawArgb;
        }

        public void quadRaw(float x0, float y0, int c0, float x1, float y1, int c1,
                            float x2, float y2, int c2, float x3, float y3, int c3) {
            vRaw(x0, y0, c0);
            vRaw(x1, y1, c1);
            vRaw(x2, y2, c2);
            vRaw(x3, y3, c3);
        }

        public void quad(float x0, float y0, int c0, float x1, float y1, int c1,
                         float x2, float y2, int c2, float x3, float y3, int c3) {
            v(x0, y0, c0);
            v(x1, y1, c1);
            v(x2, y2, c2);
            v(x3, y3, c3);
        }

        public void tri(float x0, float y0, int c0, float x1, float y1, int c1, float x2, float y2, int c2) {
            quad(x0, y0, c0, x1, y1, c1, x2, y2, c2, x2, y2, c2);
        }

        public void rect(float x0, float y0, float x1, float y1, int c) {
            quad(x0, y0, c, x1, y0, c, x1, y1, c, x0, y1, c);
        }

        public void rectV(float x0, float y0, float x1, float y1, int top, int bot) {
            quad(x0, y0, top, x1, y0, top, x1, y1, bot, x0, y1, bot);
        }

        public void rectH(float x0, float y0, float x1, float y1, int left, int right) {
            quad(x0, y0, left, x1, y0, right, x1, y1, right, x0, y1, left);
        }

        public void line(float x0, float y0, float x1, float y1, float width, int c) {
            float dx = x1 - x0;
            float dy = y1 - y0;
            float len = Mth.sqrt(dx * dx + dy * dy);
            if (len < 1.0e-4f) {
                return;
            }
            float nx = -dy / len * (width * 0.5f);
            float ny = dx / len * (width * 0.5f);
            quad(x0 + nx, y0 + ny, c, x1 + nx, y1 + ny, c, x1 - nx, y1 - ny, c, x0 - nx, y0 - ny, c);
        }

        public void diamond(float cx, float cy, float rx, float ry, int c) {
            quad(cx, cy - ry, c, cx + rx, cy, c, cx, cy + ry, c, cx - rx, cy, c);
        }

        public void hollowDiamond(float cx, float cy, float rx, float ry, float thickness, int c) {
            float irx = Math.max(0.0f, rx - thickness * 1.4142135f);
            float iry = Math.max(0.0f, ry - thickness * 1.4142135f);
            if (irx <= 0.05f || iry <= 0.05f) {
                diamond(cx, cy, rx, ry, c);
                return;
            }
            quad(cx, cy - ry, c, cx + rx, cy, c, cx + irx, cy, c, cx, cy - iry, c);
            quad(cx + rx, cy, c, cx, cy + ry, c, cx, cy + iry, c, cx + irx, cy, c);
            quad(cx, cy + ry, c, cx - rx, cy, c, cx - irx, cy, c, cx, cy + iry, c);
            quad(cx - rx, cy, c, cx, cy - ry, c, cx, cy - iry, c, cx - irx, cy, c);
        }

        public void ring(float cx, float cy, float rIn, float rOut, int segs, int c) {
            for (int i = 0; i < segs; i++) {
                float a0 = i * Mth.TWO_PI / segs;
                float a1 = (i + 1) * Mth.TWO_PI / segs;
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
                float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                quad(cx + c0 * rOut, cy + s0 * rOut, c,
                        cx + c1 * rOut, cy + s1 * rOut, c,
                        cx + c1 * rIn, cy + s1 * rIn, c,
                        cx + c0 * rIn, cy + s0 * rIn, c);
            }
        }

        public void halfDiscLeft(float cx, float cy, float r, int c) {
            int segs = 8;
            for (int i = 0; i < segs; i++) {
                float a0 = Mth.HALF_PI + i * Mth.PI / segs;
                float a1 = Mth.HALF_PI + (i + 1) * Mth.PI / segs;
                tri(cx, cy, c,
                        cx + Mth.cos(a0) * r, cy + Mth.sin(a0) * r, c,
                        cx + Mth.cos(a1) * r, cy + Mth.sin(a1) * r, c);
            }
        }

        public void disc(float cx, float cy, float r, int segs, int c) {
            for (int i = 0; i < segs; i++) {
                float a0 = i * Mth.TWO_PI / segs;
                float a1 = (i + 1) * Mth.TWO_PI / segs;
                tri(cx, cy, c,
                        cx + Mth.cos(a0) * r, cy + Mth.sin(a0) * r, c,
                        cx + Mth.cos(a1) * r, cy + Mth.sin(a1) * r, c);
            }
        }

        public void halfDiscRight(float cx, float cy, float r, int c) {
            int segs = 8;
            for (int i = 0; i < segs; i++) {
                float a0 = -Mth.HALF_PI + i * Mth.PI / segs;
                float a1 = -Mth.HALF_PI + (i + 1) * Mth.PI / segs;
                tri(cx, cy, c,
                        cx + Mth.cos(a0) * r, cy + Mth.sin(a0) * r, c,
                        cx + Mth.cos(a1) * r, cy + Mth.sin(a1) * r, c);
            }
        }

        public void halfRingRight(float cx, float cy, float rIn, float rOut, int segs, int c) {
            for (int i = 0; i < segs; i++) {
                float a0 = -Mth.HALF_PI + i * Mth.PI / segs;
                float a1 = -Mth.HALF_PI + (i + 1) * Mth.PI / segs;
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
                float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                quad(cx + c0 * rOut, cy + s0 * rOut, c,
                        cx + c1 * rOut, cy + s1 * rOut, c,
                        cx + c1 * rIn, cy + s1 * rIn, c,
                        cx + c0 * rIn, cy + s0 * rIn, c);
            }
        }

        public void ticketOutlineDualNotch(
                float x,
                float y,
                float w,
                float h,
                float outerChamfer,
                float notchRadius,
                float thickness,
                int topLeftArgb,
                int midArgb,
                int bottomRightArgb
        ) {
            if (thickness <= 1.0e-4f || w <= thickness * 2.0f || h <= thickness * 2.0f) {
                return;
            }
            float c0 = Math.max(0.0f, Math.min(outerChamfer, Math.min(w, h) * 0.49f));
            float iw = w - 2.0f * thickness;
            float ih = h - 2.0f * thickness;
            float ix = x + thickness;
            float iy = y + thickness;
            float c1 = Math.min(innerChamfer(c0, thickness), Math.min(iw, ih) * 0.49f);

            float ox0 = x, ox1 = x + w;
            float oy0 = y, oy1 = y + h;
            float ix0 = ix, ix1 = ix + iw;
            float iy0 = iy, iy1 = iy + ih;
            float midY = y + h * 0.5f;

            float p0x = ox0 + c0, p0y = oy0;
            float p1x = ox1 - c0, p1y = oy0;
            float p2x = ox1,      p2y = oy0 + c0;
            float p3x = ox1,      p3y = oy1 - c0;
            float p4x = ox1 - c0, p4y = oy1;
            float p5x = ox0 + c0, p5y = oy1;
            float p6x = ox0,      p6y = oy1 - c0;
            float p7x = ox0,      p7y = oy0 + c0;

            float q0x = ix0 + c1, q0y = iy0;
            float q1x = ix1 - c1, q1y = iy0;
            float q2x = ix1,      q2y = iy0 + c1;
            float q3x = ix1,      q3y = iy1 - c1;
            float q4x = ix1 - c1, q4y = iy1;
            float q5x = ix0 + c1, q5y = iy1;
            float q6x = ix0,      q6y = iy1 - c1;
            float q7x = ix0,      q7y = iy0 + c1;

            // Top & upper-right bevel
            quad(p0x, p0y, topLeftArgb, p1x, p1y, topLeftArgb, q1x, q1y, topLeftArgb, q0x, q0y, topLeftArgb);
            quad(p1x, p1y, topLeftArgb, p2x, p2y, midArgb, q2x, q2y, midArgb, q1x, q1y, topLeftArgb);

            float upperStop = midY - notchRadius;
            float lowerStart = midY + notchRadius;

            // Right edge split around semicircular punch notch
            if (upperStop > q2y) {
                quad(p2x, p2y, midArgb, p2x, upperStop, midArgb, q2x, upperStop, midArgb, q2x, q2y, midArgb);
            }
            if (q3y > lowerStart) {
                quad(p3x, lowerStart, bottomRightArgb, p3x, p3y, bottomRightArgb, q3x, q3y, bottomRightArgb, q3x, lowerStart, bottomRightArgb);
            }

            // Lower-right bevel, bottom, lower-left bevel
            quad(p3x, p3y, bottomRightArgb, p4x, p4y, bottomRightArgb, q4x, q4y, bottomRightArgb, q3x, q3y, bottomRightArgb);
            quad(p4x, p4y, bottomRightArgb, p5x, p5y, bottomRightArgb, q5x, q5y, bottomRightArgb, q4x, q4y, bottomRightArgb);
            quad(p5x, p5y, bottomRightArgb, p6x, p6y, midArgb, q6x, q6y, midArgb, q5x, q5y, bottomRightArgb);

            // Left edge split around semicircular punch notch
            if (q6y > lowerStart) {
                quad(p6x, p6y, midArgb, p6x, lowerStart, midArgb, q6x, lowerStart, midArgb, q6x, q6y, midArgb);
            }
            if (upperStop > q7y) {
                quad(p7x, upperStop, topLeftArgb, p7x, p7y, topLeftArgb, q7x, q7y, topLeftArgb, q7x, upperStop, topLeftArgb);
            }

            // Upper-left bevel
            quad(p7x, p7y, topLeftArgb, p0x, p0y, topLeftArgb, q0x, q0y, topLeftArgb, q7x, q7y, topLeftArgb);
        }

        public void halfRingLeft(float cx, float cy, float rIn, float rOut, int segs, int c) {
            for (int i = 0; i < segs; i++) {
                float a0 = Mth.HALF_PI + i * Mth.PI / segs;
                float a1 = Mth.HALF_PI + (i + 1) * Mth.PI / segs;
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
                float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                quad(cx + c0 * rOut, cy + s0 * rOut, c,
                        cx + c1 * rOut, cy + s1 * rOut, c,
                        cx + c1 * rIn, cy + s1 * rIn, c,
                        cx + c0 * rIn, cy + s0 * rIn, c);
            }
        }

        public void fillChamferOctagon(float x, float y, float w, float h, float chamfer, int argb) {
            fillChamferGradientOctagon(x, y, w, h, chamfer, argb, argb);
        }

        public void fillChamferGradientOctagon(float x, float y, float w, float h, float chamfer, int top, int bot) {
            if (w <= 0.0f || h <= 0.0f) {
                return;
            }
            float k = Math.max(0.0f, Math.min(chamfer, Math.min(w, h) * 0.49f));
            if (k <= 0.05f) {
                rectV(x, y, x + w, y + h, top, bot);
                return;
            }
            int upper = lerpArgb(top, bot, k / Math.max(1.0f, h));
            int lower = lerpArgb(top, bot, (h - k) / Math.max(1.0f, h));
            quad(x + k, y, top, x + w - k, y, top, x + w, y + k, upper, x, y + k, upper);
            quad(x, y + k, upper, x + w, y + k, upper, x + w, y + h - k, lower, x, y + h - k, lower);
            quad(x, y + h - k, lower, x + w, y + h - k, lower, x + w - k, y + h, bot, x + k, y + h, bot);
        }

        public void topCrownOctagonV(float x, float y, float w, float h, float chamfer, int top, int bot) {
            if (w <= 0.0f || h <= 0.0f) {
                return;
            }
            float k = Math.max(0.0f, Math.min(chamfer, Math.min(w * 0.48f, h * 0.90f)));
            int upper = lerpArgb(top, bot, k / Math.max(1.0f, h));
            quad(x + k, y, top, x + w - k, y, top, x + w, y + k, upper, x, y + k, upper);
            quad(x, y + k, upper, x + w, y + k, upper, x + w, y + h, bot, x, y + h, bot);
        }

        public void bottomCrownOctagonV(float x, float y, float w, float h, float chamfer, int top, int bot) {
            if (w <= 0.0f || h <= 0.0f) {
                return;
            }
            float k = Math.max(0.0f, Math.min(chamfer, Math.min(w * 0.48f, h * 0.90f)));
            int lower = lerpArgb(top, bot, (h - k) / Math.max(1.0f, h));
            quad(x, y, top, x + w, y, top, x + w, y + h - k, lower, x, y + h - k, lower);
            quad(x, y + h - k, lower, x + w, y + h - k, lower, x + w - k, y + h, bot, x + k, y + h, bot);
        }

        /**
         * Fills a 45-degree chamfered ticket polygon with true semicircular punch cutouts of {@code notchRadius}
         * carved cleanly out of BOTH the left ({@code x, y + h/2}) and right ({@code x + w, y + h/2}) edges.
         * Zero pixels are emitted inside either semicircular punch hole so underlying velvet trays show through
         * accurately at every transition alpha without cover-up discs.
         */
        public void fillTicketGradientDualNotch(
                float x, float y, float w, float h, float chamfer, float notchRadius, int top, int bot) {
            if (w <= 0.0f || h <= 0.0f) {
                return;
            }
            float k = Math.max(0.0f, Math.min(chamfer, Math.min(w, h) * 0.49f));
            float midY = y + h * 0.5f;
            float maxR = Math.max(0.0f, (h * 0.5f) - k - 0.15f);
            float r = Math.max(0.0f, Math.min(notchRadius, Math.min(maxR, w * 0.35f)));
            if (r <= 0.05f) {
                fillChamferGradientOctagon(x, y, w, h, k, top, bot);
                return;
            }
            float invH = 1.0f / Math.max(1.0f, h);
            if (k > 0.05f) {
                int cTopBevel = lerpArgb(top, bot, k * invH);
                quad(x + k, y, top, x + w - k, y, top, x + w, y + k, cTopBevel, x, y + k, cTopBevel);
            }
            float upperStop = midY - r;
            if (upperStop > y + k) {
                int c0 = lerpArgb(top, bot, k * invH);
                int c1 = lerpArgb(top, bot, (upperStop - y) * invH);
                quad(x, y + k, c0, x + w, y + k, c0, x + w, upperStop, c1, x, upperStop, c1);
            }
            int segs = 8;
            for (int i = 0; i < segs; i++) {
                float a0 = -Mth.HALF_PI + i * Mth.PI / segs;
                float a1 = -Mth.HALF_PI + (i + 1) * Mth.PI / segs;
                float y0 = midY + Mth.sin(a0) * r;
                float y1 = midY + Mth.sin(a1) * r;
                float dx0 = Math.max(0.0f, Mth.cos(a0) * r);
                float dx1 = Math.max(0.0f, Mth.cos(a1) * r);
                int c0 = lerpArgb(top, bot, Mth.clamp((y0 - y) * invH, 0.0f, 1.0f));
                int c1 = lerpArgb(top, bot, Mth.clamp((y1 - y) * invH, 0.0f, 1.0f));
                quad(x + dx0, y0, c0, (x + w) - dx0, y0, c0, (x + w) - dx1, y1, c1, x + dx1, y1, c1);
            }
            float lowerStart = midY + r;
            float botBevelY = y + h - k;
            if (botBevelY > lowerStart) {
                int c0 = lerpArgb(top, bot, (lowerStart - y) * invH);
                int c1 = lerpArgb(top, bot, (botBevelY - y) * invH);
                quad(x, lowerStart, c0, x + w, lowerStart, c0, x + w, botBevelY, c1, x, botBevelY, c1);
            }
            if (k > 0.05f) {
                int cBotBevel = lerpArgb(top, bot, (botBevelY - y) * invH);
                quad(x, botBevelY, cBotBevel, x + w, botBevelY, cBotBevel, x + w - k, y + h, bot, x + k, y + h, bot);
            }
        }

        /**
         * Fills a right-hand ticket validation stub {@code [seamX .. rightInnerX]} with inner right chamfers
         * while carving cleanly around the right-edge semicircular conductor punch cutout at
         * {@code (notchCenterX, notchCenterY, notchRadius)}.
         */
        public void fillRightStubWithNotch(
                float seamX,
                float y,
                float stubW,
                float h,
                float rightChamfer,
                float notchCenterX,
                float notchCenterY,
                float notchRadius,
                int argb
        ) {
            if (stubW <= 0.0f || h <= 0.0f) {
                return;
            }
            float rx1 = seamX + stubW;
            float k = Math.max(0.0f, Math.min(rightChamfer, Math.min(stubW * 0.90f, h * 0.48f)));
            float maxR = Math.max(0.0f, (h * 0.5f) - k - 0.1f);
            float r = Math.max(0.0f, Math.min(notchRadius, maxR));

            if (k > 0.05f) {
                quad(seamX, y, argb, rx1 - k, y, argb, rx1, y + k, argb, seamX, y + k, argb);
            }
            float upperStop = Mth.clamp(notchCenterY - r, y + k, y + h - k);
            if (upperStop > y + k) {
                quad(seamX, y + k, argb, rx1, y + k, argb, rx1, upperStop, argb, seamX, upperStop, argb);
            }
            if (r > 0.05f) {
                int segs = 8;
                for (int i = 0; i < segs; i++) {
                    float a0 = -Mth.HALF_PI + i * Mth.PI / segs;
                    float a1 = -Mth.HALF_PI + (i + 1) * Mth.PI / segs;
                    float y0 = Mth.clamp(notchCenterY + Mth.sin(a0) * r, y + k, y + h - k);
                    float y1 = Mth.clamp(notchCenterY + Mth.sin(a1) * r, y + k, y + h - k);
                    float edge0 = Math.max(seamX, Math.min(rx1, notchCenterX - Math.max(0.0f, Mth.cos(a0) * r)));
                    float edge1 = Math.max(seamX, Math.min(rx1, notchCenterX - Math.max(0.0f, Mth.cos(a1) * r)));
                    if (y1 > y0 && (edge0 > seamX || edge1 > seamX)) {
                        quad(seamX, y0, argb, edge0, y0, argb, edge1, y1, argb, seamX, y1, argb);
                    }
                }
            }
            float lowerStart = Mth.clamp(notchCenterY + r, y + k, y + h - k);
            float botBevelY = y + h - k;
            if (botBevelY > lowerStart) {
                quad(seamX, lowerStart, argb, rx1, lowerStart, argb, rx1, botBevelY, argb, seamX, botBevelY, argb);
            }
            if (k > 0.05f) {
                quad(seamX, botBevelY, argb, rx1, botBevelY, argb, rx1 - k, y + h, argb, seamX, y + h, argb);
            }
        }

        /**
         * Draws a left-edge faction sealing-wax spine cleanly split into upper and lower bands above and below
         * the left semicircular punch notch {@code [notchCenterY - notchHalfGap .. notchCenterY + notchHalfGap]},
         * leaving the punch hole 100% clear of wax fill.
         */
        public void leftSpineSplitAroundNotch(
                float x,
                float y,
                float w,
                float h,
                float chamfer,
                float notchCenterY,
                float notchHalfGap,
                int top,
                int bot
        ) {
            if (w <= 0.0f || h <= 0.0f) {
                return;
            }
            float k = Math.max(0.0f, Math.min(chamfer, Math.min(w, h * 0.48f)));
            float invH = 1.0f / Math.max(1.0f, h);
            float upperEnd = Math.min(y + h - k, notchCenterY - Math.max(0.0f, notchHalfGap));
            float lowerStart = Math.max(y + k, notchCenterY + Math.max(0.0f, notchHalfGap));

            if (upperEnd > y) {
                float topBevelEnd = Math.min(y + k, upperEnd);
                if (topBevelEnd > y) {
                    int cBevel = lerpArgb(top, bot, (topBevelEnd - y) * invH);
                    quad(x + k, y, top, x + w, y, top, x + w, topBevelEnd, cBevel, x, topBevelEnd, cBevel);
                }
                if (upperEnd > y + k) {
                    int c0 = lerpArgb(top, bot, k * invH);
                    int c1 = lerpArgb(top, bot, (upperEnd - y) * invH);
                    quad(x, y + k, c0, x + w, y + k, c0, x + w, upperEnd, c1, x, upperEnd, c1);
                }
            }

            float botBevelY = y + h - k;
            if (y + h > lowerStart) {
                if (botBevelY > lowerStart) {
                    int c0 = lerpArgb(top, bot, (lowerStart - y) * invH);
                    int c1 = lerpArgb(top, bot, (botBevelY - y) * invH);
                    quad(x, lowerStart, c0, x + w, lowerStart, c0, x + w, botBevelY, c1, x, botBevelY, c1);
                }
                float bevelStart = Math.max(lowerStart, botBevelY);
                if (y + h > bevelStart) {
                    int cBevel = lerpArgb(top, bot, (bevelStart - y) * invH);
                    quad(x, bevelStart, cBevel, x + w, bevelStart, cBevel, x + w, y + h, bot, x + k, y + h, bot);
                }
            }
        }

        public void leftSpine(float x, float y, float w, float h, float chamfer, int top, int bot) {
            if (w <= 0.0f || h <= 0.0f) {
                return;
            }
            float k = Math.max(0.0f, Math.min(chamfer, Math.min(w, h * 0.48f)));
            int upper = lerpArgb(top, bot, k / Math.max(1.0f, h));
            int lower = lerpArgb(top, bot, (h - k) / Math.max(1.0f, h));
            quad(x + k, y, top, x + w, y, top, x + w, y + k, upper, x, y + k, upper);
            quad(x, y + k, upper, x + w, y + k, upper, x + w, y + h - k, lower, x, y + h - k, lower);
            quad(x, y + h - k, lower, x + w, y + h - k, lower, x + w, y + h, bot, x + k, y + h, bot);
        }

        /**
         * True outer-to-inner 8-quad mitered octagon ring using {@link #innerChamfer(float, float)}.
         * Guarantees 100% uniform perpendicular thickness along horizontal, vertical, and 45-degree
         * bevel edges with zero corner bulge, pinch, or overlapping alpha seams.
         */
        public void strokeChamferOctagonRing(
                float x,
                float y,
                float w,
                float h,
                float outerChamfer,
                float thickness,
                int topLeftArgb,
                int midArgb,
                int bottomRightArgb
        ) {
            if (thickness <= 1.0e-4f || w <= 0.0f || h <= 0.0f) {
                return;
            }
            float c0 = Math.max(0.0f, Math.min(outerChamfer, Math.min(w, h) * 0.49f));
            float iw = w - 2.0f * thickness;
            float ih = h - 2.0f * thickness;
            if (iw <= 0.0f || ih <= 0.0f) {
                fillChamferGradientOctagon(x, y, w, h, c0, topLeftArgb, bottomRightArgb);
                return;
            }
            float ix = x + thickness;
            float iy = y + thickness;
            float c1 = Math.min(innerChamfer(c0, thickness), Math.min(iw, ih) * 0.49f);

            float ox0 = x, ox1 = x + w;
            float oy0 = y, oy1 = y + h;
            float ix0 = ix, ix1 = ix + iw;
            float iy0 = iy, iy1 = iy + ih;

            float p0x = ox0 + c0, p0y = oy0;
            float p1x = ox1 - c0, p1y = oy0;
            float p2x = ox1,      p2y = oy0 + c0;
            float p3x = ox1,      p3y = oy1 - c0;
            float p4x = ox1 - c0, p4y = oy1;
            float p5x = ox0 + c0, p5y = oy1;
            float p6x = ox0,      p6y = oy1 - c0;
            float p7x = ox0,      p7y = oy0 + c0;

            float q0x = ix0 + c1, q0y = iy0;
            float q1x = ix1 - c1, q1y = iy0;
            float q2x = ix1,      q2y = iy0 + c1;
            float q3x = ix1,      q3y = iy1 - c1;
            float q4x = ix1 - c1, q4y = iy1;
            float q5x = ix0 + c1, q5y = iy1;
            float q6x = ix0,      q6y = iy1 - c1;
            float q7x = ix0,      q7y = iy0 + c1;

            // Seamless directional per-vertex brass shading:
            // Top & upper-left blade = topLeftArgb, sides/corners = midArgb, bottom & lower-right = bottomRightArgb
            quad(p0x, p0y, topLeftArgb, p1x, p1y, topLeftArgb, q1x, q1y, topLeftArgb, q0x, q0y, topLeftArgb);
            quad(p1x, p1y, topLeftArgb, p2x, p2y, midArgb,     q2x, q2y, midArgb,     q1x, q1y, topLeftArgb);
            quad(p2x, p2y, midArgb,     p3x, p3y, bottomRightArgb, q3x, q3y, bottomRightArgb, q2x, q2y, midArgb);
            quad(p3x, p3y, bottomRightArgb, p4x, p4y, bottomRightArgb, q4x, q4y, bottomRightArgb, q3x, q3y, bottomRightArgb);
            quad(p4x, p4y, bottomRightArgb, p5x, p5y, bottomRightArgb, q5x, q5y, bottomRightArgb, q4x, q4y, bottomRightArgb);
            quad(p5x, p5y, bottomRightArgb, p6x, p6y, midArgb,     q6x, q6y, midArgb,     q5x, q5y, bottomRightArgb);
            quad(p6x, p6y, midArgb,     p7x, p7y, topLeftArgb, q7x, q7y, topLeftArgb, q6x, q6y, midArgb);
            quad(p7x, p7y, topLeftArgb, p0x, p0y, topLeftArgb, q0x, q0y, topLeftArgb, q7x, q7y, topLeftArgb);
        }

        /**
         * Mitered ticket-stub octagon border ring interrupted cleanly on the right edge by a circular punch notch.
         */
        public void stubOutlineWithRightNotch(
                float x, float y, float w, float h, float outerChamfer, float notchRadius, float thickness, int color) {
            if (thickness <= 1.0e-4f || w <= thickness * 2.0f || h <= thickness * 2.0f) {
                return;
            }
            float c0 = Math.max(0.0f, Math.min(outerChamfer, Math.min(w, h) * 0.49f));
            float iw = w - 2.0f * thickness;
            float ih = h - 2.0f * thickness;
            float ix = x + thickness;
            float iy = y + thickness;
            float c1 = Math.min(innerChamfer(c0, thickness), Math.min(iw, ih) * 0.49f);

            float ox0 = x, ox1 = x + w;
            float oy0 = y, oy1 = y + h;
            float ix0 = ix, ix1 = ix + iw;
            float iy0 = iy, iy1 = iy + ih;
            float midY = y + h * 0.5f;

            float p0x = ox0 + c0, p0y = oy0;
            float p1x = ox1 - c0, p1y = oy0;
            float p2x = ox1,      p2y = oy0 + c0;
            float p3x = ox1,      p3y = oy1 - c0;
            float p4x = ox1 - c0, p4y = oy1;
            float p5x = ox0 + c0, p5y = oy1;
            float p6x = ox0,      p6y = oy1 - c0;
            float p7x = ox0,      p7y = oy0 + c0;

            float q0x = ix0 + c1, q0y = iy0;
            float q1x = ix1 - c1, q1y = iy0;
            float q2x = ix1,      q2y = iy0 + c1;
            float q3x = ix1,      q3y = iy1 - c1;
            float q4x = ix1 - c1, q4y = iy1;
            float q5x = ix0 + c1, q5y = iy1;
            float q6x = ix0,      q6y = iy1 - c1;
            float q7x = ix0,      q7y = iy0 + c1;

            // Top & upper-right bevel
            quad(p0x, p0y, color, p1x, p1y, color, q1x, q1y, color, q0x, q0y, color);
            quad(p1x, p1y, color, p2x, p2y, color, q2x, q2y, color, q1x, q1y, color);

            // Right edge split around semicircular punch notch
            float upperStop = midY - notchRadius;
            if (upperStop > q2y) {
                quad(p2x, p2y, color, p2x, upperStop, color, q2x, upperStop, color, q2x, q2y, color);
            }
            float lowerStart = midY + notchRadius;
            if (q3y > lowerStart) {
                quad(p3x, lowerStart, color, p3x, p3y, color, q3x, q3y, color, q3x, lowerStart, color);
            }

            // Lower-right bevel, bottom, lower-left bevel, left, upper-left bevel
            quad(p3x, p3y, color, p4x, p4y, color, q4x, q4y, color, q3x, q3y, color);
            quad(p4x, p4y, color, p5x, p5y, color, q5x, q5y, color, q4x, q4y, color);
            quad(p5x, p5y, color, p6x, p6y, color, q6x, q6y, color, q5x, q5y, color);
            quad(p6x, p6y, color, p7x, p7y, color, q7x, q7y, color, q6x, q6y, color);
            quad(p7x, p7y, color, p0x, p0y, color, q0x, q0y, color, q7x, q7y, color);
        }
    }
}
