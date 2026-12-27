// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.client.chat;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.Spring1D;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.gui.screen.MinigameUI;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * 「星夜车厢迎宾剧场对白匣 (Star-Night Parlour Theater Dialogue Casket)」
 *
 * <p>移除旧版赛博蓝高光线与无框黑块，统一为底部锚定的午夜摩洛哥深蓝皮革与双层古董拉丝黄铜对白铭牌：
 * 抬升式黄铜发言人铭牌、{@code 1.0f} 锐利台词排版、左侧带悬停黄铜箭标的切角选项按钮、以及感知 {@code F6}
 * 低动效模式的 {@link Spring1D} 底部滑入与退场编排，严守底部快捷栏安全区。</p>
 */
@Environment(EnvType.CLIENT)
public class ChatDialogueScreen extends Screen {
    private static final int CHOICE_ROW_H = 18;
    private static final int CHOICE_GAP_Y = 4;
    private static final int TEXT_PAD_X = 16;
    private static final int LINE_H = 12;
    private static final long CHAR_INTERVAL_MS = 28;
    private static final long SLIDE_OUT_DURATION_MS = 160;

    private final ChatDialogueData dialogue;
    private final int focusEntityId;
    private final List<ChatDialogueData.DialogueLine> lines;
    private final Spring1D slideSpring = new Spring1D(0.0f);

    private int currentLine = 0;
    private long lineStartTime;
    private long lastFrameMs = -1L;
    private boolean closingAnim = false;
    private long closeStartTime;
    private int selectedChoiceIndex = 0;
    private boolean instantRevealOverride = false;
    private final List<ChoiceBounds> renderedChoiceBounds = new ArrayList<>();

    private float origYaw, origPitch;
    private boolean cameraRestored = false;
    private float cameraProgress = 0.0F;

    public record TheaterDialogueLayout(
            Rect panel,
            Rect nameplate,
            Rect dialogueWell,
            int textStartX,
            int textStartY,
            int choiceStartY,
            int choiceRowH,
            int choiceGapY
    ) {
    }

    private record ChoiceBounds(int index, int x1, int y1, int x2, int y2) {
        private boolean contains(double mouseX, double mouseY) {
            return mouseX >= x1 && mouseX <= x2 && mouseY >= y1 && mouseY <= y2;
        }
    }

    public ChatDialogueScreen(ChatDialogueData dialogue, int focusEntityId) {
        super(Component.literal(dialogue != null && dialogue.title != null ? dialogue.title : ""));
        this.dialogue = dialogue != null ? dialogue : new ChatDialogueData();
        this.dialogue.normalize();
        this.focusEntityId = focusEntityId;
        this.lines = this.dialogue.lines;
    }

    /**
     * Deterministic audit helper revealing the full current narrative line & brass dialogue choices immediately.
     */
    public void revealCurrentLineImmediatelyForAudit() {
        this.instantRevealOverride = true;
        this.slideSpring.snap(1.0f);
        this.lineStartTime = 0L;
    }

    public static TheaterDialogueLayout solveDialogueLayout(
            int screenW, int screenH, int wrappedLineCount, int choiceCount
    ) {
        boolean compact = screenH <= 285 || screenW <= 500;
        int sideMargin = compact ? 16 : Math.max(28, (int) (screenW * 0.08f));
        int panelW = Math.min(520, Math.max(260, screenW - sideMargin * 2));
        int panelX = (screenW - panelW) / 2;

        int safeLines = Math.max(1, Math.min(4, wrappedLineCount));
        int wellH = safeLines * LINE_H + 12;
        int choicesBlockH = choiceCount > 0
                ? (choiceCount * CHOICE_ROW_H + (choiceCount - 1) * CHOICE_GAP_Y + 8)
                : 0;
        int footerHintH = 14;
        int topHeaderPad = 18;
        int panelH = topHeaderPad + wellH + choicesBlockH + footerHintH + 8;

        int hotbarSafeBottom = screenH - (compact ? 26 : 30);
        int panelY = Math.max(16, hotbarSafeBottom - panelH);

        Rect panel = new Rect(panelX, panelY, panelW, panelH);
        Rect nameplate = new Rect(panelX + 14, panelY - 9, Math.min(200, panelW - 88), 18);
        Rect dialogueWell = new Rect(panelX + 10, panelY + topHeaderPad, panelW - 20, wellH);
        int choiceStartY = dialogueWell.bottom() + 5;

        return new TheaterDialogueLayout(
                panel, nameplate, dialogueWell,
                dialogueWell.x() + 8, dialogueWell.y() + 6,
                choiceStartY, CHOICE_ROW_H, CHOICE_GAP_Y
        );
    }

