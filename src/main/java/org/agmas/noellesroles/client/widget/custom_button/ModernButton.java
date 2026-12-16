// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.widget.custom_button;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.Spring1D;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * 「星夜快车 · 摩洛哥皮革与双层古董黄铜语义按钮」
 *
 * <p>保留 100% 原有 {@link ModernButtonBuilder} 构建器签名，将旧版扁平霓虹程序员矩形全局升级为
 * 午夜摩洛哥深蓝皮革 + {@link NocturnalUiMotion#CHAMFER_INSET_K} 双层古董拉丝黄铜切角按钮；
 * 对外部传入的语义强调色执行 HSL 复古火漆/珐琅色调校准，配备 {@link Spring1D} 钨丝悬停提亮与按压回弹。</p>
 */
public class ModernButton extends net.minecraft.client.gui.components.Button {
    public enum AccentSide {
        LEFT, RIGHT, TOP, BOTTOM
    }

    private static final Set<AccentSide> DEFAULT_SIDES = Collections.unmodifiableSet(EnumSet.of(AccentSide.LEFT));
    private static final int DEFAULT_ACCENT = 0xFF5577CC;
    private static final float CHAMFER = 3.0f;
    private static final int ACCENT_TRIM_PX = 3;
    private static final int ACCENT_SHEEN_PX = 5;
    private static final int BAR_INSET = ACCENT_TRIM_PX + 3;

    private final int rawAccentColor;
    private final int calibratedAccentColor;
    private final Set<AccentSide> accentSides;
    private final Spring1D hoverSpring = new Spring1D(0.0f);
    private final Spring1D pressSpring = new Spring1D(0.0f);
    private long lastFrameNs = -1L;

    private ModernButton(
            int x,
            int y,
            int w,
            int h,
            Component label,
            OnPress onPress,
            CreateNarration narration,
            int accentColor,
            Set<AccentSide> accentSides
    ) {
        super(x, y, w, h, label, onPress, narration);
        this.rawAccentColor = accentColor;
        this.calibratedAccentColor = calibrateSemanticAccent(accentColor);
        this.accentSides = accentSides.isEmpty()
                ? Collections.emptySet()
                : Collections.unmodifiableSet(EnumSet.copyOf(accentSides));
    }

    /**
     * Calibrates raw programmer/neon accent colors into desaturated vintage wax/enamel tones
     * harmonized with Midnight-Morocco Leather and Antique Brass.
     */
    public static int calibrateSemanticAccent(int rawArgb) {
        int rgb = rawArgb & 0x00FFFFFF;
        if (rgb == (DEFAULT_ACCENT & 0x00FFFFFF) || rgb == 0) {
            return SleeperModalChrome.BRASS;
        }
        int lifted = NocturnalUiMotion.liftColorHsl(rgb, 0.54f, 0.22f, 0.44f);
        return 0xFF000000 | (lifted & 0x00FFFFFF);
    }

    public int calibratedAccentColor() {
        return calibratedAccentColor;
    }

    public int rawAccentColor() {
        return rawAccentColor;
    }

    public static ModernButtonBuilder builder(Component label, OnPress onPress) {
        return new ModernButtonBuilder(label, onPress);
    }

    public static final class ModernButtonBuilder extends Builder {
        private final Component label;
        private final OnPress onPress;
        private int x = 0, y = 0, w = 150, h = 20;
        private int accent = DEFAULT_ACCENT;
        private Set<AccentSide> sides = DEFAULT_SIDES;
        private CreateNarration narration = ModernButton.DEFAULT_NARRATION;

        private ModernButtonBuilder(Component label, OnPress onPress) {
            super(label, onPress);
            this.label = label;
            this.onPress = onPress;
        }

        public ModernButtonBuilder bounds(int x, int y, int w, int h) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            return this;
        }

        public ModernButtonBuilder pos(int x, int y) {
            this.x = x;
            this.y = y;
            return this;
        }

        public ModernButtonBuilder size(int w, int h) {
            this.w = w;
            this.h = h;
            return this;
        }

        public ModernButtonBuilder accentColor(int argb) {
            this.accent = argb;
            return this;
        }

        public ModernButtonBuilder accentBar(AccentSide... sides) {
            if (sides == null || sides.length == 0) {
                this.sides = Collections.emptySet();
            } else {
                this.sides = EnumSet.copyOf(Arrays.asList(sides));
            }
            return this;
        }

        public ModernButtonBuilder narration(CreateNarration narration) {
            this.narration = narration;
            return this;
        }

        public ModernButton build() {
            return new ModernButton(x, y, w, h, label, onPress, narration, accent, sides);
        }
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long nowNs = System.nanoTime();
        float dt = lastFrameNs < 0L ? 0.016f : Mth.clamp((nowNs - lastFrameNs) * 1.0e-9f, 0.0f, 0.1f);
        lastFrameNs = nowNs;

        boolean lowMotion = SleeperModalChrome.isLowMotion();
        boolean hovered = isHoveredOrFocused() && isActive();
        boolean pressed = hovered && isMouseButtonDown(GLFW.GLFW_MOUSE_BUTTON_LEFT);

        float ht = hoverSpring.step(hovered ? 1.0f : 0.0f, dt, 30.0f, 0.86f, lowMotion);
        float pt = pressSpring.step(pressed ? 1.0f : 0.0f, dt, 38.0f, 0.88f, lowMotion);

        final int x = getX();
        final int pressOffsetY = (!isActive() || lowMotion) ? 0 : Math.round(pt);
        final int y = getY() + pressOffsetY;
        final int w = getWidth();
        final int h = getHeight();

        float c = Math.min(CHAMFER, Math.min(w, h) * 0.24f);
        float bdrT = 0.85f + 0.25f * ht;

        int topBg;
        int botBg;
        int bdrTop;
        int bdrMid;
        int bdrBot;
        int textColor;

        if (!isActive()) {
            topBg = 0x990C1220;
            botBg = 0xA6070B14;
            bdrTop = bdrMid = bdrBot = 0x4C6E6452;
            textColor = 0xFF636A7A;
        } else {
            topBg = blendColors(0xEA121C32, 0xF41E2F54, ht);
            botBg = blendColors(0xF2090F1D, 0xF8121E38, ht);
            if (pt > 0.01f) {
                topBg = blendColors(topBg, 0xF40E162B, pt * 0.6f);
                botBg = blendColors(botBg, 0xF8070B16, pt * 0.6f);
            }
            bdrTop = blendColors(0xC08A6A35, SleeperModalChrome.BRASS_HI, ht);
            bdrMid = blendColors(0x988A6A35, SleeperModalChrome.BRASS, ht);
            bdrBot = blendColors(SleeperModalChrome.BRASS_DARK, SleeperModalChrome.BRASS_DIM, ht);
            textColor = pressed
                    ? SleeperModalChrome.BRASS_HI
                    : blendColors(SleeperModalChrome.TEXT_CHAMPAGNE, SleeperModalChrome.BRASS_HI, ht * 0.72f);
        }

        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(x, y, w, h, c, topBg, botBg);

        if (isActive() && !accentSides.isEmpty()) {
            for (AccentSide side : accentSides) {
                renderCalibratedEnamelTrim(geo, x, y, w, h, c, bdrT, ht, side);
            }
        }

        if (isActive()) {
            float ic = NocturnalUiMotion.innerChamfer(c, bdrT);
            geo.rect(x + bdrT + ic, y + bdrT, x + w - bdrT - ic, y + bdrT + 0.8f,
                    (Math.round(Mth.lerp(ht, 0x20, 0x50)) << 24) | 0x00F4D894);
        }

        geo.strokeChamferOctagonRing(x, y, w, h, c, bdrT, bdrTop, bdrMid, bdrBot);
        if (isActive() && w >= 52 && h >= 16) {
            float inset = 2.0f;
            geo.strokeChamferOctagonRing(
                    x + inset, y + inset, w - inset * 2.0f, h - inset * 2.0f,
                    NocturnalUiMotion.innerChamfer(c, inset), 0.55f,
                    SleeperModalChrome.BRASS_INNER, SleeperModalChrome.BRASS_INNER, 0x3847371F
            );
        }
        geo.end();

        Font font = Minecraft.getInstance().font;
        int[] tc = getTextArea(x, y, w, h);
        String cleanLabel = SleeperModalChrome.truncatePlain(
                font, TrainHudChrome.cleanPlainText(getMessage()), Math.max(12, tc[2] - 8));
        NocturnalUiMotion.drawSafeString(
                g, font, cleanLabel,
                tc[0] + (tc[2] - font.width(cleanLabel)) / 2,
                tc[1],
                textColor,
                isActive()
        );
    }

    private int[] getTextArea(int x, int y, int w, int h) {
        boolean hasL = isActive() && accentSides.contains(AccentSide.LEFT);
        boolean hasR = isActive() && accentSides.contains(AccentSide.RIGHT);
        boolean hasT = isActive() && accentSides.contains(AccentSide.TOP);
        boolean hasB = isActive() && accentSides.contains(AccentSide.BOTTOM);
        int x1 = x + 2 + (hasL ? BAR_INSET : 0);
        int x2 = x + w - 2 - (hasR ? BAR_INSET : 0);
        int y1 = y + 1 + (hasT ? 3 : 0);
        int y2 = y + h - 1 - (hasB ? 3 : 0);
        int areaW = Math.max(8, x2 - x1);
        int topY = y1 + (y2 - y1 - 8) / 2;
        return new int[]{x1, topY, areaW};
    }

    private void renderCalibratedEnamelTrim(
            VectorBatch geo, int x, int y, int w, int h, float c, float bdrT, float ht, AccentSide side
    ) {
        int trimHi = blendColors(calibratedAccentColor, SleeperModalChrome.BRASS_HI, 0.18f + 0.25f * ht);
        int trimLo = blendColors(calibratedAccentColor, 0xFF0A1020, 0.35f);
        int sheenStart = ((Math.round(Mth.lerp(ht, 0x26, 0x4C))) << 24) | (calibratedAccentColor & 0x00FFFFFF);
        float ic = NocturnalUiMotion.innerChamfer(c, bdrT);

        switch (side) {
            case LEFT -> {
                geo.leftSpine(x + bdrT, y + bdrT, ACCENT_TRIM_PX, h - bdrT * 2.0f, ic, trimHi, trimLo);
                geo.rectH(x + bdrT + ACCENT_TRIM_PX, y + bdrT + 1.0f,
                        Math.min(x + w - bdrT, x + bdrT + ACCENT_TRIM_PX + ACCENT_SHEEN_PX),
                        y + h - bdrT - 1.0f, sheenStart, 0x00000000);
            }
            case RIGHT -> {
                float rx = x + w - bdrT - ACCENT_TRIM_PX;
                geo.rectV(rx, y + bdrT + ic * 0.6f, x + w - bdrT, y + h - bdrT - ic * 0.6f, trimHi, trimLo);
                geo.rectH(Math.max(x + bdrT, rx - ACCENT_SHEEN_PX), y + bdrT + 1.0f, rx,
                        y + h - bdrT - 1.0f, 0x00000000, sheenStart);
            }
            case TOP -> {
                geo.rectH(x + bdrT + ic, y + bdrT, x + w - bdrT - ic, y + bdrT + 2.2f, trimHi, trimLo);
                geo.rectV(x + bdrT + ic, y + bdrT + 2.2f, x + w - bdrT - ic,
                        Math.min(y + h - bdrT, y + bdrT + 2.2f + ACCENT_SHEEN_PX), sheenStart, 0x00000000);
            }
            case BOTTOM -> {
                float by = y + h - bdrT - 2.2f;
                geo.rectH(x + bdrT + ic, by, x + w - bdrT - ic, y + h - bdrT, trimLo, trimHi);
                geo.rectV(x + bdrT + ic, Math.max(y + bdrT, by - ACCENT_SHEEN_PX),
                        x + w - bdrT - ic, by, 0x00000000, sheenStart);
            }
        }
    }

    private static boolean isMouseButtonDown(int btn) {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getWindow() != null) {
                long handle = mc.getWindow().getWindow();
                return GLFW.glfwGetMouseButton(handle, btn) == GLFW.GLFW_PRESS;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static int blendColors(int c1, int c2, float t) {
        if (t <= 0f) {
            return c1;
        }
        if (t >= 1f) {
            return c2;
        }
        int a1 = (c1 >>> 24) & 0xFF, r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
        int a2 = (c2 >>> 24) & 0xFF, r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;
        int a = (int) (a1 + (a2 - a1) * t);
        int r = (int) (r1 + (r2 - r1) * t);
        int g = (int) (g1 + (g2 - g1) * t);
        int b = (int) (b1 + (b2 - b1) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
