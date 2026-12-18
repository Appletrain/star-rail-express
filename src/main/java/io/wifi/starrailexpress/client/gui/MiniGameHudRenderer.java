// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.contract.client.HudVisibilityGate;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.NotNull;

/**
 * Docked chamfered Antique-Brass MiniGame & Sabotage sub-gauge attached cleanly below
 * {@link HudMoodRenderer}'s Telegraph Task Slip Rail.
 */
public class MiniGameHudRenderer {
    private static final int MINIGAME_NOTICE_DURATION = 70;
    private static final int SUB_GAUGE_HEIGHT = 16;
    private static final int SUB_GAUGE_GAP = 2;

    private static int lastMinigamePending = -1;
    private static int lastMinigameTokens = -1;
    private static int minigameNoticeTicks = 0;
    private static Component minigameNoticeText = Component.empty();

    public static void render(@NotNull Player player, Font textRenderer, FakeGuiGraphics context, DeltaTracker tickCounter) {
        if (HudVisibilityGate.suppressed(HudVisibilityGate.Layer.MINIGAME)) return;
        SREGameWorldComponent gameWorldComponent = SREClient.gameComponent;
        if (gameWorldComponent == null || !gameWorldComponent.isRunning() || !SREClient.isPlayerAliveAndInSurvival()) {
            HudMoodRenderer.notifyMiniGameBottomLocalY(0);
            return;
        }
        SREPlayerMinigameTaskComponent minigameTask = SREPlayerMinigameTaskComponent.KEY.get(player);
        if (minigameTask == null) {
            HudMoodRenderer.notifyMiniGameBottomLocalY(0);
            return;
        }
        tickMinigameNotice(minigameTask);
        int lineY = HudMoodRenderer.getLocalNextSlipY();
        int maxBottom = 0;
        if (minigameTask.hasPendingTask() || minigameNoticeTicks > 0) {
            renderMinigameTaskHud(textRenderer, context, minigameTask, lineY);
            maxBottom = lineY + SUB_GAUGE_HEIGHT;
            lineY += SUB_GAUGE_HEIGHT + SUB_GAUGE_GAP;
        }
        if (minigameTask.hasSabotageTask()) {
            renderSabotageTaskHud(textRenderer, context, minigameTask, lineY);
            maxBottom = lineY + SUB_GAUGE_HEIGHT;
        }
        HudMoodRenderer.notifyMiniGameBottomLocalY(maxBottom);
    }

    private static void tickMinigameNotice(SREPlayerMinigameTaskComponent minigameTask) {
        int pending = minigameTask.getPendingMinigameTasks();
        int tokens = minigameTask.getTokens();
        if (lastMinigamePending < 0 || lastMinigameTokens < 0) {
            lastMinigamePending = pending;
            lastMinigameTokens = tokens;
            return;
        }
        if (pending > lastMinigamePending) {
            minigameNoticeText = Component.translatable("subtitle.minigame_task.new");
            minigameNoticeTicks = MINIGAME_NOTICE_DURATION;
        } else if (tokens > lastMinigameTokens) {
            minigameNoticeText = Component.translatable("subtitle.minigame_task.done", tokens - lastMinigameTokens);
            minigameNoticeTicks = MINIGAME_NOTICE_DURATION;
        }
        lastMinigamePending = pending;
        lastMinigameTokens = tokens;
        if (minigameNoticeTicks > 0) {
            minigameNoticeTicks--;
        }
    }