    @Override
    protected void init() {
        long now = Util.getMillis();
        this.lastFrameMs = now;
        boolean lowMotion = SleeperModalChrome.isMotionDisabled() || instantRevealOverride;
        if (lowMotion) {
            this.slideSpring.snap(1.0f);
            this.lineStartTime = instantRevealOverride ? 0L : now;
        } else {
            this.slideSpring.snap(0.0f);
            this.lineStartTime = now + 120L;
        }
        if (this.minecraft != null && this.minecraft.player != null) {
            this.origYaw = this.minecraft.player.getYRot();
            this.origPitch = this.minecraft.player.getXRot();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void tick() {
        if (this.minecraft == null || this.minecraft.player == null) {
            return;
        }
        if (closingAnim) {
            cameraProgress = Math.max(cameraProgress - 0.08F, 0.0F);
            applyCameraFocus();
            long limit = SleeperModalChrome.isMotionDisabled() ? 0L : SLIDE_OUT_DURATION_MS;
            if (Util.getMillis() - closeStartTime >= limit) {
                restoreCamera();
                this.minecraft.setScreen(null);
            }
            return;
        }
        if (focusEntityId >= 0 && !SleeperModalChrome.isLowMotion()) {
            cameraProgress = Math.min(cameraProgress + 0.04F, 1.0F);
            applyCameraFocus();
        }
    }

    private void applyCameraFocus() {
        if (this.minecraft == null || this.minecraft.player == null || focusEntityId < 0) {
            return;
        }
        Entity target = this.minecraft.level != null ? this.minecraft.level.getEntity(focusEntityId) : null;
        if (target == null) {
            return;
        }
        double dx = target.getX() - this.minecraft.player.getX();
        double dy = target.getEyeY() - this.minecraft.player.getEyeY();
        double dz = target.getZ() - this.minecraft.player.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        float targetYaw = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
        float targetPitch = (float) -(Mth.atan2(dy, dist) * (180.0 / Math.PI));
        float eased = easeInOutCubic(cameraProgress);
        float yaw = lerpAngle(eased, origYaw, targetYaw);
        float pitch = Mth.lerp(eased, origPitch, targetPitch);
        this.minecraft.player.setYRot(yaw);
        this.minecraft.player.setXRot(pitch);
        this.minecraft.player.yRotO = yaw;
        this.minecraft.player.xRotO = pitch;
    }

    private void restoreCamera() {
        if (cameraRestored || this.minecraft == null || this.minecraft.player == null) {
            return;
        }
        cameraRestored = true;
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // Strict no-op to avoid 1.21 Gaussian blur over live 3D theater dialogue scene.
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long now = Util.getMillis();
        float dt = lastFrameMs < 0L ? 0.016f : Mth.clamp((now - lastFrameMs) / 1000.0f, 0.0f, 0.1f);
        lastFrameMs = now;

        boolean lowMotion = SleeperModalChrome.isLowMotion();
        float slideProgress;
        if (closingAnim) {
            if (SleeperModalChrome.isMotionDisabled()) {
                slideProgress = 0.0f;
            } else {
                float t = Mth.clamp((now - closeStartTime) / (float) SLIDE_OUT_DURATION_MS, 0.0f, 1.0f);
                slideProgress = lowMotion ? 1.0f - t : 1.0f - (t * t * t);
            }
        } else if (!instantRevealOverride && SleeperModalChrome.useLightTransitions()) {
            slideProgress = Mth.clamp(slideSpring.pos() + dt / 0.16f, 0.0f, 1.0f);
            slideSpring.snap(slideProgress);
        } else {
            slideProgress = instantRevealOverride
                    ? 1.0f
                    : slideSpring.step(1.0f, dt, 25.0f, 0.88f, lowMotion);
        }

        renderedChoiceBounds.clear();
        ChatDialogueData.DialogueLine line = getCurrentLineData();

        int prelimPanelW = Math.min(520, Math.max(260, this.width - (this.height <= 285 ? 32 : Math.max(56, (int) (this.width * 0.16f)))));
        int textMaxW = Math.max(120, prelimPanelW - 36);

        String displayText = "";
        List<FormattedCharSequence> wrapped = List.of();
        boolean finished = false;
        int choiceCount = 0;
        if (line != null) {
            displayText = getDisplayText(line, now);
            wrapped = this.font.split(Component.literal(displayText), textMaxW);
            List<FormattedCharSequence> fullWrapped = this.font.split(Component.literal(line.text), textMaxW);
            finished = isLineFinished(line, now);
            if (finished && line.hasChoices()) {
                choiceCount = line.choices.size();
            }
            TheaterDialogueLayout layout = solveDialogueLayout(this.width, this.height, fullWrapped.size(), choiceCount);
            renderTheaterPlaque(g, mouseX, mouseY, now, slideProgress, line, wrapped, finished, layout);
        }
    }

    private void renderTheaterPlaque(
            GuiGraphics g,
            int mouseX,
            int mouseY,
            long now,
            float slideProgress,
            ChatDialogueData.DialogueLine line,
            List<FormattedCharSequence> wrapped,
            boolean finished,
            TheaterDialogueLayout layout
    ) {
        if (slideProgress <= 0.04f) {
            return;
        }
        Rect p = layout.panel();
        int slideOffsetY = (SleeperModalChrome.isLowMotion() || instantRevealOverride)
                ? 0
                : Math.round((1.0f - Mth.clamp(slideProgress, 0.0f, 1.15f)) * 24.0f);

        // Gentle bottom vignette without blurring 3D carriage scene
        int veilA = Math.round(64 * Mth.clamp(slideProgress, 0.0f, 1.0f));
        g.fillGradient(0, this.height / 2, this.width, this.height, 0x00000000, (veilA << 24) | 0x050811);

        g.pose().pushPose();
        if (slideOffsetY != 0) {
            g.pose().translate(0.0f, (float) slideOffsetY, 0.0f);
        }
        NocturnalUiMotion.pushUiAlpha(Mth.clamp(slideProgress, 0.0f, 1.0f));
        try {
            // 1) Main Midnight-Morocco & Dual Antique Brass dialogue plaque
            MinigameUI.panel(g, p.x(), p.y(), p.right(), p.bottom(), 0, false);

            // 2) Raised chamfered brass speaker nameplate badge
            String speakerText = (line.speaker != null && !line.speaker.isBlank())
                    ? line.speaker
                    : (dialogue.title != null && !dialogue.title.isBlank() ? dialogue.title : "列车广播");
            int rawSpeakerRgb = line.parseColor();
            int speakerAccent = (rawSpeakerRgb == 0xFFFFFF)
                    ? SleeperModalChrome.BRASS_HI
                    : (0xFF000000 | NocturnalUiMotion.liftColorHsl(rawSpeakerRgb, 0.62f, 0.22f, 0.60f));

            int npW = Math.min(p.w() - 92, Math.max(76, this.font.width(speakerText) + 26));
            Rect np = new Rect(p.x() + 14, p.y() - 8, npW, 17);
            VectorBatch geo = VectorBatch.begin(g);
            geo.fillChamferGradientOctagon(np.x(), np.y(), np.w(), np.h(), 3.0f, 0xFA172542, 0xFC0B1222);
            geo.strokeChamferOctagonRing(np.x(), np.y(), np.w(), np.h(), 3.0f, 1.0f,
                    SleeperModalChrome.BRASS_HI, SleeperModalChrome.BRASS, SleeperModalChrome.BRASS_DARK);
            geo.end();
            TrainHudChrome.drawMicroDiamond(g, np.x() + 8, np.y() + np.h() / 2, speakerAccent);
            String fitSpeaker = SleeperModalChrome.truncatePlain(this.font, speakerText, np.w() - 18);
            NocturnalUiMotion.drawSafeString(g, this.font, fitSpeaker, np.x() + 14, np.y() + (np.h() - 8) / 2, speakerAccent, true);

            // Top-right scene title + line counter
            String progress = (currentLine + 1) + " / " + Math.max(1, lines.size());
            String topRight = (dialogue.title != null && !dialogue.title.isBlank() && !dialogue.title.equals(speakerText))
                    ? (dialogue.title + " · " + progress)
                    : progress;
            String fitMeta = SleeperModalChrome.truncatePlain(this.font, topRight, p.w() - npW - 36);
            NocturnalUiMotion.drawSafeString(
                    g, this.font, fitMeta,
                    p.right() - 14 - this.font.width(fitMeta), p.y() + 5,
                    SleeperModalChrome.TEXT_MUTED, false
            );

            // 3) Recessed velvet dialogue well & crisp 1.0f text
            Rect well = layout.dialogueWell();
            MinigameUI.drawWell(g, well.x(), well.y(), well.w(), well.h());
            int lineY = layout.textStartY();
            for (FormattedCharSequence wline : wrapped) {
                g.drawString(this.font, wline, layout.textStartX(), lineY,
                        NocturnalUiMotion.modulateArgb(SleeperModalChrome.TEXT_CHAMPAGNE), true);
                lineY += LINE_H;
            }

            // Warm tungsten brass nib cursor while typing
            int charCount = getCurrentCharCount(line, now);
            if (!finished && charCount > 0 && !wrapped.isEmpty()) {
                boolean cursorVisible = SleeperModalChrome.isLowMotion() || ((now / 360) % 2 == 0);
                if (cursorVisible) {
                    int lastLineW = this.font.width(wrapped.get(wrapped.size() - 1));
                    int cursorX = layout.textStartX() + lastLineW + 3;
                    int cursorY = layout.textStartY() + (wrapped.size() - 1) * LINE_H;
                    g.fill(cursorX, cursorY, cursorX + 2, cursorY + 9,
                            NocturnalUiMotion.modulateArgb(SleeperModalChrome.BRASS_HI));
                }
            }

            // 4) Chamfered brass dialogue choice buttons with left hover chevron
            if (finished && line.hasChoices()) {
                for (int i = 0; i < line.choices.size(); i++) {
                    ChatDialogueData.DialogueChoice choice = line.choices.get(i);
                    int cy = layout.choiceStartY() + i * (layout.choiceRowH() + layout.choiceGapY());
                    ChoiceBounds bounds = new ChoiceBounds(i, well.x(), cy, well.right(), cy + layout.choiceRowH());
                    renderedChoiceBounds.add(bounds);

                    boolean hovered = bounds.contains(mouseX, mouseY - slideOffsetY);
                    boolean selected = (i == selectedChoiceIndex) || hovered;
                    drawTheaterChoiceButton(g, bounds, i + 1, choice.text, selected, hovered);
                }
                String chHint = TrainHudChrome.cleanPlainText(Component.translatable("screen.sre.dialogue.choice_hint"));
                NocturnalUiMotion.drawSafeString(
                        g, this.font, chHint,
                        p.right() - 14 - this.font.width(chHint), p.bottom() - 14,
                        SleeperModalChrome.TEXT_MUTED, false
                );
            } else if (finished && !closingAnim) {
                boolean isLast = currentLine >= lines.size() - 1;
                String key = isLast ? "screen.sre.dialogue.end_hint" : "screen.sre.dialogue.continue_hint";
                String hint = TrainHudChrome.cleanPlainText(Component.translatable(key));
                float pulse = 0.72f + 0.28f * MinigameUI.pulse(now / 50.0f, 0.25f);
                int hintCol = MinigameUI.withAlpha(SleeperModalChrome.BRASS_HI, pulse);
                NocturnalUiMotion.drawSafeString(
                        g, this.font, hint,
                        p.right() - 14 - this.font.width(hint), p.bottom() - 14,
                        hintCol, false
                );
            }
        } finally {
            g.flush();
            NocturnalUiMotion.popUiAlpha();
            g.pose().popPose();
        }
    }

    private void drawTheaterChoiceButton(
            GuiGraphics g, ChoiceBounds b, int number, String choiceText, boolean selected, boolean hovered
    ) {
        int w = b.x2() - b.x1();
        int h = b.y2() - b.y1();
        int top = selected ? 0xEE223661 : 0xCC10192E;
        int bot = selected ? 0xF4142240 : 0xDC090F1D;
        int bdr = selected ? SleeperModalChrome.BRASS_HI : 0x778A6A35;

        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(b.x1(), b.y1(), w, h, 2.5f, top, bot);
        geo.leftSpine(b.x1() + 0.85f, b.y1() + 0.85f, 2.8f, h - 1.7f, 1.5f,
                selected ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.BRASS_DIM,
                SleeperModalChrome.BRASS_DARK);
        geo.strokeChamferOctagonRing(b.x1(), b.y1(), w, h, 2.5f, selected ? 1.0f : 0.8f,
                bdr, selected ? SleeperModalChrome.BRASS : bdr, SleeperModalChrome.BRASS_DARK);
        geo.end();

        String chevron = selected ? "\u25B8 " : "  ";
        String prefix = chevron + "[" + number + "] ";
        int prefixW = this.font.width(prefix);
        NocturnalUiMotion.drawSafeString(
                g, this.font, prefix,
                b.x1() + 7, b.y1() + (h - 8) / 2,
                selected ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.BRASS,
                selected
        );
        String body = SleeperModalChrome.truncatePlain(this.font, choiceText, Math.max(40, w - prefixW - 16));
        NocturnalUiMotion.drawSafeString(
                g, this.font, body,
                b.x1() + 7 + prefixW, b.y1() + (h - 8) / 2,
                hovered || selected ? 0xFFFFF8E8 : SleeperModalChrome.TEXT_CHAMPAGNE,
                selected
        );
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (closingAnim) {
            return true;
        }
        if (isSelectingChoice()) {
            if (keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_W) {
                moveChoiceSelection(-1);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_S) {
                moveChoiceSelection(1);
                return true;
            }
            int directChoice = mapNumberKeyToChoice(keyCode);
            if (directChoice >= 0) {
                selectedChoiceIndex = directChoice;
                advanceDialogue();
                return true;
            }
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            advanceDialogue();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            startClosing();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (closingAnim) {
            return true;
        }
        if (button == 0) {
            if (isSelectingChoice()) {
                for (ChoiceBounds bounds : renderedChoiceBounds) {
                    if (bounds.contains(mouseX, mouseY)) {
                        selectedChoiceIndex = bounds.index();
                        advanceDialogue();
                        return true;
                    }
                }
            }
            advanceDialogue();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void advanceDialogue() {
        long now = Util.getMillis();
        ChatDialogueData.DialogueLine line = getCurrentLineData();
        if (line == null) {
            startClosing();
            return;
        }
        int charCount = getCurrentCharCount(line, now);
        if (charCount < line.text.length()) {
            lineStartTime = now - (long) line.text.length() * CHAR_INTERVAL_MS - 1;
            return;
        }
        if (line.hasChoices()) {
            confirmChoiceSelection(now, line);
            return;
        }
        if (!line.runsOnServer()) {
            runClientCommand(line.command);
        }
        try {
            if (this.minecraft != null && this.minecraft.getConnection() != null) {
                ClientPlayNetworking.send(ChatDialogueAdvancePayload.advance(dialogue.id, currentLine));
            }
        } catch (Throwable ignored) {
        }
        currentLine++;
        if (currentLine >= lines.size()) {
            startClosing();
        } else {
            lineStartTime = SleeperModalChrome.isLowMotion() ? 0L : now;
            selectedChoiceIndex = 0;
        }
    }

    private void confirmChoiceSelection(long now, ChatDialogueData.DialogueLine line) {
        if (selectedChoiceIndex < 0 || selectedChoiceIndex >= line.choices.size()) {
            selectedChoiceIndex = 0;
        }
        ChatDialogueData.DialogueChoice choice = line.choices.get(selectedChoiceIndex);
        if (!choice.runsOnServer()) {
            runClientCommand(choice.command);
        }
        try {
            if (this.minecraft != null && this.minecraft.getConnection() != null) {
                ClientPlayNetworking.send(ChatDialogueAdvancePayload.select(
                        dialogue.id, currentLine, selectedChoiceIndex, focusEntityId));
            }
        } catch (Throwable ignored) {
        }
        renderedChoiceBounds.clear();
        selectedChoiceIndex = 0;
        if (choice.opensDialogue()) {
            startClosing();
            return;
        }
        if (choice.nextLine >= 0 && choice.nextLine < lines.size()) {
            currentLine = choice.nextLine;
            lineStartTime = SleeperModalChrome.isLowMotion() ? 0L : now;
            return;
        }
        startClosing();
    }

    private void startClosing() {
        if (!closingAnim) {
            closingAnim = true;
            closeStartTime = Util.getMillis();
        }
    }

    private void runClientCommand(String command) {
        if (command == null || command.isBlank() || this.minecraft == null || this.minecraft.player == null
                || this.minecraft.player.connection == null) {
            return;
        }
        String normalized = command.trim();
        if (normalized.startsWith("/")) {
            normalized = normalized.substring(1).trim();
        }
        if (normalized.isEmpty()) {
            return;
        }
        this.minecraft.player.connection.sendCommand(normalized);
    }

    private static float easeInOutCubic(float t) {
        return t < 0.5F
                ? 4.0F * t * t * t
                : 1.0F - (float) Math.pow(-2.0 * t + 2.0, 3) / 2.0F;
    }

    private static float lerpAngle(float t, float a, float b) {
        float diff = Mth.wrapDegrees(b - a);
        return a + diff * t;
    }

    private ChatDialogueData.DialogueLine getCurrentLineData() {
        if (currentLine < 0 || currentLine >= lines.size()) {
            return null;
        }
        return lines.get(currentLine);
    }

    private int getCurrentCharCount(ChatDialogueData.DialogueLine line, long now) {
        if (instantRevealOverride || SleeperModalChrome.isLowMotion()) {
            return line.text.length();
        }
        long elapsed = now - lineStartTime;
        if (elapsed < 0) {
            return 0;
        }
        return (int) (elapsed / CHAR_INTERVAL_MS);
    }

    private boolean isLineFinished(ChatDialogueData.DialogueLine line, long now) {
        return getCurrentCharCount(line, now) >= line.text.length();
    }

    private String getDisplayText(ChatDialogueData.DialogueLine line, long now) {
        int charCount = getCurrentCharCount(line, now);
        if (charCount >= line.text.length()) {
            return line.text;
        }
        return line.text.substring(0, Math.min(charCount, line.text.length()));
    }

    private boolean isSelectingChoice() {
        ChatDialogueData.DialogueLine line = getCurrentLineData();
        return line != null && line.hasChoices() && isLineFinished(line, Util.getMillis());
    }

    private void moveChoiceSelection(int delta) {
        ChatDialogueData.DialogueLine line = getCurrentLineData();
        if (line == null || !line.hasChoices()) {
            return;
        }
        int size = line.choices.size();
        if (size == 0) {
            return;
        }
        selectedChoiceIndex = (selectedChoiceIndex + delta + size) % size;
    }

    private int mapNumberKeyToChoice(int keyCode) {
        ChatDialogueData.DialogueLine line = getCurrentLineData();
        if (line == null || !line.hasChoices()) {
            return -1;
        }
        int index = switch (keyCode) {
            case GLFW.GLFW_KEY_1 -> 0;
            case GLFW.GLFW_KEY_2 -> 1;
            case GLFW.GLFW_KEY_3 -> 2;
            case GLFW.GLFW_KEY_4 -> 3;
            case GLFW.GLFW_KEY_5 -> 4;
            case GLFW.GLFW_KEY_6 -> 5;
            case GLFW.GLFW_KEY_7 -> 6;
            case GLFW.GLFW_KEY_8 -> 7;
            case GLFW.GLFW_KEY_9 -> 8;
            default -> -1;
        };
        return index >= 0 && index < line.choices.size() ? index : -1;
    }
}
