// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.meeting.client;

import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.content.vote.client.VoteScreen;
import net.exmo.sre.meeting.MeetingManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.hud.MapStatusBarHudRenderer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Emergency Meeting &amp; Corpse Discovery cinematic intro and discussion HUD.
 *
 * <p>Coordinates top-center discussion timer placement with {@link TimeRenderer} and
 * {@link TrainHudChrome#resolveStatusBarStartY}, yields cleanly whenever {@link VoteScreen} is open,
 * and anchors the bottom speaking prompt at {@code bottomY <= screenHeight - 48}
 * (exposing {@link #resolveBottomPromptTopY(int)}) so {@code SubtitleHUD}, speaking prompt,
 * stamina gauge, and hotbar stack cleanly with zero overlap.</p>
 */
@Environment(EnvType.CLIENT)
public final class MeetingHud {
    public static final int SPEAKING_PROMPT_HEIGHT = 14;
    public static final int SPEAKING_PROMPT_BOTTOM_CLEARANCE = 48;

    private static final long INTRO_TITLE_MS = 650;
    private static final long FADE_OUT_MS = 400;

    private MeetingHud() {
    }

    public static void register() {
        HudRenderCallback.EVENT.register(MeetingHud::render);
    }

    public static boolean shouldSuppressForScreen(@Nullable Screen screen) {
        return screen instanceof VoteScreen;
    }

    /** Returns {@code true} whenever an intro or discussion meeting overlay is actively occupying top-center HUD space. */
    public static boolean isMeetingHudActive() {
        int phase = MeetingClientHandler.phase;
        return phase == MeetingManager.PHASE_INTRO || phase == MeetingManager.PHASE_DISCUSS;
    }

    /**
     * Pure layout calculator for {@code MeetingHud}'s top discussion plaque Y coordinate.
     * Anchors at {@code y = 6} when {@link TimeRenderer} yielded ({@code topCenterBottomY <= 8}),
     * and offsets to {@code resolvedStatusBarStartY} if any top-center clock/capsule already rendered.
     */
    public static int computeTopPanelY(int topCenterBottomY, int resolvedStatusBarStartY) {
        if (topCenterBottomY > 8) {
            return Math.max(6, resolvedStatusBarStartY);
        }
        return 6;
    }

    /**
     * Pure layout calculator for {@code MeetingHud}'s bottom speaking prompt top Y coordinate.
     * Returns {@code -1} when inactive; otherwise places the {@code 14px} capsule so its bottom edge sits
     * at {@code screenHeight - 48} ({@code <= screenHeight - 46}, leaving {@code >= 8px} dark gap above
     * {@code StaminaDefaultRenderer}'s {@code 11x11} icon tray top at {@code screenHeight - 40}).
     */
    public static int computeBottomPromptTopY(int screenHeight, boolean promptVisible, boolean mapStatusBarActive) {
        if (!promptVisible) {
            return -1;
        }
        int bottomClearance = mapStatusBarActive ? 58 : SPEAKING_PROMPT_BOTTOM_CLEARANCE;
        return Math.max(24, screenHeight - bottomClearance - SPEAKING_PROMPT_HEIGHT);
    }

    /**
     * Returns the live top Y coordinate of {@code MeetingHud}'s bottom speaking prompt when visible,
     * or {@code -1} when inactive, allowing {@code SubtitleHUD} to stack cleanly above it.
     */
    public static int resolveBottomPromptTopY(int screenHeight) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.level == null || client.options.hideGui
                || shouldSuppressForScreen(client.screen)) {
            return -1;
        }
        if (MeetingClientHandler.phase != MeetingManager.PHASE_DISCUSS) {
            return -1;
        }
        boolean selfParticipant = MeetingClientHandler.participants != null
                && MeetingClientHandler.participants.contains(client.player.getUUID());
        return computeBottomPromptTopY(screenHeight, selfParticipant, MapStatusBarHudRenderer.isRenderedThisFrame());
    }

    private static void render(GuiGraphics g, DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null || client.options.hideGui
                || shouldSuppressForScreen(client.screen)) {
            return;
        }
        int phase = MeetingClientHandler.phase;
        long sincePhase = Util.getMillis() - MeetingClientHandler.phaseChangeMillis;
        if (phase == MeetingManager.PHASE_INTRO) {
            renderIntro(g, client, sincePhase);
        } else if (phase == MeetingManager.PHASE_DISCUSS) {
            renderDiscussion(g, client);
        } else if (MeetingClientHandler.lastPhase != MeetingManager.PHASE_NONE
                && sincePhase < FADE_OUT_MS
                && !SleeperModalChrome.isLowMotion()) {
            float fade = 1.0F - sincePhase / (float) FADE_OUT_MS;
            int lineCol = TrainHudChrome.withAlpha(TrainHudChrome.activeBrass(), 0.40F * fade);
            if ((lineCol >>> 24) >= 4) {
                int cy = g.guiHeight() / 2;
                g.fill(0, cy, g.guiWidth(), cy + 1, lineCol);
            }
        }
    }

    private static void renderIntro(GuiGraphics g, Minecraft client, long sincePhase) {
        int w = g.guiWidth();
        int h = g.guiHeight();
        boolean lowMotion = SleeperModalChrome.isLowMotion();

        boolean still = SleeperModalChrome.isMotionDisabled();
        float barT = still ? 1.0F : lowMotion
                ? MeetingClientHandler.easeOutCubic(Mth.clamp(sincePhase / 180.0F, 0.0F, 1.0F))
                : MeetingClientHandler.easeOutCubic(Mth.clamp(sincePhase / 450.0F, 0.0F, 1.0F));
        int barH = (int) (h * 0.16F * barT);
        g.fillGradient(0, 0, w, barH, 0xF4060A14, 0xCC091020);
        g.fillGradient(0, h - barH, w, h, 0xCC091020, 0xF4060A14);
        if (barH > 2) {
            int ruleCol = TrainHudChrome.withFixedAlpha(TrainHudChrome.activeBrass(), 0x88);
            g.fill(0, barH - 1, w, barH, ruleCol);
            g.fill(0, h - barH, w, h - barH + 1, ruleCol);
        }

        boolean bodyFound = !MeetingClientHandler.victimName.isEmpty();
        Component title = Component.translatable(bodyFound ? "meeting.sre.title.body" : "meeting.sre.title.emergency");
        if (MeetingClientHandler.reporterName == null) {
            MeetingClientHandler.reporterName = "meeting.sre.subtitle.a_player";
        }
        Component reporterNameComponent = MeetingClientHandler.reporterName.equals("meeting.sre.subtitle.a_player")
                ? Component.translatable("meeting.sre.subtitle.a_player")
                : Component.literal(MeetingClientHandler.reporterName);
        Component subtitle = bodyFound
                ? Component.translatable("meeting.sre.subtitle.body", reporterNameComponent, MeetingClientHandler.victimName)
                : Component.translatable("meeting.sre.subtitle.emergency", reporterNameComponent);

        float titleT = Mth.clamp(sincePhase / (float) INTRO_TITLE_MS, 0.0F, 1.0F);
        int shakeX = 0;
        int shakeY = 0;
        if (!lowMotion && sincePhase < 450) {
            float shake = (1.0F - sincePhase / 450.0F) * 2.0F;
            shakeX = Math.round(shake * Mth.sin(sincePhase * 0.9F));
            shakeY = Math.round(shake * Mth.cos(sincePhase * 1.3F));
        }
        int titleAlpha = still ? 255 : (int) (255 * Mth.clamp(sincePhase / 180.0F, 0.0F, 1.0F));
        var font = client.font;

        // Strictly integer 2.0f scale (or 1.0f if title exceeds viewport width)
        int titleW = font.width(title);
        int intScale = (titleW * 2 <= w - 24) ? 2 : 1;
        int titleBaseY = Math.round(h * 0.36F);
        int titleColor = (titleAlpha << 24) | ((bodyFound ? TrainHudChrome.STATE_DANGER_TEXT : TrainHudChrome.activeBrassHi()) & 0x00FFFFFF);

        if ((titleColor >>> 24) >= 8) {
            g.pose().pushPose();
            g.pose().translate(w / 2 + shakeX - (titleW * intScale) / 2, titleBaseY + shakeY - (font.lineHeight * intScale) / 2, 0.0F);
            if (intScale == 2) {
                g.pose().scale(2.0F, 2.0F, 1.0F);
            }
            TrainHudChrome.drawSafeString(g, font, title, 0, 0, titleColor, true);
            g.pose().popPose();
        }

        if ((lowMotion && titleAlpha >= 8) || titleT > 0.35F) {
            float lineT = lowMotion ? barT : MeetingClientHandler.easeOutCubic((titleT - 0.35F) / 0.65F);
            int lineHalf = (int) (w * 0.18F * lineT);
            int ly = titleBaseY + 16;
            g.fill(w / 2 - lineHalf, ly, w / 2 + lineHalf, ly + 1, TrainHudChrome.activeBrass());
            g.fill(w / 2 - lineHalf / 2, ly + 3, w / 2 + lineHalf / 2, ly + 4,
                    TrainHudChrome.withFixedAlpha(TrainHudChrome.activeBrassDim(), 0xAA));
            TrainHudChrome.drawMicroDiamond(g, w / 2, ly, TrainHudChrome.activeBrassHi());
        }

        if (lowMotion || sincePhase > 420) {
            int subAlpha = lowMotion ? titleAlpha : (int) (255 * Mth.clamp((sincePhase - 420) / 260.0F, 0.0F, 1.0F));
            int subColor = (subAlpha << 24) | (TrainHudChrome.TEXT_PRIMARY & 0x00FFFFFF);
            if ((subColor >>> 24) >= 8) {
                drawReportInfo(g, client, subtitle, w / 2, titleBaseY + 25, subColor, w - 28, false);
            }
        }
    }

    private static void renderDiscussion(GuiGraphics g, Minecraft client) {
        int w = g.guiWidth();
        var font = client.font;
        boolean lowMotion = SleeperModalChrome.isLowMotion();

        int panelW = Math.min(232, Math.max(148, w / 2));
        int panelH = 34;
        int px = (w - panelW) / 2;
        int py = computeTopPanelY(
                TrainHudChrome.topCenterBottomY,
                TrainHudChrome.resolveStatusBarStartY(client));

        TrainHudChrome.drawChamferPlaque(
                g, px, py, panelW, panelH,
                TrainHudChrome.activeSurfaceTop(),
                TrainHudChrome.activeSurfaceBottom(),
                TrainHudChrome.activeBrassDim(),
                TrainHudChrome.activeBrassHi());

        long remainingTicks = Math.max(0, MeetingClientHandler.phaseEndGameTime - client.level.getGameTime());
        int seconds = (int) (remainingTicks / 20);
        String timeText = String.format("%d:%02d", seconds / 60, seconds % 60);
        int timeColor;
        if (seconds <= 10) {
            timeColor = (!lowMotion && client.level.getGameTime() % 20 >= 10)
                    ? TrainHudChrome.STATE_WARN
                    : TrainHudChrome.STATE_DANGER_TEXT;
        } else if (seconds <= 30) {
            timeColor = TrainHudChrome.STATE_WARN;
        } else {
            timeColor = TrainHudChrome.TEXT_PRIMARY;
        }

        Component header = Component.translatable("meeting.sre.discussion").withStyle(ChatFormatting.BOLD);
        TrainHudChrome.drawSafeString(
                g, font, header, w / 2 - font.width(header) / 2, py + 5, TrainHudChrome.activeBrassHi(), true);
        TrainHudChrome.drawSafeString(
                g, font, timeText, w / 2 - font.width(timeText) / 2, py + 17, timeColor, true);

        float progress = MeetingClientHandler.discussTotalTicks > 0
                ? Mth.clamp(remainingTicks / (float) MeetingClientHandler.discussTotalTicks, 0.0F, 1.0F)
                : 0.0F;
        int barX0 = px + 5;
        int barX1 = px + panelW - 5;
        int barY = py + panelH - 4;
        g.fill(barX0, barY, barX1, barY + 2, TrainHudChrome.GROOVE_BG);
        int fillX = barX0 + Math.round((barX1 - barX0) * progress);
        if (fillX > barX0) {
            g.fill(barX0, barY, fillX, barY + 2, TrainHudChrome.signalProgressColor(1.0F - progress));
        }

        int nextY = py + panelH + 4;
        nextY = renderSpeakers(g, client, nextY);

        if (MeetingClientHandler.reporterName == null) {
            MeetingClientHandler.reporterName = "meeting.sre.subtitle.a_player";
        }
        Component reporterNameComponent = MeetingClientHandler.reporterName.equals("meeting.sre.subtitle.a_player")
                ? Component.translatable("meeting.sre.subtitle.a_player")
                : Component.literal(MeetingClientHandler.reporterName);
        if (!MeetingClientHandler.victimName.isEmpty()) {
            Component reportInfo = Component.translatable(
                    "meeting.sre.subtitle.body", reporterNameComponent, MeetingClientHandler.victimName);
            drawReportInfo(g, client, reportInfo, w / 2, nextY + 2, TrainHudChrome.TEXT_PRIMARY, w - 24, true);
        }

        boolean self = client.player != null
                && MeetingClientHandler.participants != null
                && MeetingClientHandler.participants.contains(client.player.getUUID());
        if (self) {
            boolean speaking = MeetingClientHandler.isSpeakingToggled();
            Component hint;
            int textCol;
            int borderCol;
            if (speaking) {
                hint = Component.translatable("meeting.sre.speaking");
                float pulse = lowMotion
                        ? 1.0F
                        : (0.72F + 0.28F * Mth.sin((Util.getMillis() % 900L) / 900.0F * Mth.TWO_PI));
                textCol = TrainHudChrome.withAlpha(TrainHudChrome.STATE_SAFE, pulse);
                borderCol = TrainHudChrome.STATE_SAFE;
            } else {
                hint = Component.translatable(
                        "meeting.sre.speak_hint", MeetingClientHandler.speakKey.getTranslatedKeyMessage());
                textCol = TrainHudChrome.TEXT_SECONDARY;
                borderCol = TrainHudChrome.activeBrassDim();
            }
            int hintW = font.width(hint);
            int pillW = Math.min(w - 16, hintW + 14);
            int pillH = SPEAKING_PROMPT_HEIGHT;
            int pillX = (w - pillW) / 2;
            int pillY = computeBottomPromptTopY(
                    g.guiHeight(), true, MapStatusBarHudRenderer.isRenderedThisFrame());
            TrainHudChrome.drawChamferPlaque(
                    g, pillX, pillY, pillW, pillH,
                    speaking ? TrainHudChrome.STATE_SAFE_BG : TrainHudChrome.activeSurfaceSubTop(),
                    speaking ? 0xDC081A15 : TrainHudChrome.activeSurfaceSubBottom(),
                    borderCol, TrainHudChrome.activeBrass());
            TrainHudChrome.drawSafeString(
                    g, font, hint, pillX + (pillW - hintW) / 2, pillY + (pillH - font.lineHeight) / 2 + 1, textCol, true);
        }
    }

    /**
     * Integer {@code 1.0f} word-wrapped report summary (zero fractional scaling).
     */
    private static void drawReportInfo(
            GuiGraphics g, Minecraft client, Component text, int cx, int y, int color, int maxWidth, boolean framed) {
        var font = client.font;
        int safeMaxW = Math.max(80, maxWidth);
        List<FormattedCharSequence> lines = font.split(text, safeMaxW);
        if (lines.isEmpty()) {
            return;
        }
        int blockW = 0;
        for (FormattedCharSequence seq : lines) {
            blockW = Math.max(blockW, font.width(seq));
        }
        int blockH = lines.size() * font.lineHeight + (lines.size() - 1) * 2;
        if (framed) {
            int pw = blockW + 14;
            int ph = blockH + 6;
            TrainHudChrome.drawChamferPlaque(
                    g, cx - pw / 2, y - 3, pw, ph,
                    TrainHudChrome.activeSurfaceSubTop(),
                    TrainHudChrome.activeSurfaceSubBottom(),
                    TrainHudChrome.activeBrassDim(),
                    TrainHudChrome.activeBrass());
        }
        int cy = y;
        for (FormattedCharSequence seq : lines) {
            g.drawString(font, seq, cx - font.width(seq) / 2, cy, color, true);
            cy += font.lineHeight + 2;
        }
    }

    private static int renderSpeakers(GuiGraphics g, Minecraft client, int y) {
        if (MeetingClientHandler.speakers.isEmpty()) {
            return y;
        }
        var font = client.font;
        int gap = 5;
        int totalW = 0;
        List<Component> names = new ArrayList<>();
        for (UUID uuid : MeetingClientHandler.speakers) {
            Player speaker = client.level.getPlayerByUUID(uuid);
            if (speaker == null) {
                continue;
            }
            Component name = speaker.getName();
            names.add(name);
            totalW += font.width(name) + 12 + gap;
        }
        if (names.isEmpty()) {
            return y;
        }
        totalW -= gap;
        int x = (g.guiWidth() - totalW) / 2;
        float pulse = SleeperModalChrome.isLowMotion()
                ? 1.0F
                : (0.65F + 0.35F * Mth.sin((Util.getMillis() % 1100L) / 1100.0F * Mth.TWO_PI));
        int borderColor = TrainHudChrome.withAlpha(TrainHudChrome.activeBrassHi(), pulse);

        for (Component name : names) {
            int cardW = font.width(name) + 12;
            TrainHudChrome.drawChamferPlaque(
                    g, x, y, cardW, 14,
                    TrainHudChrome.activeSurfaceTop(),
                    TrainHudChrome.activeSurfaceBottom(),
                    borderColor,
                    TrainHudChrome.activeBrassHi());
            TrainHudChrome.drawSafeString(g, font, name, x + 6, y + 3, TrainHudChrome.TEXT_PRIMARY, true);
            x += cardW + gap;
        }
        return y + 16;
    }
}
