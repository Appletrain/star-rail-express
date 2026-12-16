// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.MurderTimeEventComponent;
import io.wifi.starrailexpress.cca.MurderTimeEventComponent.MurderTimeEvent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.StatusBarHUD;
import io.wifi.starrailexpress.client.gui.HudMoodRenderer;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Top-left Murder Time Schedule Rail anchored dynamically below {@link HudMoodRenderer}
 * at {@code Math.max(10, HudMoodRenderer.resolveBottomY() + 4)} to prevent any top-left overlap.
 */
public class MurderTimeHud {
    private static final Set<String> ACTIVE_STATUS_IDS = new HashSet<>();
    private static final int CARD_HEIGHT = 15;
    private static final int CARD_GAP = 3;
    private static int lastRenderedBottomY = 0;

    /** Returns dynamic Y anchor strictly below {@link HudMoodRenderer} (+ {@code MiniGameHudRenderer}). */
    public static int resolveAnchorY() {
        return Math.max(10, HudMoodRenderer.resolveBottomY() + 4);
    }

    public static int resolveBottomY() {
        return lastRenderedBottomY;
    }

    public static void register() {
        CommonHudRenderCallback.EVENT.register((graphics, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || client.level == null || SREClient.gameComponent == null) {
                clearStatusBars();
                lastRenderedBottomY = 0;
                return;
            }
            if (!SREClient.gameComponent.isRunning()
                    || !(SREClient.gameComponent.getGameMode() instanceof io.wifi.starrailexpress.game.modes.SREMurderGameMode)) {
                clearStatusBars();
                lastRenderedBottomY = 0;
                return;
            }
            MurderTimeEventComponent component = MurderTimeEventComponent.KEY.get(client.level);
            if (!component.isEnabled() || !component.isHudEnabled() || !canSeeMurderTime(client)) {
                clearStatusBars();
                lastRenderedBottomY = 0;
                return;
            }
            // Ensure legacy top-center status bar entries are cleared so top-left schedule rail owns rendering cleanly
            clearStatusBars();

            int remainingTicks = Math.max(0, SREGameTimeComponent.KEY.get(client.level).getTime());
            int elapsedTicks = Math.max(0, SREGameTimeComponent.KEY.get(client.level).getResetTime() - remainingTicks);
            List<MurderTimeEvent> visibleEvents = component.getEvents().stream()
                    .filter(event -> event.shouldShowInHud(elapsedTicks))
                    .sorted(Comparator.comparingInt(MurderTimeEvent::elapsedTicks))
                    .limit(3)
                    .toList();

            if (visibleEvents.isEmpty()) {
                lastRenderedBottomY = 0;
                return;
            }

            Font font = client.font;
            int x = HudMoodRenderer.BASE_LEFT_X;
            int y = resolveAnchorY();
            int maxBottom = 0;

            for (MurderTimeEvent event : visibleEvents) {
                boolean warning = event.isWarning(elapsedTicks);
                Component name = warning
                        ? Component.translatable("hud.noellesroles.murder_time.warning",
                                formatTicks(Math.max(0, event.elapsedTicks() - elapsedTicks)), event.displayName())
                        : Component.translatable("hud.noellesroles.murder_time.active", event.displayName());
                float progress = Mth.clamp(event.hudProgress(elapsedTicks), 0.0f, 1.0f);
                drawScheduleSlip(graphics, font, x, y, name, progress, !warning);
                maxBottom = y + CARD_HEIGHT;
                y += CARD_HEIGHT + CARD_GAP;
            }
            lastRenderedBottomY = maxBottom;
        });
    }

    private static void drawScheduleSlip(FakeGuiGraphics g, Font font, int x, int y,
                                         Component rawName, float progress, boolean active) {
        String clean = TrainHudChrome.cleanPlainText(rawName);
        int cardW = Mth.clamp(Math.max(HudMoodRenderer.getActiveGaugeWidth(), font.width(clean) + 20),
                HudMoodRenderer.MIN_GAUGE_WIDTH, HudMoodRenderer.MAX_GAUGE_WIDTH);
        int accent = active ? TrainHudChrome.STATE_DANGER : TrainHudChrome.signalProgressColor(progress);
        int topBg = active ? TrainHudChrome.STATE_DANGER_BG : TrainHudChrome.activeSurfaceSubTop();
        int botBg = active ? 0xEE18080C : TrainHudChrome.activeSurfaceSubBottom();
        int border = active ? TrainHudChrome.STATE_DANGER : TrainHudChrome.activeBrassDim();

        TrainHudChrome.drawChamferPlaque(g, x, y, cardW, CARD_HEIGHT, topBg, botBg, border, 0);
        g.fill(x + 1, y + 2, x + 3, y + CARD_HEIGHT - 2, accent);
        TrainHudChrome.drawMicroDiamond(g, x + 7, y + 6, accent);

        int maxTextW = Math.max(36, cardW - 18);
        if (font.width(clean) > maxTextW) {
            clean = font.plainSubstrByWidth(clean, Math.max(16, maxTextW - font.width("…"))) + "…";
        }
        TrainHudChrome.drawSafeString(g, font, clean, x + 13, y + 2,
                active ? TrainHudChrome.STATE_DANGER_TEXT : TrainHudChrome.TEXT_PRIMARY, true);

        int trackX = x + 13;
        int trackW = Math.max(24, cardW - 18);
        int trackY = y + CARD_HEIGHT - 3;
        g.fill(trackX, trackY, trackX + trackW, trackY + 2, TrainHudChrome.GROOVE_BG);
        int fillW = Math.round(trackW * progress);
        if (fillW > 0) {
            g.fill(trackX, trackY, trackX + fillW, trackY + 2, accent);
        }
    }

    private static boolean canSeeMurderTime(Minecraft client) {
        if (client.player == null || SREClient.gameComponent == null) {
            return false;
        }
        SRERole role = SREClient.gameComponent.getRole(client.player);
        return (role != null && role.canSeeTime()) || GameUtils.isPlayerSpectatingOrCreative(client.player)
                || SREClient.cachedCanSeeTime;
    }

    private static void clearStatusBars() {
        if (ACTIVE_STATUS_IDS.isEmpty()) {
            return;
        }
        ACTIVE_STATUS_IDS.forEach(id -> StatusBarHUD.getInstance().removeStatusBar(id));
        ACTIVE_STATUS_IDS.clear();
    }

    private static String formatTicks(int ticks) {
        int totalSeconds = Math.max(0, ticks / 20);
        int minutes = totalSeconds / 60;
        int seconds = totalSeconds % 60;
        return String.format(Locale.ROOT, "%02d:%02d", minutes, seconds);
    }
}
