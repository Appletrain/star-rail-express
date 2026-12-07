// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;
import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREPlayerAFKComponent;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
public class AFKRenderer {
    private static final ResourceLocation AFK_TEXTURE = SRE.id("textures/gui/afk_effects.png");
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
    private static long lastCacheUpdate = 0;
    private static final int EYELID_SEGMENTS = 50;
    private static final List<SleepParticle> sleepParticles = new ArrayList<>();
    private static final Random random = new Random();
    private static long lastParticleSpawn = 0;
    private static final int MAX_PARTICLES = 20;
    private static class SleepParticle {
        float x, y;
        float velocityY;
        float size;
        float alpha;
        long spawnTime;
        int color;
        SleepParticle(float x, float y, int color) {
            this.x = x;
            this.y = y;
            this.velocityY = -0.8f - random.nextFloat() * 0.7f;
            this.size = random.nextFloat() * 2.0f + 1.0f;
            this.alpha = random.nextFloat() * 0.3f + 0.2f;
            this.spawnTime = System.currentTimeMillis();
            this.color = color;
        }
        boolean update() {
            long currentTime = System.currentTimeMillis();
            float delta = (currentTime - spawnTime) / 1000.0f;
            y += velocityY;
            velocityY += 0.02f;
            if (delta > 1.5f) { alpha = 1.0f - (delta - 1.5f) / 0.5f; }
            return delta > 2.0f || alpha <= 0.0f || y < -20;
        }
    }
    public static void renderAFKEffects(GuiGraphics guiGraphics, float tickDelta) {
        if (mc.player == null || mc.level == null)
            return;
        if (!SREClient.isPlayerAliveAndInSurvival())
            return;
        if (!SREClient.isTrainMoving())
            return;
        LocalPlayer player = mc.player;
        SREPlayerAFKComponent afkComponent = SREPlayerAFKComponent.KEY.maybeGet(player).orElse(null);
        if (afkComponent == null)
            return;
        float afkProgress = afkComponent.getAFKProgress();
        if (afkProgress > 0.3f) {
            if (afkProgress > 0.5f) {
                updateSleepParticles(afkProgress);
                renderSleepParticles(guiGraphics, tickDelta);
            }
            if (afkProgress > 0.6f) { renderBlinkEffect(guiGraphics, afkProgress, tickDelta); }
            if (afkProgress > 0.7f) { renderDarkeningEffect(guiGraphics, afkProgress, tickDelta); }
            if (afkProgress > 0.8f) { renderAFKWarning(guiGraphics, afkProgress); }
        } else {
            blinkAnim.isBlinking = false;
            blinkAnim.progress = 0.0f;
            darkeningTarget = 0.0f;
        }
    }
    private static void updateSleepParticles(float afkProgress) {
        long currentTime = System.currentTimeMillis();
        if (currentTime - lastParticleSpawn > 300 && sleepParticles.size() < MAX_PARTICLES) {
            float spawnChance = (afkProgress - 0.5f) * 0.05f;
            if (random.nextFloat() < spawnChance) {
                int screenWidth = mc.getWindow().getGuiScaledWidth();
                float x = random.nextFloat() * screenWidth;
                float y = mc.getWindow().getGuiScaledHeight() + 10;
                int color;
                if (afkProgress > 0.9f) {
                    color = 0xFFFF5555;
                } else if (afkProgress > 0.8f) {
                    color = 0xFFFFAA55;
                } else if (afkProgress > 0.7f) {
                    color = 0xFFFFFF55;
                } else { color = 0xFF55AAFF; }
                sleepParticles.add(new SleepParticle(x, y, color));
                lastParticleSpawn = currentTime;
            }
        }
        for (int i = sleepParticles.size() - 1; i >= 0; i--) {
            if (sleepParticles.get(i).update()) { sleepParticles.remove(i); }
        }
    }
    private static void renderSleepParticles(GuiGraphics guiGraphics, float tickDelta) {
        if (sleepParticles.isEmpty())
            return;
        for (SleepParticle particle : sleepParticles) {
            int alpha = (int) (particle.alpha * 255);
            int color = (alpha << 24) | (particle.color & 0xFFFFFF);
            int size = (int) particle.size;
            guiGraphics.fill((int) particle.x - size, (int) particle.y - size, (int) particle.x + size, (int) particle.y + size,
                    color);
        }
    }
    private static void renderBlinkEffect(GuiGraphics guiGraphics, float afkProgress, float tickDelta) {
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
            float eyeClosedAmount;
            if (blinkAnim.isClosing) {
                eyeClosedAmount = blinkAnim.progress * blinkAnim.progress * blinkAnim.intensity;
            } else { eyeClosedAmount = (1.0f - blinkAnim.progress) * (1.0f - blinkAnim.progress) * blinkAnim.intensity; }
            if (Math.abs(eyeClosedAmount - blinkAnim.lastEyeClosedAmount) > 0.01f) {
                renderEyelids(guiGraphics, eyeClosedAmount, blinkAnim.intensity);
                blinkAnim.lastEyeClosedAmount = eyeClosedAmount;
            }
        }
    }
    private static void updateEyelidCurveCache(int screenWidth) {
        if (eyelidCurveCache == null || eyelidCurveCache.length != EYELID_SEGMENTS) {
            eyelidCurveCache = new float[EYELID_SEGMENTS];
        }
        for (int i = 0; i < EYELID_SEGMENTS; i++) {
            float normalizedX = (float) i / (EYELID_SEGMENTS - 1) * 2.0f - 1.0f;
            eyelidCurveCache[i] = (float) Math.cos(normalizedX * Math.PI * 0.5f);
        }
        lastCacheUpdate = System.currentTimeMillis();
    }
    private static void renderEyelids(GuiGraphics guiGraphics, float eyeClosedAmount, float intensity) {
        int screenWidth = mc.getWindow().getGuiScaledWidth();
        int screenHeight = mc.getWindow().getGuiScaledHeight();
        if (screenWidth != lastScreenWidth || eyelidCurveCache == null) {
            updateEyelidCurveCache(screenWidth);
            lastScreenWidth = screenWidth;
            lastScreenHeight = screenHeight;
        }
        renderUpperEyelidOptimized(guiGraphics, screenWidth, screenHeight, eyeClosedAmount, intensity);
        renderLowerEyelidOptimized(guiGraphics, screenWidth, screenHeight, eyeClosedAmount, intensity);
    }
    private static void renderUpperEyelidOptimized(GuiGraphics guiGraphics, int screenWidth, int screenHeight,
            float closedAmount, float intensity) {
        int segmentWidth = screenWidth / EYELID_SEGMENTS;
        float maxHeight = screenHeight * 0.25f * intensity;
        int currentHeight = (int) (maxHeight * closedAmount);
        for (int i = 0; i < EYELID_SEGMENTS; i++) {
            int x = i * segmentWidth;
            int nextX = (i == EYELID_SEGMENTS - 1) ? screenWidth : (i + 1) * segmentWidth;
            float curve = eyelidCurveCache[i];
            int pointHeight = (int) (currentHeight * (0.7f + 0.3f * curve));
            if (pointHeight > 0) {
                int alpha = 255 - (int) (100 * (1.0f - closedAmount));
                guiGraphics.fill(x, 0, nextX, pointHeight, (alpha << 24) | 0x000000);
                int edgeAlpha = (int) (alpha * 0.7f);
                guiGraphics.fill(x, pointHeight, nextX, pointHeight + 1, (edgeAlpha << 24) | 0x000000);
            }
        }
    }
    private static void renderLowerEyelidOptimized(GuiGraphics guiGraphics, int screenWidth, int screenHeight,
            float closedAmount, float intensity) {
        int segmentWidth = screenWidth / EYELID_SEGMENTS;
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
                guiGraphics.fill(x, bottomY, nextX, screenHeight, (alpha << 24) | 0x000000);
                int edgeAlpha = (int) (alpha * 0.7f);
                guiGraphics.fill(x, bottomY - 1, nextX, bottomY, (edgeAlpha << 24) | 0x000000);
            }
        }
    }
    private static void renderDarkeningEffect(GuiGraphics guiGraphics, float afkProgress, float tickDelta) {
        float targetDarkening = Mth.clamp((afkProgress - 0.7f) / 0.3f, 0.0f, 1.0f) * 0.6f;
        darkeningTarget = targetDarkening;
        float lerpSpeed = 0.1f;
        darkeningAlpha = Mth.lerp(lerpSpeed, darkeningAlpha, darkeningTarget);
        if (darkeningAlpha > 0.01f) {
            int screenWidth = mc.getWindow().getGuiScaledWidth();
            int screenHeight = mc.getWindow().getGuiScaledHeight();
            int alpha = (int) (darkeningAlpha * 200);
            guiGraphics.fill(0, 0, screenWidth, screenHeight, (alpha << 24) | 0x000000);
            if (darkeningAlpha > 0.3f) { renderSimpleEdgeDarkening(guiGraphics, screenWidth, screenHeight, darkeningAlpha); }
        }
    }
    private static void renderSimpleEdgeDarkening(GuiGraphics guiGraphics, int screenWidth, int screenHeight, float alpha) {
        int edgeSize = (int) (screenHeight * 0.1f);
        int edgeAlpha = (int) (alpha * 150);
        guiGraphics.fill(0, 0, screenWidth, edgeSize, (edgeAlpha << 24) | 0x000000);
        guiGraphics.fill(0, screenHeight - edgeSize, screenWidth, screenHeight, (edgeAlpha << 24) | 0x000000);
        int sideEdgeSize = (int) (screenWidth * 0.05f);
        int sideAlpha = (int) (alpha * 100);
        guiGraphics.fill(0, 0, sideEdgeSize, screenHeight, (sideAlpha << 24) | 0x000000);
        guiGraphics.fill(screenWidth - sideEdgeSize, 0, screenWidth, screenHeight, (sideAlpha << 24) | 0x000000);
    }
    private static void renderAFKWarning(GuiGraphics guiGraphics, float afkProgress) {
        if (mc.player == null)
            return;
        String warningText = "";
        int textColor;
        float scale = 1.0f;
        boolean shouldPulse = false;
        if (afkProgress > 0.95f) {
            warningText = "你要睡似了!";
            textColor = 0xFF5555;
            scale = 1.3f;
            shouldPulse = true;
        } else if (afkProgress > 0.9f) {
            warningText = "你正在深度睡眠...";
            textColor = 0xAA0000;
            scale = 1.2f;
        } else if (afkProgress > 0.85f) {
            warningText = "你已经非常困了...";
            textColor = 0xFFAA00;
            scale = 1.1f;
        } else if (afkProgress > 0.8f) {
            warningText = "你快要睡着了...";
            textColor = 0xFFFF00;
        } else { return; }
        if (!warningText.isEmpty()) {
            Component textComponent = Component.literal(warningText).withStyle(ChatFormatting.BOLD);
            int screenWidth = mc.getWindow().getGuiScaledWidth();
            int textWidth = (int) (mc.font.width(textComponent) * scale);
            int x = screenWidth / 2 - textWidth / 2;
            int y = 30;
            if (shouldPulse) {
                float pulse = (Mth.sin(System.currentTimeMillis() * 0.002f) + 1.0f) * 0.5f;
                scale = 1.2f + pulse * 0.2f;
                textWidth = (int) (mc.font.width(textComponent) * scale);
                x = screenWidth / 2 - textWidth / 2;
            }
            PoseStack poseStack = guiGraphics.pose();
            poseStack.pushPose();
            poseStack.translate(x + textWidth / 2.0f, y, 0);
            poseStack.scale(scale, scale, 1.0f);
            poseStack.translate(-(x + textWidth / 2.0f), -y, 0);
            guiGraphics.drawString(mc.font, textComponent, x + 1, y + 1, 0x000000, false);
            guiGraphics.drawString(mc.font, textComponent, x, y, textColor, true);
            poseStack.popPose();
            if (shouldPulse) {
                float flashAlpha = (Mth.sin(System.currentTimeMillis() * 0.005f) + 1.0f) * 0.5f * 0.2f;
                guiGraphics.fill(x - 5, y - 3, x + textWidth + 5, y + mc.font.lineHeight + 3,
                        ((int) (flashAlpha * 255) << 24) | 0xFF0000);
            }
        }
    }
    public static void tick() {
        if (mc.player != null) {
            SREPlayerAFKComponent afkComponent = SREPlayerAFKComponent.KEY.maybeGet(mc.player).orElse(null);
            if (afkComponent != null) {
            }
        }
        if (Math.abs(darkeningAlpha - darkeningTarget) > 0.01f) {
            darkeningAlpha = Mth.lerp(0.05f, darkeningAlpha, darkeningTarget);
        }
        if (mc.level != null && mc.level.getGameTime() % 10 == 0) {
            for (int i = sleepParticles.size() - 1; i >= 0; i--) {
                SleepParticle particle = sleepParticles.get(i);
                if (particle.y < -20 || particle.alpha <= 0.0f) { sleepParticles.remove(i); }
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
