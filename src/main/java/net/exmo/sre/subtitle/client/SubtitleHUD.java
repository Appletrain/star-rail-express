// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.subtitle.client;

import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.exmo.sre.meeting.client.MeetingHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

/**
 * Narrative &amp; announcement subtitle banner HUD.
 *
 * <p>Enforces crisp integer-pixel CJK typography ({@code 1.0f} or {@code 2.0f} only — zero
 * {@code 1.15f}, {@code 0.82f}, {@code widthScale}, or {@code 0.96f} fractional scaling, word-wrapping
 * wide strings cleanly instead), {@link TrainHudChrome#drawChamferPlaque} chrome, {@code alpha >= 8}
 * text guard, {@code F6} low-motion slide suppression, and automatic bottom stacking above
 * {@link MeetingHud#resolveBottomPromptTopY(int)} ({@code >= 6px} breathing room).</p>
 */
public class SubtitleHUD {
    public static final SubtitleHUD INSTANCE = new SubtitleHUD();

    private static final int DEFAULT_FADE_IN_TICKS = 12;
    private static final int DEFAULT_FADE_OUT_TICKS = 18;
    private static final int TYPEWRITER_SPEED = 2;
    private static final Component TYPEWRITER_CURSOR = Component.literal("|");
    private static final int MIN_TEXT_ALPHA = 8;

    private static final int CENTER_PADDING_X = 18;
    private static final int CENTER_PADDING_Y = 9;
    private static final int COMPACT_PADDING_X = 12;
    private static final int COMPACT_PADDING_Y = 5;
    private static final int TOP_MODE_MIN_Y = 48;
    public static final int DEFAULT_BOTTOM_CLEARANCE = 52;
    public static final int MEETING_PROMPT_GAP = 8;

    private final Deque<SubtitleEntry> queue = new ArrayDeque<>();
    private SubtitleEntry current;
    private int tick;
    private int visibleChars;

    private SubtitleHUD() {
    }

    /**
     * Pure layout calculator returning the maximum allowed bottom Y of a {@code POS_BOTTOM} subtitle plaque.
     * Anchors at {@code meetingPromptTopY - 8} ({@code <= meetingPromptTopY - 6}) whenever {@link MeetingHud}
     * displays its bottom speaking prompt, and at {@code screenHeight - 52} otherwise.
     */
    public static int computeBottomPlaqueMaxBottomY(int screenHeight, int meetingPromptTopY) {
        if (meetingPromptTopY > 0) {
            return Math.max(40, meetingPromptTopY - MEETING_PROMPT_GAP);
        }
        return Math.max(40, screenHeight - DEFAULT_BOTTOM_CLEARANCE);
    }

    public void enqueue(SubtitleEntry entry) {
        queue.addLast(entry);
    }

    public void enqueueFromPacket(Component mainText, Component subText, int durationTicks,
                                  int color, boolean typewriter, int screenPosition) {
        enqueue(new SubtitleEntry(mainText, subText, durationTicks, DEFAULT_FADE_IN_TICKS,
                DEFAULT_FADE_OUT_TICKS, color, typewriter, screenPosition, true));
    }

    public void enqueueFromPacket(Component mainText, Component subText, int durationTicks,
                                  int color, boolean typewriter, int screenPosition, boolean showBackground) {
        enqueue(new SubtitleEntry(mainText, subText, durationTicks, DEFAULT_FADE_IN_TICKS,
                DEFAULT_FADE_OUT_TICKS, color, typewriter, screenPosition, showBackground));
    }

    public void clear() {
        queue.clear();
        current = null;
        tick = 0;
        visibleChars = 0;
    }

    public void tick() {
        if (current == null) {
            advance();
            return;
        }
        tick++;
        if (current.typewriter && current.mainText != null) {
            String fullText = current.mainText.getString();
            if (visibleChars < fullText.length()) {
                if (SleeperModalChrome.isLowMotion()) {
                    visibleChars = fullText.length();
                } else if (tick % TYPEWRITER_SPEED == 0) {
                    visibleChars++;
                }
            }
        }
        if (tick >= current.totalTicks()) {
            advance();
        }
    }

    private void advance() {
        current = queue.pollFirst();
        tick = 0;
        visibleChars = current != null && current.typewriter && SleeperModalChrome.isLowMotion()
                && current.mainText != null
                ? current.mainText.getString().length()
                : 0;
    }

