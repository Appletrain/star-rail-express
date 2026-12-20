// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.contract.client.HudVisibilityGate;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Bottom-left compact Nocturnal Status Effect Stack anchored at {@code (6, sh - 24)} stacking upward.
 *
 * <p>Uses explicit untranslated screen coordinates {@code g.blit(x + 3, rowY + 3, 0, 12, 12, sprite)}
 * with zero {@code pose.translate(...)} around {@code BlitTexAtlasAction}, preventing {@code (0,0)} sprite drops
 * across both {@link GuiGraphics} and {@link FakeGuiGraphics}.</p>
 */
public final class StatusEffectRenderer {
    public static final int BASE_X = 6;
    public static final int ROW_HEIGHT = 18;
    public static final int ICON_SIZE = 12;
    public static final int ROW_GAP = 3;
    private static final int NAME_MAX_W = 86;

    private static int lastTopOccupiedY = Integer.MAX_VALUE;
    private static volatile boolean auditPreviewEffect = false;

    private StatusEffectRenderer() {
    }

    /**
     * Deterministic UI audit preview toggle: when active, guarantees 2 realistic bottom-left status pills
     * (with real {@link TextureAtlasSprite} mob-effect icons via {@code mc.getMobEffectTextures()}) render
     * even if singleplayer client/server potion sync has not populated {@code player.getActiveEffects()} yet.
     */
    public static void setAuditPreviewEffect(boolean active) {
        auditPreviewEffect = active;
        if (!active) {
            lastTopOccupiedY = Integer.MAX_VALUE;
        }
    }

    public static boolean isAuditPreviewActive() {
        return auditPreviewEffect;
    }

    public static void clearAuditOverrides() {
        setAuditPreviewEffect(false);
    }

    /** Both the HUD and vanilla inventory must respect the same live match privacy rule. */
    public static boolean suppressEffects(LocalPlayer player) {
        if (HudVisibilityGate.suppressed(HudVisibilityGate.Layer.EFFECTS)) return true;
        if (player == null || auditPreviewEffect || SREClient.isInLobby()) return false;
        var game = SREGameWorldComponent.KEY.getNullable(player.level());
        return game != null && game.isRunning() && GameUtils.isPlayerAliveAndSurvival(player);
    }

    public static void resetLayout() {
        lastTopOccupiedY = Integer.MAX_VALUE;
    }

    /**
     * Returns the Y ceiling available for bottom-left Role HUDs so they dock cleanly above active status effect pills.
     */
    public static int resolveBottomLeftTopY(int screenHeight) {
        if (lastTopOccupiedY <= 0 || lastTopOccupiedY >= screenHeight) {
            return screenHeight - 8;
        }
        return Math.max(48, lastTopOccupiedY - 4);
    }

    /** Pure layout calculator returning the Y coordinate of the {@code rowIndex}-th status pill from bottom-left. */
    public static int computeBottomLeftRowY(int screenHeight, int rowIndex) {
        return (screenHeight - 24) - rowIndex * (ROW_HEIGHT + ROW_GAP);
    }

    public static boolean render(Minecraft mc, GuiGraphics realGraphics, LocalPlayer player) {
        if (mc.options.hideGui || mc.screen != null) {
            lastTopOccupiedY = Integer.MAX_VALUE;
            return true;
        }
        List<MobEffectInstance> effects = collectVisibleEffects(player);
        if (effects.isEmpty()) {
            lastTopOccupiedY = Integer.MAX_VALUE;
            return true;
        }
        final Font font = mc.font;
        final boolean expanded = Screen.hasShiftDown();
        final int screenH = realGraphics.guiHeight();
        final int screenW = realGraphics.guiWidth();
        // Keep clear of centered 182px hotbar even on 480x270 (480/2 - 91 = 149 -> maxLeftWidth = 135)
        final int maxCardW = Math.max(54, screenW / 2 - 91 - BASE_X - 6);

        int topMostY = screenH;
        for (int i = 0; i < effects.size(); i++) {
            int rowY = computeBottomLeftRowY(screenH, i);
            if (rowY < 44) {
                break;
            }
            drawRowReal(realGraphics, font, mc, BASE_X, rowY, maxCardW, effects.get(i), expanded);
            topMostY = rowY;
        }
        lastTopOccupiedY = topMostY;
        return true;
    }

    public static boolean render(Minecraft mc, FakeGuiGraphics fakeGraphics, LocalPlayer player) {
        if (mc.options.hideGui || mc.screen != null) {
            lastTopOccupiedY = Integer.MAX_VALUE;
            return true;
        }
        List<MobEffectInstance> effects = collectVisibleEffects(player);
        if (effects.isEmpty()) {
            lastTopOccupiedY = Integer.MAX_VALUE;
            return true;
        }
        final Font font = mc.font;
        final boolean expanded = Screen.hasShiftDown();
        final int screenH = fakeGraphics.guiHeight();
        final int screenW = fakeGraphics.guiWidth();
        final int maxCardW = Math.max(54, screenW / 2 - 91 - BASE_X - 6);

        int topMostY = screenH;
        for (int i = 0; i < effects.size(); i++) {
            int rowY = computeBottomLeftRowY(screenH, i);
            if (rowY < 44) {
                break;
            }
            drawRowFake(fakeGraphics, font, mc, BASE_X, rowY, maxCardW, effects.get(i), expanded);
            topMostY = rowY;
        }
        lastTopOccupiedY = topMostY;
        return true;
    }

