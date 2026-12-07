// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
public class StatusBarHUD {
    private static final StatusBarHUD INSTANCE = new StatusBarHUD();
    private final Map<String, StatusBar> statusBars = new ConcurrentHashMap<>();
    private final Map<String, Long> removalTimers = new ConcurrentHashMap<>();
    private static final float BAR_HEIGHT = 12.0f;
    private static final float BAR_WIDTH = 220.0f;
    private static final float BAR_SPACING = 12.0f;
    private static final long FADE_DURATION = 500L;
    private static final long DEFAULT_DURATION = 500000L;
    private static final int BACKGROUND_COLOR = 0x1A1A2E;
    private static final int BACKGROUND_BORDER = 0xFF3A3F5E;
    private static final int TEXT_COLOR = 0xFFFFFFFF;
    private static final int TEXT_SECONDARY = 0xFFB0B0B0;
    private static final int ACCENT_COLOR = 0xFF00D4FF;
    private static final int[] PROGRESS_COLORS = {
            0xFF00FF00, 0xFF7FFF00, 0xFFFFFF00, 0xFFFF7F00, 0xFFFF3F00, 0xFFFF0000
    };
    private StatusBarHUD() {
    }
    public static StatusBarHUD getInstance() { return INSTANCE; }
    public void addStatusBar(String id, String name, Supplier<Float> progressSupplier) {
        addStatusBar(id, name, progressSupplier, DEFAULT_DURATION);
    }
    public void addStatusBar(StatusInit.StatusBar statusbar) {
        addStatusBar(statusbar.id(), statusbar.name(), statusbar.progressSupplier(), DEFAULT_DURATION);
    }
    public void addStatusBar(String id, String name, Supplier<Float> progressSupplier, long durationMs) {
        StatusBar bar = statusBars.computeIfAbsent(id, k -> new StatusBar());
        bar.name = name;
        bar.progressSupplier = progressSupplier;
        bar.lastUpdateTime = System.currentTimeMillis();
        bar.duration = durationMs;
        bar.creationTime = System.currentTimeMillis();
        removalTimers.put(id, System.currentTimeMillis() + durationMs);
    }
    public void updateStatusBar(String id, String name, float currentProgress) {
        StatusBar bar = statusBars.get(id);
        if (bar != null) {
            bar.name = name;
            bar.progressSupplier = () -> Mth.clamp(currentProgress, 0, 1);
            bar.lastUpdateTime = System.currentTimeMillis();
        }
    }
    public void removeStatusBar(String id) {
        statusBars.remove(id);
        removalTimers.remove(id);
    }
    public void clearAllStatusBars() {
        statusBars.clear();
        removalTimers.clear();
    }
    public void render(GuiGraphics guiGraphics, float partialTicks) {
        if (statusBars.isEmpty())
            return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen != null)
            return;
        if (SREClient.gameComponent == null || !SREClient.gameComponent.isRunning())
            return;
        if (!SREClient.isPlayerAliveAndInSurvival())
            return;
        int screenWidth = mc.getWindow().getGuiScaledWidth();
        int screenHeight = mc.getWindow().getGuiScaledHeight();
        int startY = 20;
        int currentY = startY;
        cleanupExpiredBars();
        List<Map.Entry<String, StatusBar>> sortedBars = new ArrayList<>(statusBars.entrySet());
        sortedBars.sort(Comparator.comparingLong(entry -> entry.getValue().creationTime));
        for (Map.Entry<String, StatusBar> entry : sortedBars) {
            StatusBar bar = entry.getValue();
            float progressRatio = bar.getProgress();
            long elapsedTime = System.currentTimeMillis() - bar.creationTime;
            long remainingTime = bar.duration - elapsedTime;
            float alpha = 1.0f;
            if (remainingTime < FADE_DURATION) { alpha = Math.max(0, remainingTime / (float) FADE_DURATION); }
            if (alpha <= 0.01f)
                continue;
            renderStatusBar(guiGraphics, screenWidth, currentY, bar, progressRatio, alpha);
            currentY += BAR_HEIGHT + BAR_SPACING;
        }
    }
    private void renderStatusBar(GuiGraphics guiGraphics, int screenWidth, int y, StatusBar bar, float progressRatio,
            float alpha) {
        int barWidth = (int) BAR_WIDTH;
        int barHeight = (int) BAR_HEIGHT;
        int barX = (screenWidth - barWidth) / 2;
        int barY = y;
        progressRatio = Mth.clamp(progressRatio, 0.0f, 1.0f);
        int colorIndex = (int) (progressRatio * (PROGRESS_COLORS.length - 1));
        colorIndex = Mth.clamp(colorIndex, 0, PROGRESS_COLORS.length - 1);
        int progressColor = PROGRESS_COLORS[colorIndex];
        int bgColor = applyAlpha(BACKGROUND_COLOR, alpha);
        int borderColor = applyAlpha(BACKGROUND_BORDER, alpha);
        int fillColor = applyAlpha(progressColor, alpha);
        int textColor = applyAlpha(TEXT_COLOR, alpha);
        int secondaryTextColor = applyAlpha(TEXT_SECONDARY, alpha);
        drawFilledRect(guiGraphics, barX, barY, barX + barWidth, barY + barHeight, bgColor);
        drawBorder(guiGraphics, barX, barY, barWidth, barHeight, borderColor);
        if (progressRatio > 0) {
            int filledWidth = (int) ((barWidth - 4) * progressRatio);
            drawFilledRect(guiGraphics, barX + 2, barY + 2, barX + 2 + filledWidth, barY + barHeight - 2, fillColor);
        }
        Minecraft mc = Minecraft.getInstance();
        String titleText = bar.name;
        String percentText = String.format("%.0f%%", progressRatio * 100);
        int titleWidth = mc.font.width(titleText);
        int percentWidth = mc.font.width(percentText);
        int titleX = barX + 6;
        int titleY = barY + 2;
        int percentX = barX + barWidth - percentWidth - 6;
        guiGraphics.drawString(mc.font, titleText, titleX, titleY, textColor, false);
        guiGraphics.drawString(mc.font, percentText, percentX, titleY, secondaryTextColor, false);
    }
    private void drawFilledRect(GuiGraphics guiGraphics, int x1, int y1, int x2, int y2, int color) {
        guiGraphics.fill(x1, y1, x2, y2, color);
    }
    private void drawBorder(GuiGraphics guiGraphics, int x, int y, int width, int height, int color) {
        int borderThickness = 1;
        guiGraphics.fill(x, y, x + width, y + borderThickness, color);
        guiGraphics.fill(x, y + height - borderThickness, x + width, y + height, color);
        guiGraphics.fill(x, y, x + borderThickness, y + height, color);
        guiGraphics.fill(x + width - borderThickness, y, x + width, y + height, color);
    }
    private int applyAlpha(int color, float alpha) {
        int a = (int) ((color >> 24 & 255) * alpha);
        int r = (color >> 16 & 255);
        int g = (color >> 8 & 255);
        int b = (color & 255);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
    private void cleanupExpiredBars() {
        long currentTime = System.currentTimeMillis();
        Iterator<Map.Entry<String, Long>> iterator = removalTimers.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Long> entry = iterator.next();
            if (currentTime > entry.getValue()) {
                statusBars.remove(entry.getKey());
                iterator.remove();
            }
        }
    }
    private static class StatusBar {
        public String name = "";
        public Supplier<Float> progressSupplier = () -> 0.0f;
        public long lastUpdateTime = 0L;
        public long creationTime = 0L;
        public long duration = DEFAULT_DURATION;
        private float smoothProgress = 0.0f;
        public float getProgress() {
            float targetProgress = Mth.clamp(progressSupplier.get(), 0.0f, 1.0f);
            smoothProgress = Mth.lerp(0.15f, smoothProgress, targetProgress);
            return smoothProgress;
        }
    }
}
