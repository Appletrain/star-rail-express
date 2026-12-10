// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.render.hud.stamina.utils;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import org.jetbrains.annotations.NotNull;

public class RedScreenRenderer {
    public static long screenRedEffectStartTime = 0L;
    private static final long SCREEN_RED_EFFECT_DURATION_MS = 300L;
    private static final float MAX_RED_INTENSITY = 0.38f;
    private static long generalScreenEffectStartTime = 0L;
    private static long GENERAL_SCREEN_EFFECT_DURATION_MS = 300L;
    private static int generalScreenEffectColor = 0xD94841;
    private static float generalScreenEffectIntensity = 0.42f;

    public static void renderScreenRedEffect(@NotNull GuiGraphics context, float delta) {
        if (isScreenRedEffectActive()) {
            renderScreenEdgeEffect(context, screenRedEffectStartTime, SCREEN_RED_EFFECT_DURATION_MS, 0xD94841, MAX_RED_INTENSITY);
        }
        if (isGeneralScreenEffectActive()) {
            renderScreenEdgeEffect(context, generalScreenEffectStartTime, GENERAL_SCREEN_EFFECT_DURATION_MS,
                    generalScreenEffectColor, generalScreenEffectIntensity);
        }
    }

    private static void renderScreenEdgeEffect(@NotNull GuiGraphics context, long effectStartTime,
            long effectDurationMs, int color, float maxIntensity) {
        long elapsed = System.currentTimeMillis() - effectStartTime;
        float progress = Math.max(0.0f, 1.0f - (float) elapsed / effectDurationMs);
        float intensity = maxIntensity * progress;
        if (intensity <= 0f) {
            return;
        }
        int screenWidth = context.guiWidth();
        int screenHeight = context.guiHeight();
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int edgeAlpha = (int) (intensity * 255);
        int opaqueColor = (edgeAlpha << 24) | (r << 16) | (g << 8) | b;
        int transparent = 0x00000000;
        int edgeW = Math.max(1, (int) (screenWidth * 0.10f));
        int edgeH = Math.max(1, (int) (screenHeight * 0.12f));

        context.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        context.fillGradient(0, 0, screenWidth, edgeH, opaqueColor, transparent);
        context.fillGradient(0, screenHeight - edgeH, screenWidth, screenHeight, transparent, opaqueColor);
        for (int i = 0; i < edgeW; i++) {
            float alpha = (1f - (float) i / edgeW) * intensity;
            int col = (int) (alpha * 255) << 24 | (r << 16) | (g << 8) | b;
            context.fill(i, 0, i + 1, screenHeight, col);
        }
        for (int i = 0; i < edgeW; i++) {
            float alpha = (1f - (float) i / edgeW) * intensity;
            int col = (int) (alpha * 255) << 24 | (r << 16) | (g << 8) | b;
            context.fill(screenWidth - i - 1, 0, screenWidth - i, screenHeight, col);
        }
        context.flush();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
    }

    private static boolean isScreenRedEffectActive() {
        if (screenRedEffectStartTime == 0L) {
            return false;
        }
        long currentTime = System.currentTimeMillis();
        return (currentTime - screenRedEffectStartTime) < SCREEN_RED_EFFECT_DURATION_MS;
    }

    private static boolean isGeneralScreenEffectActive() {
        if (generalScreenEffectStartTime == 0L) {
            return false;
        }
        long currentTime = System.currentTimeMillis();
        return (currentTime - generalScreenEffectStartTime) < GENERAL_SCREEN_EFFECT_DURATION_MS;
    }

    public static void triggerScreenEdgeEffect(int color, long durationMs, float intensity) {
        generalScreenEffectStartTime = System.currentTimeMillis();
        generalScreenEffectColor = color;
        generalScreenEffectIntensity = intensity;
        GENERAL_SCREEN_EFFECT_DURATION_MS = (int) durationMs;
    }

    public static void triggerScreenEdgeEffect(int color) {
        triggerScreenEdgeEffect(color, 300L, 0.42f);
    }

    public static void triggerScreenEdgeEffect(float intensity) {
        triggerScreenEdgeEffect(0xD94841, 300L, intensity);
    }

    public static void triggerScreenEdgeEffect(int color, long durationMs) {
        triggerScreenEdgeEffect(color, durationMs, 0.42f);
    }
}