    private static void renderMinigameTaskHud(Font textRenderer, FakeGuiGraphics context,
                                              SREPlayerMinigameTaskComponent minigameTask, int lineY) {
        Component title;
        if (minigameTask.hasPendingTask()) {
            var targetMg = minigameTask.getTargetMinigame();
            if (targetMg != null) {
                title = Component.translatable("hud.sre.minigame_task_specific", targetMg.displayName());
            } else {
                title = Component.translatable("hud.sre.minigame_task_any");
            }
        } else {
            title = Component.translatable("hud.sre.minigame_task_any");
        }

        boolean hasNotice = minigameNoticeTicks > 0 && minigameNoticeText != null;
        String titleClean = TrainHudChrome.cleanPlainText(title);
        String noticeClean = hasNotice ? TrainHudChrome.cleanPlainText(minigameNoticeText) : "";
        String combined = (!noticeClean.isEmpty()) ? (titleClean + " · " + noticeClean) : titleClean;

        int x = HudMoodRenderer.BASE_LEFT_X;
        int w = Mth.clamp(Math.max(HudMoodRenderer.getActiveGaugeWidth(), textRenderer.width(combined) + 20),
                HudMoodRenderer.MIN_GAUGE_WIDTH, HudMoodRenderer.MAX_GAUGE_WIDTH);

        float noticeProgress = hasNotice
                ? Mth.clamp(minigameNoticeTicks / (float) MINIGAME_NOTICE_DURATION, 0.0f, 1.0f)
                : 1.0f;
        float pulse = (hasNotice && !SleeperModalChrome.isLowMotion())
                ? (0.5f + 0.5f * Mth.sin((MINIGAME_NOTICE_DURATION - minigameNoticeTicks) * 0.35f))
                : 0.0f;

        int border = hasNotice
                ? TrainHudChrome.lerpColor(TrainHudChrome.activeBrass(), TrainHudChrome.activeBrassHi(), 0.45f * pulse)
                : TrainHudChrome.activeBrassDim();
        TrainHudChrome.drawChamferPlaque(context, x, lineY, w, SUB_GAUGE_HEIGHT,
                TrainHudChrome.activeSurfaceSubTop(), TrainHudChrome.activeSurfaceSubBottom(),
                border, TrainHudChrome.activeBrass());
        context.fill(x + 1, lineY + 2, x + 3, lineY + SUB_GAUGE_HEIGHT - 2, TrainHudChrome.activeBrassHi());
        TrainHudChrome.drawMicroDiamond(context, x + 7, lineY + 6, TrainHudChrome.activeBrassHi());

        int maxTextW = Math.max(32, w - 18);
        String shown = fontFit(textRenderer, combined, maxTextW);
        TrainHudChrome.drawSafeString(context, textRenderer, shown, x + 13, lineY + 2,
                hasNotice ? TrainHudChrome.activeBrassHi() : TrainHudChrome.TEXT_PRIMARY, true);

        // Graduated 2px sub-gauge progress track along bottom
        int trackX = x + 13;
        int trackW = Math.max(24, w - 18);
        int trackY = lineY + SUB_GAUGE_HEIGHT - 3;
        context.fill(trackX, trackY, trackX + trackW, trackY + 2, TrainHudChrome.GROOVE_BG);
        int fillW = Math.round(trackW * (minigameTask.hasPendingTask() ? 1.0f : noticeProgress));
        if (fillW > 0) {
            context.fill(trackX, trackY, trackX + fillW, trackY + 1, TrainHudChrome.activeBrassHi());
            context.fill(trackX, trackY + 1, trackX + fillW, trackY + 2, TrainHudChrome.activeBrass());
        }
    }

    private static void renderSabotageTaskHud(Font textRenderer, FakeGuiGraphics context,
                                              SREPlayerMinigameTaskComponent minigameTask, int lineY) {
        var sabotageMg = minigameTask.getSabotageMinigame();
        Component minigameName = sabotageMg != null ? sabotageMg.displayName() : Component.empty();
        Component title = Component.translatable("hud.sre.sabotage_task_specific", minigameName);
        String clean = TrainHudChrome.cleanPlainText(title);

        int x = HudMoodRenderer.BASE_LEFT_X;
        int w = Mth.clamp(Math.max(HudMoodRenderer.getActiveGaugeWidth(), textRenderer.width(clean) + 20),
                HudMoodRenderer.MIN_GAUGE_WIDTH, HudMoodRenderer.MAX_GAUGE_WIDTH);

        TrainHudChrome.drawChamferPlaque(context, x, lineY, w, SUB_GAUGE_HEIGHT,
                TrainHudChrome.STATE_DANGER_BG, 0xEE18080C,
                TrainHudChrome.STATE_DANGER, TrainHudChrome.STATE_DANGER);
        context.fill(x + 1, lineY + 2, x + 3, lineY + SUB_GAUGE_HEIGHT - 2, TrainHudChrome.STATE_DANGER);
        TrainHudChrome.drawMicroDiamond(context, x + 7, lineY + 6, TrainHudChrome.STATE_DANGER_TEXT);

        String shown = fontFit(textRenderer, clean, Math.max(32, w - 18));
        TrainHudChrome.drawSafeString(context, textRenderer, shown, x + 13, lineY + 2,
                TrainHudChrome.STATE_DANGER_TEXT, true);

        int trackX = x + 13;
        int trackW = Math.max(24, w - 18);
        int trackY = lineY + SUB_GAUGE_HEIGHT - 3;
        context.fill(trackX, trackY, trackX + trackW, trackY + 2, TrainHudChrome.GROOVE_BG);
        context.fill(trackX, trackY, trackX + trackW, trackY + 2, TrainHudChrome.STATE_DANGER);
    }

    private static String fontFit(Font font, String text, int maxW) {
        if (font.width(text) <= maxW) {
            return text;
        }
        return font.plainSubstrByWidth(text, Math.max(12, maxW - font.width("…"))) + "…";
    }
}
