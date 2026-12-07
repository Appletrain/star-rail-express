// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;
import io.wifi.utils.client.betterrender.OptimizedTextRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import org.agmas.noellesroles.client.hud.CommonClientHudRenderer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
public final class StatusEffectRenderer {
    private StatusEffectRenderer() {
    }
    private static final int ICON = 18;
    private static final int ACCENT_W = 1;
    private static final int PAD_X = 4;
    private static final int PAD_Y = 3;
    private static final int GAP = 5;
    private static final int ROW_GAP = 3;
    private static final int NAME_MAX_W = 110;
    private static final int MARGIN = 8;
    private static final int BG = 0x66000000;
    private static final int NAME_COLOR = 0xFFFFFFFF;
    private static final int TIME_COLOR = 0xFFBFC4CC;
    private static final int TIME_URGENT = 0xFFFF6B6B;
    private static final int ACCENT_GOOD = 0xFF44BB66;
    private static final int ACCENT_BAD = 0xFFFF6B6B;
    private static final int ACCENT_NEUTRAL = 0xFF22BBCC;
    public static boolean render(Minecraft mc, GuiGraphics realGraphics, LocalPlayer player) {
        if (mc.options.hideGui || mc.screen != null) { return true; }
        Collection<MobEffectInstance> active = player.getActiveEffects();
        if (active.isEmpty()) { return true; }
        List<MobEffectInstance> effects = new ArrayList<>(active.size());
        for (MobEffectInstance e : active) {
            if (e.showIcon()) { effects.add(e); }
        }
        if (effects.isEmpty()) { return true; }
        effects.sort(Comparator.comparingInt(StatusEffectRenderer::categoryOrder).thenComparing(Comparator
                        .comparingLong(StatusEffectRenderer::remainingTicks).reversed()));
        final GuiGraphics g = realGraphics;
        final Font font = mc.font;
        final boolean expanded = Screen.hasShiftDown();
        final int screenW = realGraphics.guiWidth();
        final int top = CommonClientHudRenderer.effectStartY > 0
                ? CommonClientHudRenderer.effectStartY + 6
                : MARGIN;
        int y = top;
        for (MobEffectInstance effect : effects) {
            y = expanded
                    ? drawExpanded(g, font, mc, screenW, y, effect)
                    : drawCompact(g, font, mc, screenW, y, effect);
        }
        return true;
    }
    private static int drawCompact(GuiGraphics g, Font font, Minecraft mc, int screenW, int y, MobEffectInstance effect) {
        String time = formatDuration(effect);
        int timeW = font.width(time);
        int contentW = ICON + GAP + timeW;
        int cardW = ACCENT_W + PAD_X + contentW + PAD_X;
        int cardH = ICON + 2;
        int cardX = screenW - MARGIN - cardW;
        drawFrame(g, cardX, y, cardW, cardH, accentColor(effect));
        int iconX = cardX + ACCENT_W + PAD_X;
        int iconY = y + (cardH - ICON) / 2;
        drawIcon(g, mc, effect, iconX, iconY);
        int textX = iconX + ICON + GAP;
        int textY = y + (cardH - font.lineHeight) / 2 + 1;
        g.drawString(font, time, textX, textY, timeColor(effect), false);
        return y + cardH + ROW_GAP;
    }
    private static int drawExpanded(GuiGraphics g, Font font, Minecraft mc, int screenW, int y, MobEffectInstance effect) {
        List<FormattedCharSequence> nameLines = font.split(displayName(effect), NAME_MAX_W);
        String time = formatDuration(effect);
        int textW = font.width(time);
        for (FormattedCharSequence line : nameLines) { textW = Math.max(textW, font.width(line)); }
        textW = Math.min(textW, NAME_MAX_W);
        int contentW = ICON + GAP + textW;
        int cardW = ACCENT_W + PAD_X + contentW + PAD_X;
        int textBlockH = (nameLines.size() + 1) * font.lineHeight;
        int innerH = Math.max(ICON, textBlockH);
        int cardH = innerH + 2 * PAD_Y;
        int cardX = screenW - MARGIN - cardW;
        drawFrame(g, cardX, y, cardW, cardH, accentColor(effect));
        int iconX = cardX + ACCENT_W + PAD_X;
        int iconY = y + (cardH - ICON) / 2;
        drawIcon(g, mc, effect, iconX, iconY);
        int textX = iconX + ICON + GAP;
        int textY = y + (cardH - textBlockH) / 2;
        for (FormattedCharSequence line : nameLines) {
            g.drawString(font, line, textX, textY, NAME_COLOR, false);
            textY += font.lineHeight;
        }
        g.drawString(font, time, textX, textY, timeColor(effect), false);
        return y + cardH + ROW_GAP;
    }
    private static void drawFrame(GuiGraphics g, int x, int y, int w, int h, int accent) {
        g.fill(x, y, x + w, y + h, BG);
        g.fill(x, y, x + ACCENT_W, y + h, accent);
    }
    private static void drawIcon(GuiGraphics g, Minecraft mc, MobEffectInstance effect, int x, int y) {
        TextureAtlasSprite sprite = mc.getMobEffectTextures().get(effect.getEffect());
        g.blit(x, y, 0, ICON, ICON, sprite);
    }
    private static MutableComponent displayName(MobEffectInstance effect) {
        MutableComponent name = effect.getEffect().value().getDisplayName().copy();
        int amplifier = effect.getAmplifier();
        if (amplifier >= 1 && amplifier <= 9) {
            name = Component.translatable("potion.withAmplifier", name, Component.translatable("potion.potency." + amplifier));
        }
        return name;
    }
    private static String formatDuration(MobEffectInstance effect) {
        if (effect.isInfiniteDuration()) { return "∞"; }
        int seconds = effect.getDuration() / 20;
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }
    private static int timeColor(MobEffectInstance effect) {
        if (!effect.isInfiniteDuration() && effect.getDuration() < 100) { return TIME_URGENT; }
        return TIME_COLOR;
    }
    private static int accentColor(MobEffectInstance effect) {
        return switch (effect.getEffect().value().getCategory()) {
            case BENEFICIAL -> ACCENT_GOOD;
            case HARMFUL -> ACCENT_BAD;
            default -> ACCENT_NEUTRAL;
        };
    }
    private static int categoryOrder(MobEffectInstance effect) {
        MobEffectCategory category = effect.getEffect().value().getCategory();
        return switch (category) {
            case BENEFICIAL -> 0;
            case NEUTRAL -> 1;
            case HARMFUL -> 2;
        };
    }
    private static long remainingTicks(MobEffectInstance effect) {
        return effect.isInfiniteDuration() ? Long.MAX_VALUE : effect.getDuration();
    }
}
