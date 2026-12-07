// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.widget.custom_button;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
public class ModernButton extends net.minecraft.client.gui.components.Button {
    public enum AccentSide {
        LEFT, RIGHT, TOP, BOTTOM
    }
    private static final Set<AccentSide> DEFAULT_SIDES = Collections.unmodifiableSet(EnumSet.of(AccentSide.LEFT));
    private static final int DEFAULT_ACCENT = 0xFF5577CC;
    private static final int BAR_THICKNESS = 3;
    private static final int BAR_GLOW = 4;
    private static final int BAR_INSET = BAR_THICKNESS + BAR_GLOW;
    private final int accentColor;
    private final Set<AccentSide> accentSides;
    private float hoverAnim = 0f;
    private ModernButton(int x, int y, int w, int h, Component label, OnPress onPress, CreateNarration narration, int accentColor,
            Set<AccentSide> accentSides) {
        super(x, y, w, h, label, onPress, narration);
        this.accentColor = accentColor;
        this.accentSides = accentSides.isEmpty()
                ? Collections.emptySet()
                : Collections.unmodifiableSet(EnumSet.copyOf(accentSides));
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
            } else { this.sides = EnumSet.copyOf(Arrays.asList(sides)); }
            return this;
        }
        public ModernButtonBuilder narration(CreateNarration narration) {
            this.narration = narration;
            return this;
        }
        public ModernButton build() { return new ModernButton(x, y, w, h, label, onPress, narration, accent, sides); }
    }
    @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        boolean hovered = isHovered() && isActive();
        boolean pressed = hovered && isMouseButtonDown(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        hoverAnim = Mth.lerp(0.30f, hoverAnim, hovered ? 1f : 0f);
        final int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        int borderColor = pressed
                ? 0xFF8899DD
                : blendColors(0xFF2A3060, 0xFF6688EE, hoverAnim);
        g.fill(x, y, x + w, y + h, borderColor);
        int bgL, bgR;
        if (!isActive()) {
            bgL = bgR = 0xFF0D1020;
        } else if (pressed) {
            bgL = blendColors(0xFF141828, 0xFF223380, hoverAnim);
            bgR = blendColors(0xFF0E1020, 0xFF162060, hoverAnim);
        } else {
            bgL = blendColors(0xFF141828, 0xFF1E2E68, hoverAnim);
            bgR = blendColors(0xFF0E1020, 0xFF162050, hoverAnim);
        }
        g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, bgL, bgR);
        int topAlpha = pressed ? 0x44 : (int) (0x10 + (0x25 - 0x10) * hoverAnim);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, (topAlpha << 24) | 0xFFFFFF);
        if (isActive() && !accentSides.isEmpty()) {
            for (AccentSide side : accentSides) { renderAccentBar(g, x, y, w, h, side); }
        }
        int textColor;
        if (!isActive()) {
            textColor = 0xFF555566;
        } else if (pressed) {
            textColor = accentColor | 0xFF000000;
        } else { textColor = blendColors(0xFFCCCCDD, 0xFFEEEEFF, hoverAnim); }
        int[] tc = getTextCenter(x, y, w, h);
        g.drawCenteredString(Minecraft.getInstance().font, getMessage(), tc[0], tc[1], textColor);
    }
    private int[] getTextCenter(int x, int y, int w, int h) {
        boolean hasL = isActive() && accentSides.contains(AccentSide.LEFT);
        boolean hasR = isActive() && accentSides.contains(AccentSide.RIGHT);
        boolean hasT = isActive() && accentSides.contains(AccentSide.TOP);
        boolean hasB = isActive() && accentSides.contains(AccentSide.BOTTOM);
        int contentX1 = x + 1 + (hasL ? BAR_INSET : 0);
        int contentX2 = x + w - 1 - (hasR ? BAR_INSET : 0);
        int contentY1 = y + 1 + (hasT ? BAR_INSET : 0);
        int contentY2 = y + h - 1 - (hasB ? BAR_INSET : 0);
        int centerX = (contentX1 + contentX2) / 2;
        int topY = contentY1 + (contentY2 - contentY1 - 9) / 2;
        return new int[] { centerX, topY };
    }
    private void renderAccentBar(GuiGraphics g, int x, int y, int w, int h, AccentSide side) {
        final int x1 = x + 1, y1 = y + 1, x2 = x + w - 1, y2 = y + h - 1;
        final int solid = accentColor | 0xFF000000;
        final int raw = accentColor & 0x00FFFFFF;
        switch (side) {
            case LEFT -> {
                g.fill(x1, y1, x1 + BAR_THICKNESS, y2, solid);
                g.fillGradient(x1 + BAR_THICKNESS, y1, x1 + BAR_THICKNESS + BAR_GLOW, y2, raw | 0x40000000, 0x00000000);
                if (isFocused() && isActive()) {
                    int indColor = blendColors(accentColor, 0xFFFFFFFF, 0.7f);
                    g.fill(x1, y1, x1 + BAR_THICKNESS, y2, indColor);
                }
            }
            case RIGHT -> {
                g.fill(x2 - BAR_THICKNESS, y1, x2, y2, solid);
                g.fillGradient(x2 - BAR_THICKNESS - BAR_GLOW, y1, x2 - BAR_THICKNESS, y2, 0x00000000, raw | 0x40000000);
                if (isFocused() && isActive()) {
                    int indColor = blendColors(accentColor, 0xFFFFFFFF, 0.7f);
                    g.fill(x2 - BAR_THICKNESS, y1, x2, y2, indColor);
                }
            }
            case TOP -> {
                g.fill(x1, y1, x2, y1 + BAR_THICKNESS, solid);
                g.fillGradient(x1, y1 + BAR_THICKNESS, x2, y1 + BAR_THICKNESS + BAR_GLOW, raw | 0x40000000, 0x00000000);
                if (isFocused() && isActive()) {
                    int indColor = blendColors(accentColor, 0xFFFFFFFF, 0.7f);
                    g.fill(x1, y1, x2, y1 + BAR_THICKNESS, indColor);
                }
            }
            case BOTTOM -> {
                g.fill(x1, y2 - BAR_THICKNESS, x2, y2, solid);
                g.fillGradient(x1, y2 - BAR_THICKNESS - BAR_GLOW, x2, y2 - BAR_THICKNESS, 0x00000000, raw | 0x40000000);
                if (isFocused() && isActive()) {
                    int indColor = blendColors(accentColor, 0xFFFFFFFF, 0.7f);
                    g.fill(x1, y2 - BAR_THICKNESS, x2, y2, indColor);
                }
            }
        }
    }
    private static boolean isMouseButtonDown(int btn) {
        long handle = Minecraft.getInstance().getWindow().getWindow();
        return GLFW.glfwGetMouseButton(handle, btn) == GLFW.GLFW_PRESS;
    }
    private static int blendColors(int c1, int c2, float t) {
        if (t <= 0f)
            return c1;
        if (t >= 1f)
            return c2;
        int r = (int) (((c1 >> 16) & 0xFF) + (((c2 >> 16) & 0xFF) - ((c1 >> 16) & 0xFF)) * t);
        int g = (int) (((c1 >> 8) & 0xFF) + (((c2 >> 8) & 0xFF) - ((c1 >> 8) & 0xFF)) * t);
        int b = (int) ((c1 & 0xFF) + ((c2 & 0xFF) - (c1 & 0xFF)) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