    private static List<MobEffectInstance> collectVisibleEffects(LocalPlayer player) {
        List<MobEffectInstance> effects = new ArrayList<>(4);
        if (player != null) {
            Collection<MobEffectInstance> active = player.getActiveEffects();
            for (MobEffectInstance e : active) {
                if (e != null && e.showIcon()) {
                    effects.add(e);
                }
            }
        }
        if (effects.isEmpty() && auditPreviewEffect) {
            effects.add(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 20 * 85, 1, false, true, true));
            effects.add(new MobEffectInstance(MobEffects.NIGHT_VISION, 20 * 45, 0, false, true, true));
        }
        if (effects.isEmpty()) {
            return List.of();
        }
        effects.sort(Comparator.comparingInt(StatusEffectRenderer::categoryOrder)
                .thenComparing(Comparator.comparingLong(StatusEffectRenderer::remainingTicks).reversed()));
        return effects;
    }

    private static void drawRowReal(GuiGraphics g, Font font, Minecraft mc,
                                    int x, int rowY, int maxCardW,
                                    MobEffectInstance effect, boolean expanded) {
        String time = formatDuration(effect);
        String label = expanded
                ? (TrainHudChrome.cleanPlainText(displayName(effect)) + " " + time)
                : time;
        int maxTextW = Math.min(NAME_MAX_W, Math.max(24, maxCardW - 22));
        if (font.width(label) > maxTextW) {
            label = font.plainSubstrByWidth(label, Math.max(12, maxTextW - font.width("…"))) + "…";
        }
        int cardW = Math.min(maxCardW, 3 + ICON_SIZE + 4 + font.width(label) + 5);
        int accent = accentColor(effect);
        int border = TrainHudChrome.withFixedAlpha(
                TrainHudChrome.lerpColor(TrainHudChrome.activeBrassDim(), accent, 0.36f), 0xA8);

        TrainHudChrome.drawChamferPlaque(g, x, rowY, cardW, ROW_HEIGHT,
                TrainHudChrome.activeSurfaceSubTop(), TrainHudChrome.activeSurfaceSubBottom(), border, 0);
        g.fill(x + 1, rowY + 3, x + 2, rowY + ROW_HEIGHT - 3, TrainHudChrome.withFixedAlpha(accent, 0xCC));

        // Explicit untranslated screen coordinates (x + 3, rowY + 3, 12x12) — zero pose.translate!
        TextureAtlasSprite sprite = mc.getMobEffectTextures().get(effect.getEffect());
        g.blit(x + 3, rowY + 3, 0, ICON_SIZE, ICON_SIZE, sprite);

        int textX = x + 3 + ICON_SIZE + 4;
        int textY = rowY + (ROW_HEIGHT - font.lineHeight) / 2 + 1;
        g.drawString(font, label, textX, textY, timeColor(effect, expanded), true);
    }

    private static void drawRowFake(FakeGuiGraphics g, Font font, Minecraft mc,
                                    int x, int rowY, int maxCardW,
                                    MobEffectInstance effect, boolean expanded) {
        String time = formatDuration(effect);
        String label = expanded
                ? (TrainHudChrome.cleanPlainText(displayName(effect)) + " " + time)
                : time;
        int maxTextW = Math.min(NAME_MAX_W, Math.max(24, maxCardW - 22));
        if (font.width(label) > maxTextW) {
            label = font.plainSubstrByWidth(label, Math.max(12, maxTextW - font.width("…"))) + "…";
        }
        int cardW = Math.min(maxCardW, 3 + ICON_SIZE + 4 + font.width(label) + 5);
        int accent = accentColor(effect);
        int border = TrainHudChrome.withFixedAlpha(
                TrainHudChrome.lerpColor(TrainHudChrome.activeBrassDim(), accent, 0.36f), 0xA8);

        TrainHudChrome.drawChamferPlaque(g, x, rowY, cardW, ROW_HEIGHT,
                TrainHudChrome.activeSurfaceSubTop(), TrainHudChrome.activeSurfaceSubBottom(), border, 0);
        g.fill(x + 1, rowY + 3, x + 2, rowY + ROW_HEIGHT - 3, TrainHudChrome.withFixedAlpha(accent, 0xCC));

        // Explicit untranslated screen coordinates (x + 3, rowY + 3, 12x12) — zero pose.translate before BlitTexAtlasAction!
        TextureAtlasSprite sprite = mc.getMobEffectTextures().get(effect.getEffect());
        g.blit(x + 3, rowY + 3, 0, ICON_SIZE, ICON_SIZE, sprite);

        int textX = x + 3 + ICON_SIZE + 4;
        int textY = rowY + (ROW_HEIGHT - font.lineHeight) / 2 + 1;
        TrainHudChrome.drawSafeString(g, font, label, textX, textY, timeColor(effect, expanded), true);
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
        if (effect.isInfiniteDuration()) {
            return "∞";
        }
        int seconds = Math.max(0, effect.getDuration() / 20);
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    private static int timeColor(MobEffectInstance effect, boolean expanded) {
        if (!effect.isInfiniteDuration() && effect.getDuration() < 100) {
            return TrainHudChrome.STATE_DANGER_TEXT;
        }
        return expanded ? TrainHudChrome.TEXT_PRIMARY : 0xFFC4B699;
    }

    private static int accentColor(MobEffectInstance effect) {
        return switch (effect.getEffect().value().getCategory()) {
            case BENEFICIAL -> TrainHudChrome.STATE_SAFE;
            case HARMFUL -> TrainHudChrome.STATE_DANGER;
            default -> TrainHudChrome.STATE_FROZEN;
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
