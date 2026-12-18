// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

public class StatusBarHUD {
    private static final StatusBarHUD INSTANCE = new StatusBarHUD();
    private final Map<String, StatusBar> statusBars = new ConcurrentHashMap<>();
    private final Map<String, Long> removalTimers = new ConcurrentHashMap<>();
    private static final int BAR_HEIGHT = 13;
    private static final int BAR_SPACING = 4;
    private static final long FADE_DURATION = 500L;
    private static final long DEFAULT_DURATION = 500000L;

    private StatusBarHUD() {
    }

    public static StatusBarHUD getInstance() {
        return INSTANCE;
    }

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

    /** Vertical space reserved by the current bars, including the final gap. */
    public int reservedHeight() {
        return statusBars.size() * (BAR_HEIGHT + BAR_SPACING);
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
        int currentY = TrainHudChrome.resolveStatusBarStartY(mc);
        if (mc.player != null && mc.player.hasEffect(org.agmas.noellesroles.init.ModEffects.TIME_STOP)) currentY += 30;
        cleanupExpiredBars();
        List<Map.Entry<String, StatusBar>> sortedBars = new ArrayList<>(statusBars.entrySet());
        sortedBars.sort(Comparator.comparingLong(entry -> entry.getValue().creationTime));
        for (Map.Entry<String, StatusBar> entry : sortedBars) {
            StatusBar bar = entry.getValue();
            float progressRatio = bar.getProgress();
            long elapsedTime = System.currentTimeMillis() - bar.creationTime;
            long remainingTime = bar.duration - elapsedTime;
            float alpha = 1.0f;
            if (remainingTime < FADE_DURATION) {
                alpha = Math.max(0.0f, remainingTime / (float) FADE_DURATION);
            }
            if (alpha <= 0.01f)
                continue;
            TrainHudChrome.drawEventStatusBar(guiGraphics, mc.font, screenWidth, currentY, bar.name, progressRatio, alpha);
            currentY += BAR_HEIGHT + BAR_SPACING;
        }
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
