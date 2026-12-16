// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.utils.MathProblemsManager;
import org.agmas.noellesroles.utils.MathProblemsManager.MathProblem;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public class MathMinigameScreen extends Screen {
    private static final int REQUIRED_CORRECT = 5;
    private static final int MAX_WRONG = 5;
    private static final int HEADER_H = 24;

    private final Runnable onSuccess;
    private final MathProblemsManager manager = new MathProblemsManager();
    private final MinigameUI.InstrumentSpring entrySpring = new MinigameUI.InstrumentSpring();

    private int correctCount = 0;
    private int wrongCount = 0;
    private boolean failed = false;
    private MathProblem currentProblem;
    private boolean auditSeeded = false;

    public record InstrumentLayout(
            Rect panel,
            Rect closeBtn,
            Rect equationWell,
            int optionBtnW,
            int optionBtnH,
            int optionStartX,
            int optionStartY,
            int optionGapX,
            int optionGapY
    ) {
    }

    public MathMinigameScreen(BlockPos questPos, Runnable onSuccess) {
        super(Component.translatable("screen.math_solver.title"));
        this.onSuccess = onSuccess;
    }

    public static InstrumentLayout solveLayout(int screenW, int screenH) {
        boolean compact = screenH <= 285 || screenW <= 500;
        int panelW = Math.min(compact ? 304 : 324, Math.max(248, screenW - 24));
        int panelH = compact ? 158 : 168;
        int panelX = (screenW - panelW) / 2;
        int panelY = MinigameUI.solveInstrumentTop(screenH, panelH);

        Rect panel = new Rect(panelX, panelY, panelW, panelH);
        Rect closeBtn = new Rect(panelX + panelW - 21, panelY + 4, 16, 16);
        int innerPad = compact ? 14 : 18;
        int wellY = panelY + HEADER_H + (compact ? 24 : 27);
        int wellH = compact ? 28 : 32;
        Rect equationWell = new Rect(panelX + innerPad, wellY, panelW - innerPad * 2, wellH);

        int gapX = 10;
        int gapY = compact ? 6 : 7;
        int btnW = (equationWell.w() - gapX) / 2;
        int btnH = compact ? 20 : 22;
        int btnStartY = equationWell.bottom() + (compact ? 8 : 10);
        return new InstrumentLayout(panel, closeBtn, equationWell, btnW, btnH, equationWell.x(), btnStartY, gapX, gapY);
    }

    public void seedDeterministicAuditProblem(
            String question, List<String> options, int correctIndexZeroBased, int solved, int faults
    ) {
        this.auditSeeded = true;
        this.correctCount = Math.max(0, Math.min(REQUIRED_CORRECT - 1, solved));
        this.wrongCount = Math.max(0, Math.min(MAX_WRONG - 1, faults));
        this.failed = false;
        this.currentProblem = new MathProblem(question, options, correctIndexZeroBased, 2);
        if (this.width > 0 && this.height > 0) {
            rebuildButtons();
        }
    }

    public int correctCountForTest() {
        return correctCount;
    }

    public int wrongCountForTest() {
        return wrongCount;
    }

    @Override
    protected void init() {
        super.init();
        entrySpring.open();
        if (!auditSeeded) {
            correctCount = 0;
            wrongCount = 0;
            failed = false;
            nextProblem();
        } else {
            rebuildButtons();
        }
    }

    private void restart() {
        auditSeeded = false;
        correctCount = 0;
        wrongCount = 0;
        failed = false;
        nextProblem();
    }

    private void nextProblem() {
        if (correctCount >= REQUIRED_CORRECT) {
            onSuccess.run();
            onClose();
            return;
        }
        currentProblem = manager.generateProblem(2);
        rebuildButtons();
    }

    private void rebuildButtons() {
        clearWidgets();
        InstrumentLayout layout = solveLayout(this.width, this.height);
        if (failed) {
            int btnW = Math.min(136, layout.equationWell().w());
            int bx = this.width / 2 - btnW / 2;
            int by = layout.equationWell().bottom() + 4;
            addRenderableWidget(new MinigameUI.BrassButton(
                    bx, by, btnW, layout.optionBtnH(),
                    Component.translatable("screen.math_solver.try_again"),
                    true, null, b -> restart()
            ));
            addRenderableWidget(new MinigameUI.BrassButton(
                    bx, by + layout.optionBtnH() + 6, btnW, layout.optionBtnH(),
                    Component.translatable("screen.math_solver.failed_close"),
                    false, null, b -> onClose()
            ));
            return;
        }
        if (currentProblem == null) {
            return;
        }
        var opts = currentProblem.getOptions();
        for (int i = 0; i < opts.size(); i++) {
            final int idx = i + 1;
            int col = i % 2;
            int row = i / 2;
            int bx = layout.optionStartX() + col * (layout.optionBtnW() + layout.optionGapX());
            int by = layout.optionStartY() + row * (layout.optionBtnH() + layout.optionGapY());
            addRenderableWidget(new MinigameUI.BrassButton(
                    bx, by, layout.optionBtnW(), layout.optionBtnH(),
                    Component.literal(opts.get(i)),
                    false, String.valueOf(idx),
                    b -> onSelect(idx)
            ));
        }
    }

    private void onSelect(int selectionIndex) {
        if (currentProblem == null || failed) {
            return;
        }
        if (currentProblem.getCorrectIndex() + 1 == selectionIndex) {
            correctCount++;
        } else {
            wrongCount++;
            if (wrongCount >= MAX_WRONG) {
                failed = true;
                rebuildButtons();
                return;
            }
        }
        auditSeeded = false;
        nextProblem();
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // Strict no-op to prevent 1.21 double-blur; nocturnal IGN veil is rendered in render().
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        entrySpring.update();
        MinigameUI.dim(g, this.width, this.height, entrySpring.alpha());

        InstrumentLayout layout = solveLayout(this.width, this.height);
        Rect p = layout.panel();
        int dy = entrySpring.yOffsetPx();

        g.pose().pushPose();
        if (dy != 0) {
            g.pose().translate(0.0f, (float) dy, 0.0f);
        }

        MinigameUI.panel(g, p.x(), p.y(), p.right(), p.bottom(), HEADER_H);
        MinigameUI.drawHeaderTitle(g, this.font, this.title, p.x(), p.y(), p.w(), HEADER_H);
        MinigameUI.drawCloseMicroButton(
                g, layout.closeBtn().x(), layout.closeBtn().y(), layout.closeBtn().w(), mouseX, mouseY - dy
        );

        int statusY = p.y() + HEADER_H + 8;
        if (failed) {
            String failStr = TrainHudChrome.cleanPlainText(Component.translatable("screen.math_solver.failed"));
            NocturnalUiMotion.drawSafeString(
                    g, this.font, failStr,
                    p.x() + (p.w() - this.font.width(failStr)) / 2,
                    layout.equationWell().y() + 6,
                    MinigameUI.RED, true
            );
        } else {
            Rect well = layout.equationWell();
            String okText = TrainHudChrome.cleanPlainText(
                    Component.translatable("screen.starrailexpress.math_progress", correctCount, REQUIRED_CORRECT));
            String errText = TrainHudChrome.cleanPlainText(
                    Component.translatable("screen.starrailexpress.math_wrong", wrongCount, MAX_WRONG));
            int okW = this.font.width(okText);
            int errW = this.font.width(errText);
            NocturnalUiMotion.drawSafeString(g, this.font, okText, well.x(), statusY, MinigameUI.GREEN, true);
            NocturnalUiMotion.drawSafeString(
                    g, this.font, errText,
                    well.right() - errW, statusY,
                    wrongCount > 0 ? MinigameUI.RED : MinigameUI.MUTED, true
            );

            // Centered 5-stage brass & emerald progress pips between status labels
            int freeStart = well.x() + okW + 10;
            int freeEnd = well.right() - errW - 10;
            int pipSpan = (REQUIRED_CORRECT - 1) * 12;
            if (freeEnd - freeStart >= pipSpan + 8) {
                float pipCy = statusY + 4.0f;
                float startCx = (freeStart + freeEnd - pipSpan) * 0.5f;
                VectorBatch pips = VectorBatch.begin(g);
                pips.rect(startCx, pipCy - 0.5f, startCx + pipSpan, pipCy + 0.5f, 0x558A6A35);
                for (int i = 0; i < REQUIRED_CORRECT; i++) {
                    float cx = startCx + i * 12.0f;
                    boolean done = i < correctCount;
                    boolean active = i == correctCount;
                    pips.diamond(cx, pipCy, 3.6f, 3.6f, MinigameUI.BRASS_DARK);
                    pips.diamond(cx, pipCy, 2.5f, 2.5f,
                            done ? MinigameUI.GREEN : (active ? MinigameUI.BRASS_HI : 0xFF28344F));
                }
                pips.end();
            }

            MinigameUI.drawWell(g, well.x(), well.y(), well.w(), well.h());
            if (currentProblem != null) {
                String q = SleeperModalChrome.truncatePlain(this.font, currentProblem.getQuestion(), well.w() - 16);
                NocturnalUiMotion.drawSafeString(
                        g, this.font, q,
                        well.x() + (well.w() - this.font.width(q)) / 2,
                        well.y() + (well.h() - 8) / 2,
                        MinigameUI.YELLOW, true
                );
            }
        }

        super.render(g, mouseX, mouseY - dy, partialTick);
        g.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        InstrumentLayout layout = solveLayout(this.width, this.height);
        if (button == 0 && layout.closeBtn().contains(mouseX, mouseY)) {
            onClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (failed) {
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        return switch (keyCode) {
            case GLFW.GLFW_KEY_1 -> { onSelect(1); yield true; }
            case GLFW.GLFW_KEY_2 -> { onSelect(2); yield true; }
            case GLFW.GLFW_KEY_3 -> { onSelect(3); yield true; }
            case GLFW.GLFW_KEY_4 -> { onSelect(4); yield true; }
            default -> super.keyPressed(keyCode, scanCode, modifiers);
        };
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
