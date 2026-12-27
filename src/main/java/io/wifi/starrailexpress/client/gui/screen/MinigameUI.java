// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.Spring1D;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * 「车厢古董黄铜检修仪表盘底座 (Nocturnal Brass Maintenance Instrument Base)」
 *
 * <p>为全部车厢设施检修与职业小游戏提供零图集占用的程序化矢量底座：
 * Level 0 午夜摩洛哥深蓝皮革（{@code #121C32 -> #090F1D}）、精确 {@link #CHAMFER_INSET_K}
 * 双层古董拉丝黄铜 45° 切角边框、四角齐平黄铜铆钉、深色铭牌标题横梁、Level -1 内凹吉洛施绒布仪表槽
 * （{@code #060A14 -> #0B1324}）以及 {@code <= 2ms} 亚步积分、感知 {@code F6} 低动效模式的
 * {@link Spring1D} 入场/悬停/按压弹簧组件。</p>
 */
public final class MinigameUI {

    private MinigameUI() {
    }

    /** Exact 45-degree chamfer inset reduction factor {@code 2 - sqrt(2)} ({@code 0.58578644f}). */
    public static final float CHAMFER_INSET_K = NocturnalUiMotion.CHAMFER_INSET_K;
    public static final float PANEL_CHAMFER = 6.0f;

    /** Level 0 Midnight-Morocco Leather instrument casing tokens. */
    public static final int LEATHER_TOP = 0xF4121C32;
    public static final int LEATHER_BOT = 0xF8090F1D;

    /** Level -1 Recessed Guilloche velvet instrument well tokens. */
    public static final int WELL_TOP = 0xEE060A14;
    public static final int WELL_BOT = 0xEE0B1324;
    public static final int GUILLOCHE_INK = 0x10D0A658;

    /** Dual Antique Brushed Brass bezel & rivet tokens. */
    public static final int BRASS_HI = 0xFFF4D894;
    public static final int BRASS = 0xFFD0A658;
    public static final int BRASS_DIM = 0xFF8A6A35;
    public static final int BRASS_DARK = 0xFF47371F;
    public static final int BRASS_INNER = 0x668A6A35;

    /** Semantic indicator & backward-compatible instrument tokens (calibrated to Nocturnal Brass palette). */
    public static final int WHITE = 0xFFF4EAD2;
    public static final int MUTED = 0xFFAAB9DA;
    public static final int TEXT_DIM = 0xFF878072;
    public static final int GREEN = 0xFF47B384;
    public static final int RED = 0xFFD95860;
    public static final int YELLOW = 0xFFE6BE6A;
    public static final int BLUE = 0xFF5D8AD4;
    public static final int PANEL = LEATHER_TOP;
    public static final int PANEL_DARK = WELL_TOP;
    public static final int HEADER = 0xFF070B16;
    public static final int HEADER_LO = 0xFF0A1020;

    /**
     * Resolves vertical top coordinate so instrument consoles never collide with the 22px bottom HUD hotbar
     * ({@code bottom <= screenH - 28}) when space permits, clamping cleanly on ultra-tight viewports.
     */
    public static int solveInstrumentTop(int screenH, int panelH) {
        int safeTop = screenH <= 290 ? 8 : 16;
        int safeBottom = Math.max(safeTop + 40, screenH - 30);
        if (panelH <= safeBottom - safeTop) {
            return safeTop + (safeBottom - safeTop - panelH) / 2;
        }
        return Math.max(4, (screenH - panelH) / 2);
    }

    /**
     * Draws the IGN-dithered nocturnal modal veil (zero 1.21 Gaussian double-blur).
     */
    public static void dim(GuiGraphics g, int width, int height) {
        SleeperModalChrome.drawBackdrop(g, width, height, 1.0f);
    }

    public static void dim(GuiGraphics g, int width, int height, float alpha) {
        SleeperModalChrome.drawBackdrop(g, width, height, alpha);
    }

    /**
     * Vector 45-degree chamfered octagon fill (replaces legacy per-row per-row scanline scan loop).
     */
    public static void roundRect(GuiGraphics g, int x1, int y1, int x2, int y2, int r, int color) {
        int w = x2 - x1;
        int h = y2 - y1;
        if (w <= 0 || h <= 0) {
            return;
        }
        if (r <= 0) {
            g.fill(x1, y1, x2, y2, NocturnalUiMotion.modulateArgb(color));
            return;
        }
        float c = Math.min(Math.max(1.5f, r * 0.62f), Math.min(w, h) * 0.36f);
        NocturnalUiMotion.fillChamferOctagon(g, x1, y1, w, h, c, color);
    }

    /**
     * Vector {@link #CHAMFER_INSET_K} mitered octagon ring (replaces legacy per-row per-row scanline border loop).
     */
    public static void roundBorder(GuiGraphics g, int x1, int y1, int x2, int y2, int r, int thickness, int color) {
        int w = x2 - x1;
        int h = y2 - y1;
        if (w <= 0 || h <= 0 || thickness <= 0) {
            return;
        }
        float c = r <= 0 ? 0.0f : Math.min(Math.max(1.5f, r * 0.62f), Math.min(w, h) * 0.36f);
        NocturnalUiMotion.strokeChamferOctagonRing(g, x1, y1, w, h, c, thickness, color);
    }

    public static void shadow(GuiGraphics g, int x1, int y1, int x2, int y2, int r) {
        int w = x2 - x1;
        int h = y2 - y1;
        if (w <= 0 || h <= 0) {
            return;
        }
        float baseC = Math.min(PANEL_CHAMFER, Math.min(w, h) * 0.32f);
        int steps = SleeperModalChrome.isLowMotion() ? 1 : 3;
        VectorBatch geo = VectorBatch.begin(g);
        for (int i = steps; i >= 1; i--) {
            float sp = i * 2.0f;
            int sa = Math.round(32.0f * (steps + 1 - i) / (float) steps);
            geo.fillChamferOctagon(
                    x1 - sp * 0.45f,
                    y1 + sp * 0.65f + 1.0f,
                    w + sp * 0.9f,
                    h + sp * 0.6f,
                    NocturnalUiMotion.outerChamfer(baseC, sp * 0.45f),
                    sa << 24
            );
        }
        geo.end();
    }

    /**
     * Renders the complete Nocturnal Brass Maintenance Instrument Base:
     * Level 0 Midnight-Morocco Leather, dual {@link #CHAMFER_INSET_K} antique brass bezel,
     * 4 flush brass corner rivets, optional dark header nameplate bar, and Level -1 recessed
     * Guilloche velvet instrument well.
     */
    public static int panel(GuiGraphics g, int x1, int y1, int x2, int y2, int header) {
        return panel(g, x1, y1, x2, y2, header, true);
    }

    public static int panel(GuiGraphics g, int x1, int y1, int x2, int y2, int header, boolean withInnerWell) {
        int w = x2 - x1;
        int h = y2 - y1;
        if (w <= 8 || h <= 8) {
            return header;
        }
        float c = Math.min(PANEL_CHAMFER, Math.min(w, h) * 0.25f);
        shadow(g, x1, y1, x2, y2, (int) c);

        VectorBatch geo = VectorBatch.begin(g);
        // 1) Level 0 Midnight-Morocco Leather casing
        geo.fillChamferGradientOctagon(x1, y1, w, h, c, LEATHER_TOP, LEATHER_BOT);

        // 2) Optional top dark brass nameplate header
        if (header > 0 && header < h - 8) {
            float crownC = NocturnalUiMotion.innerChamfer(c, 1.0f);
            geo.topCrownOctagonV(x1 + 1.0f, y1 + 1.0f, w - 2.0f, header - 1.0f, crownC, HEADER, HEADER_LO);
            geo.rectV(x1 + 2.0f, y1 + header, x2 - 2.0f, Math.min(y2 - 2.0f, y1 + header + 10.0f), 0x20273D6B, 0x00121C32);
            float hy = y1 + header;
            geo.rect(x1 + 3.0f, hy - 0.5f, x2 - 3.0f, hy + 0.5f, 0xBBD0A658);
            geo.rect(x1 + 6.0f, hy + 1.4f, x2 - 6.0f, hy + 2.0f, 0x558A6A35);
            geo.diamond(x1 + w * 0.5f, hy + 0.5f, 2.5f, 2.5f, BRASS_HI);
        }

        // 3) Level -1 Recessed Guilloche velvet instrument well
        if (withInnerWell && w >= 48 && h >= (header + 28)) {
            int pad = w >= 220 ? 7 : 5;
            int wx = x1 + pad;
            int wy = y1 + (header > 0 ? (header + 5) : pad);
            int ww = w - pad * 2;
            int wh = (y2 - pad) - wy;
            if (ww > 16 && wh > 14) {
                drawGuillocheWellInBatch(geo, wx, wy, ww, wh);
            }
        }

        // 4) Dual CHAMFER_INSET_K Antique Brushed Brass 45-degree chamfer bezel
        geo.strokeChamferOctagonRing(x1, y1, w, h, c, 1.15f, BRASS_HI, BRASS, BRASS_DARK);
        if (w >= 40 && h >= 32) {
            float inset = 2.4f;
            geo.strokeChamferOctagonRing(
                    x1 + inset, y1 + inset, w - inset * 2.0f, h - inset * 2.0f,
                    NocturnalUiMotion.innerChamfer(c, inset), 0.70f,
                    BRASS_INNER, BRASS_INNER, 0x4C47371F
            );
        }

        // 5) Four flush brass corner rivets
        if (w >= 52 && h >= 36) {
            drawCornerRivet(geo, x1 + 5.8f, y1 + 5.8f, true);
            drawCornerRivet(geo, x2 - 5.8f, y1 + 5.8f, true);
            drawCornerRivet(geo, x1 + 5.8f, y2 - 5.8f, false);
            drawCornerRivet(geo, x2 - 5.8f, y2 - 5.8f, false);
        }
        geo.end();
        return header;
    }

    public static void drawWell(GuiGraphics g, int x, int y, int w, int h) {
        if (w <= 4 || h <= 4) {
            return;
        }
        VectorBatch geo = VectorBatch.begin(g);
        drawGuillocheWellInBatch(geo, x, y, w, h);
        geo.end();
    }

    private static void drawGuillocheWellInBatch(VectorBatch geo, int wx, int wy, int ww, int wh) {
        float wc = Math.min(3.2f, Math.min(ww, wh) * 0.22f);
        geo.fillChamferGradientOctagon(wx, wy, ww, wh, wc, WELL_TOP, WELL_BOT);
        float ic = NocturnalUiMotion.innerChamfer(wc, 0.85f);
        geo.rectV(wx + 1.0f + ic, wy + 0.85f, wx + ww - 1.0f - ic, Math.min(wy + wh - 1.0f, wy + 3.2f),
                0x66000000, 0x00000000);
        // Subtle brass Guilloche cross-hatch lines inside recessed velvet well
        int step = 18;
        int span = Math.min(wh - 4, 56);
        if (span >= 8) {
            for (int gx = wx + 8; gx < wx + ww - 12; gx += step) {
                float xEnd = Math.min(wx + ww - 6, gx + span * 0.45f);
                geo.line(gx, wy + 3.0f, xEnd, wy + 3.0f + (xEnd - gx), 0.55f, GUILLOCHE_INK);
            }
        }
        geo.strokeChamferOctagonRing(wx, wy, ww, wh, wc, 0.80f, 0x44372B18, 0x558A6A35, 0x77D0A658);
    }

    private static void drawCornerRivet(VectorBatch geo, float cx, float cy, boolean topEdge) {
        geo.diamond(cx, cy + 0.4f, 2.1f, 2.1f, BRASS_DARK);
        geo.diamond(cx, cy, 1.55f, 1.55f, topEdge ? BRASS_HI : BRASS);
    }

    /**
     * Draws a centered Champagne-Gold header title with decorative brass micro-diamonds.
     */
    public static void drawHeaderTitle(
            GuiGraphics g, Font font, Component title, int panelX, int panelY, int panelW, int headerH
    ) {
        String clean = SleeperModalChrome.truncatePlain(font, TrainHudChrome.cleanPlainText(title), Math.max(40, panelW - 44));
        int tw = font.width(clean);
        int cx = panelX + panelW / 2;
        int ty = panelY + Math.max(4, (headerH - 8) / 2);
        if (tw + 26 < panelW - 24) {
            TrainHudChrome.drawMicroDiamond(g, cx - tw / 2 - 7, ty + 4, BRASS);
            TrainHudChrome.drawMicroDiamond(g, cx + tw / 2 + 7, ty + 4, BRASS);
        }
        NocturnalUiMotion.drawSafeString(g, font, clean, cx - tw / 2, ty, WHITE, true);
    }

    /**
     * Draws a top-right chamfered brass close micro-button ({@code 16x16} recommended).
     */
    public static boolean drawCloseMicroButton(
            GuiGraphics g, int x, int y, int size, int mouseX, int mouseY
    ) {
        boolean hover = mouseX >= x && mouseX < x + size && mouseY >= y && mouseY < y + size;
        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferOctagon(x, y, size, size, 2.4f, hover ? 0xCC293B62 : 0x880B1222);
        geo.strokeChamferOctagonRing(x, y, size, size, 2.4f, 0.85f,
                hover ? BRASS_HI : 0x998A6A35,
                hover ? BRASS : 0x888A6A35,
                hover ? BRASS_DIM : 0x6647371F);
        float bcx = x + size * 0.5f;
        float bcy = y + size * 0.5f;
        float r = Math.max(2.2f, size * 0.18f);
        int col = hover ? BRASS_HI : WHITE;
        geo.line(bcx - r, bcy - r, bcx + r, bcy + r, 1.12f, col);
        geo.line(bcx + r, bcy - r, bcx - r, bcy + r, 1.12f, col);
        geo.end();
        return hover;
    }

    public static void filledCircle(GuiGraphics g, int cx, int cy, int r, int color) {
        if (r <= 0) {
            return;
        }
        int segs = Mth.clamp(r * 2 + 8, 12, 36);
        VectorBatch geo = VectorBatch.begin(g);
        geo.disc(cx, cy, r, segs, color);
        geo.end();
    }

    public static void ring(GuiGraphics g, int cx, int cy, int r, int thickness, int color) {
        if (r <= 0 || thickness <= 0) {
            return;
        }
        int segs = Mth.clamp(r * 2 + 8, 14, 36);
        float rIn = Math.max(0.0f, r - thickness);
        VectorBatch geo = VectorBatch.begin(g);
        geo.ring(cx, cy, rIn, r, segs, color);
        geo.end();
    }

    /**
     * Brass-beveled recessed maintenance gauge bar with graduated tick marks and warm tungsten leading edge.
     */
    public static void progressBar(GuiGraphics g, int x, int y, int w, int h, float value, int color) {
        if (w <= 2 || h <= 1) {
            return;
        }
        float clamped = Mth.clamp(value, 0.0f, 1.0f);
        float c = Math.min(2.5f, h * 0.38f);
        int calibrated = calibrateInstrumentAccent(color);

        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(x - 1, y - 1, w + 2, h + 2, c + 0.5f, WELL_TOP, WELL_BOT);
        geo.strokeChamferOctagonRing(x - 1, y - 1, w + 2, h + 2, c + 0.5f, 0.85f, BRASS_DIM, BRASS_DIM, BRASS_DARK);

        int fill = Math.round(w * clamped);
        if (fill >= 2) {
            int topCol = lerpColor(calibrated, BRASS_HI, 0.22f);
            int botCol = lerpColor(calibrated, 0xFF090F1D, 0.28f);
            geo.fillChamferGradientOctagon(x, y, fill, h, Math.min(c, fill * 0.45f), topCol, botCol);
            if (fill >= 4 && h >= 4) {
                geo.rect(x + fill - 1.5f, y + 0.8f, x + fill, y + h - 0.8f, BRASS_HI);
            }
        }

        // Graduated quarter ticks
        if (w >= 48 && h >= 6) {
            for (int q = 1; q <= 3; q++) {
                float tx = x + (w * q) / 4.0f;
                geo.rect(tx - 0.4f, y, tx + 0.4f, y + Math.min(2.5f, h * 0.35f), 0x55F4D894);
            }
        }
        geo.end();
    }

    public static int calibrateInstrumentAccent(int rawArgb) {
        int a = (rawArgb >>> 24) & 0xFF;
        if (a == 0) {
            a = 0xFF;
        }
        int lifted = NocturnalUiMotion.liftColorHsl(rawArgb & 0x00FFFFFF, 0.50f, 0.25f, 0.65f);
        return (a << 24) | (lifted & 0x00FFFFFF);
    }

    /**
     * Draws a chamfered Midnight-Morocco & Dual Antique Brass instrument button surface at {@code 1.0f} integer text scale.
     */
    public static void drawBrassButtonSurface(
            GuiGraphics g,
            Font font,
            int x,
            int y,
            int w,
            int h,
            Component label,
            boolean active,
            boolean primary,
            float hoverT,
            float pressT,
            @Nullable String keyBadge
    ) {
        float ht = Mth.clamp(hoverT, 0.0f, 1.0f);
        float pt = Mth.clamp(pressT, 0.0f, 1.0f);
        int pressOffsetY = (!active || SleeperModalChrome.isLowMotion()) ? 0 : Math.round(pt);
        int dy = y + pressOffsetY;

        int top;
        int bot;
        int bdrTop;
        int bdrMid;
        int bdrBot;
        int txt;

        if (!active) {
            top = 0x990C1220;
            bot = 0xA6070B14;
            bdrTop = bdrMid = bdrBot = 0x4C6E6452;
            txt = 0xFF666D7D;
        } else if (primary) {
            top = lerpColor(0xEE1D2E52, 0xF62B4375, ht);
            bot = lerpColor(0xF4121D37, 0xFA1B2C50, ht);
            top = lerpColor(top, 0xF4101A30, pt * 0.55f);
            bdrTop = BRASS_HI;
            bdrMid = lerpColor(BRASS, BRASS_HI, ht);
            bdrBot = lerpColor(BRASS_DARK, BRASS_DIM, ht);
            txt = lerpColor(WHITE, BRASS_HI, ht);
        } else {
            top = lerpColor(0xE2121C32, 0xEE1E2E52, ht);
            bot = lerpColor(0xEC0A101F, 0xF4121D36, ht);
            top = lerpColor(top, 0xEC0B1222, pt * 0.55f);
            bdrTop = lerpColor(0xB88A6A35, BRASS_HI, ht);
            bdrMid = lerpColor(0x948A6A35, BRASS, ht);
            bdrBot = lerpColor(BRASS_DARK, BRASS_DIM, ht);
            txt = lerpColor(MUTED, WHITE, 0.35f + 0.65f * ht);
        }

        float c = Math.min(3.0f, Math.min(w, h) * 0.24f);
        float bdrT = 0.85f + 0.25f * ht;

        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(x, dy, w, h, c, top, bot);
        if (active) {
            float ic = NocturnalUiMotion.innerChamfer(c, bdrT);
            geo.rect(x + bdrT + ic, dy + bdrT, x + w - bdrT - ic, dy + bdrT + 0.8f,
                    lerpColor(0x1CF4D894, 0x48F4D894, ht));
        }
        geo.strokeChamferOctagonRing(x, dy, w, h, c, bdrT, bdrTop, bdrMid, bdrBot);
        if (active && w >= 54 && h >= 16) {
            float inset = 2.0f;
            geo.strokeChamferOctagonRing(
                    x + inset, dy + inset, w - inset * 2.0f, h - inset * 2.0f,
                    NocturnalUiMotion.innerChamfer(c, inset), 0.55f,
                    BRASS_INNER, BRASS_INNER, 0x3847371F
            );
        }

        int badgeAdvance = 0;
        if (keyBadge != null && !keyBadge.isEmpty() && w >= 64) {
            int bw = Math.max(12, font.width(keyBadge) + 6);
            int bh = Math.min(h - 6, 12);
            int bx = x + 5;
            int by = dy + (h - bh) / 2;
            geo.fillChamferOctagon(bx, by, bw, bh, 1.8f, active ? 0xCC070B16 : 0x77070B16);
            geo.strokeChamferOctagonRing(bx, by, bw, bh, 1.8f, 0.7f,
                    active ? lerpColor(BRASS_DIM, BRASS_HI, ht) : 0x446E6452,
                    active ? BRASS_DIM : 0x446E6452,
                    BRASS_DARK);
            badgeAdvance = bw + 6;
        }
        geo.end();

        if (badgeAdvance > 0 && keyBadge != null) {
            int bw = badgeAdvance - 6;
            int bx = x + 5;
            NocturnalUiMotion.drawSafeString(
                    g, font, keyBadge,
                    bx + (bw - font.width(keyBadge)) / 2,
                    dy + (h - 8) / 2,
                    active ? BRASS_HI : txt,
                    false
            );
        }

        int textAreaX = x + badgeAdvance;
        int textAreaW = Math.max(12, w - badgeAdvance);
        String cleanLabel = SleeperModalChrome.truncatePlain(
                font, TrainHudChrome.cleanPlainText(label), Math.max(12, textAreaW - 10));
        NocturnalUiMotion.drawSafeString(
                g, font, cleanLabel,
                textAreaX + (textAreaW - font.width(cleanLabel)) / 2,
                dy + (h - 8) / 2,
                txt,
                active
        );
    }

    /**
     * Sub-2ms {@link Spring1D}-driven entry choreographer for maintenance minigame consoles.
     * Uses integer-pixel Y offset (zero fractional text scale!) and honors {@code F6} low-motion mode.
     */
    public static final class InstrumentSpring {
        private final Spring1D spring = new Spring1D(0.0f);
        private long lastMs = -1L;

        public InstrumentSpring() {
            open();
        }

        public void open() {
            lastMs = Util.getMillis();
            if (SleeperModalChrome.isMotionDisabled()) {
                spring.snap(1.0f);
            } else {
                spring.snap(0.0f);
            }
        }

        public float update() {
            long now = Util.getMillis();
            float dt = lastMs < 0L ? 0.016f : Mth.clamp((now - lastMs) / 1000.0f, 0.0f, 0.1f);
            lastMs = now;
            if (SleeperModalChrome.useLightTransitions()) {
                spring.snap(Mth.clamp(spring.pos() + dt / 0.14f, 0.0f, 1.0f));
                return spring.pos();
            }
            return spring.step(1.0f, dt, 26.0f, 0.88f, SleeperModalChrome.isLowMotion());
        }

        public int yOffsetPx() {
            if (SleeperModalChrome.isLowMotion()) {
                return 0;
            }
            return Math.round((1.0f - Mth.clamp(spring.pos(), 0.0f, 1.15f)) * 8.0f);
        }

        public float alpha() {
            return SleeperModalChrome.isMotionDisabled() ? 1.0f : Mth.clamp(0.25f + 0.75f * spring.pos(), 0.0f, 1.0f);
        }
    }

    /**
     * Chamfered Nocturnal Brass Button widget replacing vanilla grey stone {@link Button} across minigames.
     */
    public static final class BrassButton extends Button {
        private final boolean primary;
        private final @Nullable String keyBadge;
        private final Spring1D hoverSpring = new Spring1D(0.0f);
        private final Spring1D pressSpring = new Spring1D(0.0f);
        private long lastNs = -1L;

        public BrassButton(int x, int y, int width, int height, Component message, OnPress onPress) {
            this(x, y, width, height, message, false, null, onPress);
        }

        public BrassButton(
                int x,
                int y,
                int width,
                int height,
                Component message,
                boolean primary,
                @Nullable String keyBadge,
                OnPress onPress
        ) {
            super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
            this.primary = primary;
            this.keyBadge = keyBadge;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            long nowNs = System.nanoTime();
            float dt = lastNs < 0L ? 0.016f : Mth.clamp((nowNs - lastNs) * 1.0e-9f, 0.0f, 0.1f);
            lastNs = nowNs;

            boolean lowMotion = SleeperModalChrome.isLowMotion();
            boolean hov = this.active && this.isHoveredOrFocused();
            boolean down = hov && isLeftMouseDown();

            float ht = hoverSpring.step(hov ? 1.0f : 0.0f, dt, 30.0f, 0.86f, lowMotion);
            float pt = pressSpring.step(down ? 1.0f : 0.0f, dt, 38.0f, 0.88f, lowMotion);

            Font font = Minecraft.getInstance().font;
            drawBrassButtonSurface(
                    g, font, getX(), getY(), getWidth(), getHeight(),
                    getMessage(), this.active, this.primary, ht, pt, this.keyBadge
            );
        }

        private static boolean isLeftMouseDown() {
            try {
                Minecraft mc = Minecraft.getInstance();
                if (mc != null && mc.getWindow() != null) {
                    return GLFW.glfwGetMouseButton(mc.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
                }
            } catch (Throwable ignored) {
            }
            return false;
        }
    }

    public static float easeOut(float t) {
        t = Mth.clamp(t, 0f, 1f);
        float inv = 1f - t;
        return 1f - inv * inv * inv;
    }

    public static float pulse(float time, float speed) {
        if (SleeperModalChrome.isLowMotion()) {
            return 0.5f;
        }
        return 0.5f + 0.5f * (float) Math.sin(time * speed);
    }

    public static int withAlpha(int color, float alpha) {
        int a = Mth.clamp((int) (alpha * 255), 0, 255);
        return (a << 24) | (color & 0xFFFFFF);
    }

    public static int lerpColor(int a, int b, float t) {
        t = Mth.clamp(t, 0f, 1f);
        int aa = (a >>> 24) & 0xFF, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int ra = (int) (aa + (ba - aa) * t);
        int rr = (int) (ar + (br - ar) * t);
        int rg = (int) (ag + (bg - ag) * t);
        int rb = (int) (ab + (bb - ab) * t);
        return (ra << 24) | (rr << 16) | (rg << 8) | rb;
    }
}