    public void render(GuiGraphics guiGraphics, float partialTicks) {
        if (current == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null) {
            return;
        }
        Font font = mc.font;
        int screenWidth = mc.getWindow().getGuiScaledWidth();
        int screenHeight = mc.getWindow().getGuiScaledHeight();

        boolean isTopMode = current.screenPosition == SubtitleEntry.POS_TOP;
        boolean isBottomMode = current.screenPosition == SubtitleEntry.POS_BOTTOM;
        boolean isCompact = isTopMode || isBottomMode;
        boolean lowMotion = SleeperModalChrome.isLowMotion();

        int totalTicks = current.totalTicks();
        float age = Math.min(tick + Mth.clamp(partialTicks, 0.0f, 1.0f), totalTicks);
        float intro = SleeperModalChrome.isMotionDisabled() ? 1.0f : easeOutCubic(Mth.clamp(age / current.fadeInTicks, 0.0f, 1.0f));
        float exitProgress = Mth.clamp(
                (age - current.fadeInTicks - current.durationTicks) / current.fadeOutTicks, 0.0f, 1.0f);
        float outro = SleeperModalChrome.isMotionDisabled() && exitProgress < 0.99f ? 1.0f : (1.0f - easeInOutCubic(exitProgress));
        float alpha = intro * outro;
        if (alpha * 255.0f < MIN_TEXT_ALPHA) {
            return;
        }

        Component mainMeasureText = current.mainText != null ? current.mainText : Component.empty();
        Component mainDisplayText = getMainDisplayText();
        Component subDisplayText = current.subText;
        boolean hasMainBox = !mainMeasureText.getString().isEmpty();
        boolean hasSub = subDisplayText != null && !subDisplayText.getString().isEmpty();
        if (!hasMainBox && !hasSub) {
            return;
        }
        boolean hasMain = !mainDisplayText.getString().isEmpty();
        boolean showCursor = !lowMotion
                && current.typewriter
                && visibleChars < mainMeasureText.getString().length()
                && (tick / 6) % 2 == 0;

        int maxContentWidth = Math.max(80, screenWidth - (isCompact ? 40 : 64));

        // Strictly integer scale: 2 for center headline when it fits on one line, else 1 with clean word-wrap
        int mainIntScale = (!isCompact && hasMainBox && font.width(mainMeasureText) * 2 <= maxContentWidth) ? 2 : 1;
        List<FormattedCharSequence> wrappedMeasureMain = (hasMainBox && mainIntScale == 1)
                ? font.split(mainMeasureText, maxContentWidth)
                : Collections.emptyList();
        List<FormattedCharSequence> wrappedDisplayMain = (hasMain && mainIntScale == 1)
                ? font.split(mainDisplayText, maxContentWidth)
                : Collections.emptyList();
        List<FormattedCharSequence> wrappedSub = hasSub
                ? font.split(subDisplayText, maxContentWidth)
                : Collections.emptyList();

        int mainBlockW = 0;
        int mainBlockH = 0;
        if (hasMainBox) {
            if (mainIntScale == 2) {
                mainBlockW = font.width(mainMeasureText) * 2;
                mainBlockH = font.lineHeight * 2;
            } else {
                for (FormattedCharSequence line : wrappedMeasureMain) {
                    mainBlockW = Math.max(mainBlockW, font.width(line));
                }
                int count = Math.max(1, wrappedMeasureMain.size());
                mainBlockH = count * font.lineHeight + (count - 1) * 2;
            }
        }

        int subBlockW = 0;
        int subBlockH = 0;
        if (hasSub && !wrappedSub.isEmpty()) {
            for (FormattedCharSequence line : wrappedSub) {
                subBlockW = Math.max(subBlockW, font.width(line));
            }
            subBlockH = wrappedSub.size() * font.lineHeight + (wrappedSub.size() - 1) * 2;
        }

        int gap = (hasMainBox && hasSub) ? (isCompact ? 3 : 6) : 0;
        int totalTextH = mainBlockH + gap + subBlockH;
        int maxTextW = Math.max(mainBlockW, subBlockW);

        int padX = isCompact ? COMPACT_PADDING_X : CENTER_PADDING_X;
        int padY = isCompact ? COMPACT_PADDING_Y : CENTER_PADDING_Y;
        int bgW = Math.min(screenWidth - 12, Math.max(40, maxTextW + padX * 2));
        int bgH = Math.max(18, totalTextH + padY * 2);

        int centerX = screenWidth / 2;
        int bottomMaxPlaqueY = isBottomMode
                ? computeBottomPlaqueMaxBottomY(screenHeight, MeetingHud.resolveBottomPromptTopY(screenHeight))
                : screenHeight;
        int baseTextY;
        if (isTopMode) {
            baseTextY = Math.max(TOP_MODE_MIN_Y, TrainHudChrome.resolveStatusBarStartY(mc) + 6);
        } else if (isBottomMode) {
            baseTextY = Math.max(24, (bottomMaxPlaqueY - bgH) + padY);
        } else {
            baseTextY = Math.max(24, Math.round(screenHeight * 0.43f - totalTextH * 0.5f));
        }

        int slidePx = 0;
        if (!lowMotion) {
            float slideIn = isTopMode ? -8.0f : (isBottomMode ? -6.0f : 6.0f);
            float slideOut = isTopMode ? -4.0f : (isBottomMode ? -4.0f : -4.0f);
            slidePx = Math.round((1.0f - intro) * slideIn + (1.0f - outro) * slideOut);
        }

        int textTopY = baseTextY + slidePx;
        int bgX = centerX - bgW / 2;
        int bgY = textTopY - padY;
        if (isBottomMode && bgY + bgH > bottomMaxPlaqueY) {
            bgY = bottomMaxPlaqueY - bgH;
            textTopY = bgY + padY;
        }

        int baseTextColor = normalizeColor(current.color != 0 ? current.color : TrainHudChrome.TEXT_PRIMARY);
        int mainColor = applyAlpha(baseTextColor, alpha);
        int subColor = current.color != 0
                ? applyAlpha(mixColor(baseTextColor, TrainHudChrome.TEXT_SECONDARY, 0.45f), alpha * 0.90f)
                : applyAlpha(TrainHudChrome.TEXT_SECONDARY, alpha * 0.92f);

        if (current.showBackground) {
            drawNocturnalSubtitlePlaque(guiGraphics, bgX, bgY, bgW, bgH, alpha, baseTextColor, isCompact);
        }

        if ((hasMain || showCursor) && textVisible(mainColor)) {
            if (mainIntScale == 2) {
                int typedW = hasMain ? font.width(mainDisplayText) : 0;
                int drawX = centerX - typedW;
                guiGraphics.pose().pushPose();
                guiGraphics.pose().translate(drawX, textTopY, 0.0f);
                guiGraphics.pose().scale(2.0f, 2.0f, 1.0f);
                if (hasMain) {
                    TrainHudChrome.drawSafeString(guiGraphics, font, mainDisplayText, 0, 0, mainColor, true);
                }
                if (showCursor) {
                    TrainHudChrome.drawSafeString(guiGraphics, font, TYPEWRITER_CURSOR, typedW + 1, 0, mainColor, true);
                }
                guiGraphics.pose().popPose();
            } else {
                int lineY = textTopY;
                if (wrappedDisplayMain.isEmpty() && showCursor) {
                    TrainHudChrome.drawSafeString(guiGraphics, font, TYPEWRITER_CURSOR, centerX - 1, lineY, mainColor, true);
                }
                for (int i = 0; i < wrappedDisplayMain.size(); i++) {
                    FormattedCharSequence seq = wrappedDisplayMain.get(i);
                    int lw = font.width(seq);
                    int lx = centerX - lw / 2;
                    guiGraphics.drawString(font, seq, lx, lineY, mainColor, true);
                    if (showCursor && i == wrappedDisplayMain.size() - 1) {
                        TrainHudChrome.drawSafeString(
                                guiGraphics, font, TYPEWRITER_CURSOR, lx + lw + 1, lineY, mainColor, true);
                    }
                    lineY += font.lineHeight + 2;
                }
            }
        }

        if (hasSub && textVisible(subColor)) {
            int subY = textTopY + mainBlockH + gap;
            for (FormattedCharSequence seq : wrappedSub) {
                int lw = font.width(seq);
                guiGraphics.drawString(font, seq, centerX - lw / 2, subY, subColor, true);
                subY += font.lineHeight + 2;
            }
        }
    }

