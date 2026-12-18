// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.cca.SREPlayerAFKComponent;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Sleeper carriage drowsiness / AFK warning overlay.
 *
 * <p>Uses localized translation keys ({@code hud.sre.afk.stage1..stage4}), crisp {@code 1.0f}
 * integer-pixel typography inside {@link TrainHudChrome#drawChamferPlaque}, and full {@code F6}
 * low-motion gating (suppressing particle motion, rapid eyelid blinking, and red pulsing).</p>
 */
public class AFKRenderer {
    private static final ResourceLocation AFK_TEXTURE = ResourceLocation.fromNamespaceAndPath("starrailexpress", "textures/gui/afk_effects.png");
    private static final Minecraft mc = Minecraft.getInstance();

    private static class BlinkAnimation {
        float progress = 0.0f;
        boolean isBlinking = false;
        boolean isClosing = true;
        long startTime = 0;
        long holdTime = 0;
        float intensity = 1.0f;
        float lastEyeClosedAmount = 0.0f;
    }

    private static final BlinkAnimation blinkAnim = new BlinkAnimation();
    private static float darkeningAlpha = 0.0f;
    private static float darkeningTarget = 0.0f;
    private static int lastScreenWidth = 0;
    private static int lastScreenHeight = 0;
    private static float[] eyelidCurveCache;
    private static final int EYELID_SEGMENTS = 50;
    private static final List<SleepParticle> sleepParticles = new ArrayList<>();
    private static final Random random = new Random();
    private static long lastParticleSpawn = 0;
    private static final int MAX_PARTICLES = 16;

    private static class SleepParticle {
        float x;
        float y;
        float velocityY;
        float size;
        float alpha;
        long spawnTime;
        int color;

        SleepParticle(float x, float y, int color) {
            this.x = x;
            this.y = y;
            this.velocityY = -0.7f - random.nextFloat() * 0.6f;
            this.size = random.nextFloat() * 1.5f + 1.0f;
            this.alpha = random.nextFloat() * 0.24f + 0.16f;
            this.spawnTime = System.currentTimeMillis();
            this.color = color;
        }

        boolean update() {
            long currentTime = System.currentTimeMillis();
            float delta = (currentTime - spawnTime) / 1000.0f;
            y += velocityY;
            velocityY += 0.02f;
            if (delta > 1.5f) {
                alpha = 1.0f - (delta - 1.5f) / 0.5f;
            }
            return delta > 2.0f || alpha <= 0.0f || y < -20;
        }
    }

    /** Pure localized key selector for AFK drowsiness progression. */
    public static String resolveWarningTranslationKey(float afkProgress) {
        if (afkProgress > 0.95f) {
            return "hud.sre.afk.stage4";
        } else if (afkProgress > 0.90f) {
            return "hud.sre.afk.stage3";
        } else if (afkProgress > 0.85f) {
            return "hud.sre.afk.stage2";
        } else if (afkProgress > 0.80f) {
            return "hud.sre.afk.stage1";
        }
        return "";
    }

    public static void renderAFKEffects(GuiGraphics guiGraphics, float tickDelta) {
        if (mc.player == null || mc.level == null) {
            return;
        }
        if (!SREClient.isPlayerAliveAndInSurvival() || !SREClient.isTrainMoving()) {
            return;
        }
        LocalPlayer player = mc.player;
        SREPlayerAFKComponent afkComponent = SREPlayerAFKComponent.KEY.maybeGet(player).orElse(null);
        if (afkComponent == null) {
            return;
        }
        float afkProgress = afkComponent.getAFKProgress();
        boolean lowMotion = SleeperModalChrome.isLowMotion();

        if (afkProgress > 0.3f) {
            if (afkProgress > 0.5f && !lowMotion) {
                updateSleepParticles(afkProgress);
                renderSleepParticles(guiGraphics);
            } else if (lowMotion && !sleepParticles.isEmpty()) {
                sleepParticles.clear();
            }
            if (afkProgress > 0.6f && !lowMotion) {
                renderBlinkEffect(guiGraphics, afkProgress);
            } else if (lowMotion) {
                blinkAnim.isBlinking = false;
                blinkAnim.progress = 0.0f;
            }
            if (afkProgress > 0.7f) {
                renderDarkeningEffect(guiGraphics, afkProgress, lowMotion);
            }
            if (afkProgress > 0.8f) {
                renderAFKWarning(guiGraphics, afkProgress, lowMotion);
            }
        } else {
            blinkAnim.isBlinking = false;
            blinkAnim.progress = 0.0f;
            darkeningTarget = 0.0f;
        }
    }

    private static void updateSleepParticles(float afkProgress) {
        long currentTime = System.currentTimeMillis();
        if (currentTime - lastParticleSpawn > 320 && sleepParticles.size() < MAX_PARTICLES) {
            float spawnChance = (afkProgress - 0.5f) * 0.05f;
            if (random.nextFloat() < spawnChance) {
                int screenWidth = mc.getWindow().getGuiScaledWidth();
                float x = random.nextFloat() * screenWidth;
                float y = mc.getWindow().getGuiScaledHeight() + 10;
                int color;
                if (afkProgress > 0.9f) {
                    color = TrainHudChrome.STATE_DANGER;
                } else if (afkProgress > 0.8f) {
                    color = TrainHudChrome.STATE_WARN;
                } else if (afkProgress > 0.7f) {
                    color = TrainHudChrome.BRASS_HI;
                } else {
                    color = TrainHudChrome.TEXT_SECONDARY;
                }
                sleepParticles.add(new SleepParticle(x, y, color));
                lastParticleSpawn = currentTime;
            }
        }
        for (int i = sleepParticles.size() - 1; i >= 0; i--) {
            if (sleepParticles.get(i).update()) {
                sleepParticles.remove(i);
            }
        }
    }

    private static void renderSleepParticles(GuiGraphics guiGraphics) {
        if (sleepParticles.isEmpty()) {
            return;
        }
        for (SleepParticle particle : sleepParticles) {
            int alpha = Mth.clamp((int) (particle.alpha * 255), 0, 255);
            if (alpha < 8) {
                continue;
            }
            int color = (alpha << 24) | (particle.color & 0x00FFFFFF);
            int size = Math.max(1, (int) particle.size);
            guiGraphics.fill(
                    (int) particle.x - size, (int) particle.y - size,
                    (int) particle.x + size, (int) particle.y + size,
                    color);
        }
    }

    private static void renderBlinkEffect(GuiGraphics guiGraphics, float afkProgress) {
        long currentTime = System.currentTimeMillis();
        float blinkIntensity = Mth.clamp((afkProgress - 0.6f) / 0.4f, 0.0f, 1.0f);
        blinkAnim.intensity = blinkIntensity;
        float blinkInterval = 3000.0f - 2000.0f * blinkIntensity;
        if (!blinkAnim.isBlinking && currentTime - blinkAnim.startTime > blinkInterval) {
            blinkAnim.isBlinking = true;
            blinkAnim.isClosing = true;
            blinkAnim.progress = 0.0f;
            blinkAnim.startTime = currentTime;
            blinkAnim.holdTime = (long) (100 + blinkIntensity * 50);
        }
        if (blinkAnim.isBlinking) {
            long elapsed = currentTime - blinkAnim.startTime;
            if (blinkAnim.isClosing) {
                blinkAnim.progress = Math.min(elapsed / 80.0f, 1.0f);
                if (blinkAnim.progress >= 1.0f && elapsed > 80 + blinkAnim.holdTime) {
                    blinkAnim.isClosing = false;
                    blinkAnim.startTime = currentTime;
                }
            } else {
                blinkAnim.progress = 1.0f - Math.min(elapsed / 120.0f, 1.0f);
                if (blinkAnim.progress <= 0.0f) {
                    blinkAnim.isBlinking = false;
                    blinkAnim.startTime = currentTime;
                }
            }
            float eyeClosedAmount = blinkAnim.isClosing
                    ? blinkAnim.progress * blinkAnim.progress * blinkAnim.intensity
                    : (1.0f - blinkAnim.progress) * (1.0f - blinkAnim.progress) * blinkAnim.intensity;
            if (Math.abs(eyeClosedAmount - blinkAnim.lastEyeClosedAmount) > 0.01f) {
                renderEyelids(guiGraphics, eyeClosedAmount, blinkAnim.intensity);
                blinkAnim.lastEyeClosedAmount = eyeClosedAmount;
            }
        }
    }

    private static void updateEyelidCurveCache() {
        if (eyelidCurveCache == null || eyelidCurveCache.length != EYELID_SEGMENTS) {
            eyelidCurveCache = new float[EYELID_SEGMENTS];
        }
        for (int i = 0; i < EYELID_SEGMENTS; i++) {
            float normalizedX = (float) i / (EYELID_SEGMENTS - 1) * 2.0f - 1.0f;
            eyelidCurveCache[i] = (float) Math.cos(normalizedX * Math.PI * 0.5f);
        }
    }

    private static void renderEyelids(GuiGraphics guiGraphics, float eyeClosedAmount, float intensity) {
        int screenWidth = mc.getWindow().getGuiScaledWidth();
        int screenHeight = mc.getWindow().getGuiScaledHeight();
        if (screenWidth != lastScreenWidth || screenHeight != lastScreenHeight || eyelidCurveCache == null) {
            updateEyelidCurveCache();
            lastScreenWidth = screenWidth;
            lastScreenHeight = screenHeight;
        }
        renderUpperEyelidOptimized(guiGraphics, screenWidth, screenHeight, eyeClosedAmount, intensity);
        renderLowerEyelidOptimized(guiGraphics, screenWidth, screenHeight, eyeClosedAmount, intensity);
    }

    private static void renderUpperEyelidOptimized(
            GuiGraphics guiGraphics, int screenWidth, int screenHeight, float closedAmount, float intensity) {
        int segmentWidth = Math.max(1, screenWidth / EYELID_SEGMENTS);
        float maxHeight = screenHeight * 0.25f * intensity;
        int currentHeight = (int) (maxHeight * closedAmount);
        for (int i = 0; i < EYELID_SEGMENTS; i++) {
            int x = i * segmentWidth;
            int nextX = (i == EYELID_SEGMENTS - 1) ? screenWidth : (i + 1) * segmentWidth;
            float curve = eyelidCurveCache[i];
            int pointHeight = (int) (currentHeight * (0.7f + 0.3f * curve));
            if (pointHeight > 0) {
                int alpha = 255 - (int) (100 * (1.0f - closedAmount));
                guiGraphics.fill(x, 0, nextX, pointHeight, (alpha << 24) | 0x050810);
                int edgeAlpha = (int) (alpha * 0.7f);
                guiGraphics.fill(x, pointHeight, nextX, pointHeight + 1, (edgeAlpha << 24) | 0x050810);
            }
        }
    }

    private static void renderLowerEyelidOptimized(
            GuiGraphics guiGraphics, int screenWidth, int screenHeight, float closedAmount, float intensity) {
        int segmentWidth = Math.max(1, screenWidth / EYELID_SEGMENTS);
        float maxHeight = screenHeight * 0.25f * intensity;
        int currentHeight = (int) (maxHeight * closedAmount);
        for (int i = 0; i < EYELID_SEGMENTS; i++) {
            int x = i * segmentWidth;
            int nextX = (i == EYELID_SEGMENTS - 1) ? screenWidth : (i + 1) * segmentWidth;
            float curve = eyelidCurveCache[i];
            int pointHeight = (int) (currentHeight * (0.7f + 0.3f * curve));
            if (pointHeight > 0) {
                int alpha = 255 - (int) (100 * (1.0f - closedAmount));
                int bottomY = screenHeight - pointHeight;
                guiGraphics.fill(x, bottomY, nextX, screenHeight, (alpha << 24) | 0x050810);
                int edgeAlpha = (int) (alpha * 0.7f);
                guiGraphics.fill(x, bottomY - 1, nextX, bottomY, (edgeAlpha << 24) | 0x050810);
            }
        }
    }

    private static void renderDarkeningEffect(GuiGraphics guiGraphics, float afkProgress, boolean lowMotion) {
        float targetDarkening = Mth.clamp((afkProgress - 0.7f) / 0.3f, 0.0f, 1.0f) * 0.55f;
        darkeningTarget = targetDarkening;
        darkeningAlpha = lowMotion ? targetDarkening : Mth.lerp(0.1f, darkeningAlpha, darkeningTarget);
        if (darkeningAlpha > 0.01f) {
            int screenWidth = mc.getWindow().getGuiScaledWidth();
            int screenHeight = mc.getWindow().getGuiScaledHeight();
            int alpha = Mth.clamp((int) (darkeningAlpha * 190), 0, 220);
            guiGraphics.fill(0, 0, screenWidth, screenHeight, (alpha << 24) | 0x050810);
            if (darkeningAlpha > 0.25f) {
                renderSimpleEdgeDarkening(guiGraphics, screenWidth, screenHeight, darkeningAlpha);
            }
        }
    }

    private static void renderSimpleEdgeDarkening(
            GuiGraphics guiGraphics, int screenWidth, int screenHeight, float alpha) {
        int edgeSize = (int) (screenHeight * 0.1f);
        int edgeAlpha = Mth.clamp((int) (alpha * 145), 0, 220);
        guiGraphics.fill(0, 0, screenWidth, edgeSize, (edgeAlpha << 24) | 0x050810);
        guiGraphics.fill(0, screenHeight - edgeSize, screenWidth, screenHeight, (edgeAlpha << 24) | 0x050810);
        int sideEdgeSize = (int) (screenWidth * 0.05f);
        int sideAlpha = Mth.clamp((int) (alpha * 95), 0, 200);
        guiGraphics.fill(0, 0, sideEdgeSize, screenHeight, (sideAlpha << 24) | 0x050810);
        guiGraphics.fill(screenWidth - sideEdgeSize, 0, screenWidth, screenHeight, (sideAlpha << 24) | 0x050810);
    }

    private static void renderAFKWarning(GuiGraphics guiGraphics, float afkProgress, boolean lowMotion) {
        if (mc.player == null) {
            return;
        }
        String key = resolveWarningTranslationKey(afkProgress);
        if (key.isEmpty()) {
            return;
        }

        boolean critical = afkProgress > 0.90f;
        int textColor;
        int borderColor;
        int topBg;
        int botBg;
        if (critical) {
            float pulse = (!lowMotion && afkProgress > 0.95f)
                    ? (0.76f + 0.24f * (Mth.sin(System.currentTimeMillis() * 0.004f) * 0.5f + 0.5f))
                    : 1.0f;
            textColor = TrainHudChrome.withAlpha(TrainHudChrome.STATE_DANGER_TEXT, pulse);
            borderColor = TrainHudChrome.STATE_DANGER;
            topBg = TrainHudChrome.STATE_DANGER_BG;
            botBg = 0xE61E090D;
        } else {
            textColor = TrainHudChrome.STATE_WARN;
            borderColor = TrainHudChrome.activeBrass();
            topBg = TrainHudChrome.activeSurfaceTop();
            botBg = TrainHudChrome.activeSurfaceBottom();
        }

        String text = TrainHudChrome.cleanPlainText(Component.translatable(key));
        int screenWidth = mc.getWindow().getGuiScaledWidth();
        int dotSpan = 8;
        int textWidth = mc.font.width(text);
        int padX = 8;
        int plaqueH = 16;
        int plaqueW = padX * 2 + dotSpan + textWidth;
        int plaqueX = (screenWidth - plaqueW) / 2;
        int plaqueY = Math.max(28, TrainHudChrome.resolveStatusBarStartY(mc) + 2);

        TrainHudChrome.drawChamferPlaque(
                guiGraphics, plaqueX, plaqueY, plaqueW, plaqueH,
                topBg, botBg, borderColor, TrainHudChrome.activeBrassHi());
        TrainHudChrome.drawMicroDiamond(
                guiGraphics, plaqueX + padX + 2, plaqueY + plaqueH / 2,
                critical ? TrainHudChrome.STATE_DANGER : TrainHudChrome.STATE_WARN);
        TrainHudChrome.drawSafeString(
                guiGraphics, mc.font, text,
                plaqueX + padX + dotSpan,
                plaqueY + (plaqueH - mc.font.lineHeight) / 2 + 1,
                textColor, true);
    }

    public static void tick() {
        if (Math.abs(darkeningAlpha - darkeningTarget) > 0.01f) {
            darkeningAlpha = Mth.lerp(0.05f, darkeningAlpha, darkeningTarget);
        }
        if (mc.level != null && mc.level.getGameTime() % 10 == 0) {
            for (int i = sleepParticles.size() - 1; i >= 0; i--) {
                SleepParticle particle = sleepParticles.get(i);
                if (particle.y < -20 || particle.alpha <= 0.0f) {
                    sleepParticles.remove(i);
                }
            }
        }
    }

    public static void resetEffects() {
        blinkAnim.isBlinking = false;
        blinkAnim.progress = 0.0f;
        darkeningAlpha = 0.0f;
        darkeningTarget = 0.0f;
        sleepParticles.clear();
    }
}