    private void drawNocturnalSubtitlePlaque(
            GuiGraphics g, int x, int y, int w, int h, float alpha, int baseAccent, boolean compact) {
        int topBg = TrainHudChrome.withAlpha(
                compact ? TrainHudChrome.activeSurfaceSubTop() : TrainHudChrome.activeSurfaceTop(), alpha);
        int botBg = TrainHudChrome.withAlpha(
                compact ? TrainHudChrome.activeSurfaceSubBottom() : TrainHudChrome.activeSurfaceBottom(), alpha);
        int border = TrainHudChrome.withAlpha(TrainHudChrome.activeBrassDim(), alpha * 0.92f);
        int corner = TrainHudChrome.withAlpha(TrainHudChrome.activeBrassHi(), alpha * 0.85f);

        TrainHudChrome.drawChamferPlaque(g, x, y, w, h, topBg, botBg, border, corner);

        if (!compact && w >= 40) {
            int accentLine = applyAlpha(mixColor(baseAccent, TrainHudChrome.activeBrass(), 0.4f), alpha * 0.55f);
            if ((accentLine >>> 24) >= 4) {
                g.fill(x + 12, y + h - 2, x + w - 12, y + h - 1, accentLine);
            }
        }
    }

    private Component getMainDisplayText() {
        if (current.mainText == null) {
            return Component.empty();
        }
        if (!current.typewriter || SleeperModalChrome.isLowMotion()) {
            return current.mainText;
        }
        String full = current.mainText.getString();
        return Component.literal(full.substring(0, Math.min(visibleChars, full.length())));
    }

    private static boolean textVisible(int color) {
        return (color >>> 24) >= MIN_TEXT_ALPHA;
    }

    private static int applyAlpha(int color, float alpha) {
        color = normalizeColor(color);
        int a = Mth.clamp((int) (((color >>> 24) & 0xFF) * alpha), 0, 255);
        return (a << 24) | (color & 0x00FFFFFF);
    }

    private static int normalizeColor(int color) {
        if (color == 0) {
            return TrainHudChrome.TEXT_PRIMARY;
        }
        return (color & 0xFF000000) == 0 ? (color | 0xFF000000) : color;
    }

    private static int mixColor(int a, int b, float t) {
        a = normalizeColor(a);
        b = normalizeColor(b);
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = Mth.clamp((int) Mth.lerp(t, ar, br), 0, 255);
        int g = Mth.clamp((int) Mth.lerp(t, ag, bg), 0, 255);
        int blue = Mth.clamp((int) Mth.lerp(t, ab, bb), 0, 255);
        return 0xFF000000 | (r << 16) | (g << 8) | blue;
    }

    private static float easeOutCubic(float t) {
        float inv = 1.0f - t;
        return 1.0f - inv * inv * inv;
    }

    private static float easeInOutCubic(float t) {
        if (t < 0.5f) {
            return 4.0f * t * t * t;
        }
        float inv = -2.0f * t + 2.0f;
        return 1.0f - (inv * inv * inv) / 2.0f;
    }

    public static class SubtitleEntry {
        public static final int POS_CENTER = 0;
        public static final int POS_TOP = 1;
        public static final int POS_BOTTOM = 2;

        public final Component mainText;
        public final Component subText;
        public final int durationTicks;
        public final int fadeInTicks;
        public final int fadeOutTicks;
        public final int color;
        public final boolean typewriter;
        public final int screenPosition;
        public final boolean showBackground;

        public SubtitleEntry(Component mainText, Component subText, int durationTicks, int fadeInTicks, int fadeOutTicks,
                             int color, boolean typewriter, int screenPosition) {
            this(mainText, subText, durationTicks, DEFAULT_FADE_IN_TICKS, DEFAULT_FADE_OUT_TICKS, color, typewriter, screenPosition, true);
        }

        public SubtitleEntry(Component mainText, Component subText, int durationTicks, int fadeInTicks, int fadeOutTicks,
                             int color, boolean typewriter, int screenPosition, boolean showBackground) {
            this.mainText = mainText;
            this.subText = subText != null ? subText : Component.empty();
            this.durationTicks = Math.max(durationTicks, 20);
            this.fadeInTicks = Math.max(fadeInTicks, 1);
            this.fadeOutTicks = Math.max(fadeOutTicks, 1);
            this.color = color;
            this.typewriter = typewriter;
            this.screenPosition = screenPosition;
            this.showBackground = showBackground;
        }

        public int totalTicks() {
            return fadeInTicks + durationTicks + fadeOutTicks;
        }
    }
}
