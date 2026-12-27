// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import org.agmas.noellesroles.client.MinigameTrace;
import org.agmas.noellesroles.packet.MinigameChallenge.Kind;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.gui.screen.MinigameUI;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.packet.ProblemSetEventC2SPacket;
import org.agmas.noellesroles.utils.MathProblemsManager;
import org.agmas.noellesroles.utils.MathProblemsManager.MathProblem;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

@Environment(EnvType.CLIENT)
public class MathSolverScreen extends Screen {
    private static final int HEADER_H = 24;

    private final List<MathProblem> MathProblems = new ArrayList<>();
    private int totalPages = 5;
    private final MinigameTrace trace;
    private int maxTime = 20 * 20;
    private boolean haveSendPacket = false;
    private int currentIndex = 0;
    private int maxTrial = 0;
    private boolean hasStarted = false;
    private long startTime = 0;
    private boolean failed = false;
    private boolean forced = false;
    private int panelLeft, panelTop, panelW, panelH;

    public MathSolverScreen() {
        this(false, 1);
    }

    public MathSolverScreen(boolean forced, int maxTrial) {
        super(Component.translatable("screen.math_solver.title"));
        this.forced = forced;
        trace = MinigameTrace.take(forced ? Kind.FORCED : Kind.EXAM);
        this.maxTrial = maxTrial;
        this.hasStarted = false;
        this.currentIndex = -1;
        this.startTime = 0;
        this.failed = false;
        this.totalPages = forced ? 5 : 10;
        resetProblems();
    }

    private void computePanelBounds() {
        boolean compact = this.height <= 285 || this.width <= 500;
        this.panelW = Math.min(compact ? 310 : 332, Math.max(252, this.width - 24));
        this.panelH = compact ? 188 : 204;
        this.panelLeft = (this.width - panelW) / 2;
        this.panelTop = MinigameUI.solveInstrumentTop(this.height, panelH);
    }

    public void startMathSolving() {
        trace.start(attempt);
        this.hasStarted = true;
        if (this.minecraft != null && this.minecraft.level != null) {
            this.startTime = this.minecraft.level.getGameTime();
        }
        this.currentIndex = -1;
        nextProblem();
    }

    public void restart() {
        resetProblems();
        this.failed = false;
        this.startMathSolving();
    }

    private int attempt;
    private void resetProblems() {
        this.MathProblems.clear();
        MathProblemsManager manager = new MathProblemsManager(trace.seed() + attempt++);
        int maxT = 0;
        for (int i = 0; i < totalPages; i++) {
            var newP = manager.generateProblem(forced ? 1 : 2);
            switch (newP.getType()) {
                case 1 -> maxT += 4;
                case 2 -> maxT += 8;
                default -> maxT += 2;
            }
            this.MathProblems.add(newP);
        }
        this.maxTime = maxT * 20;
    }

    public void solveFailed_and_sendPacket() {
        maxTrial = 0;
        if (haveSendPacket) {
            return;
        }
        haveSendPacket = true;
        trace.submit();
        ClientPlayNetworking.send(new ProblemSetEventC2SPacket(false, forced));
    }

    public void solveFailed() {
        if (failed) {
            return;
        }
        failed = true;
        this.currentIndex = -2;
        maxTrial--;
        this.initFailed();
    }

    @Override
    public void tick() {
        if (this.currentIndex >= 0 && this.hasStarted && !this.failed && this.currentIndex < this.totalPages
                && this.minecraft != null && this.minecraft.level != null
                && this.startTime + this.maxTime <= this.minecraft.level.getGameTime()) {
            solveFailed();
        }
    }

    public void solveSuccess() {
        initFinished();
        if (haveSendPacket) {
            return;
        }
        haveSendPacket = true;
        trace.submit();
        ClientPlayNetworking.send(new ProblemSetEventC2SPacket(true, forced));
    }

    public void nextProblem() {
        this.currentIndex++;
        if (this.currentIndex >= this.totalPages) {
            this.solveSuccess();
            return;
        }
        initDuring();
    }

    @Override
    public void onClose() {
        if (!hasStarted && forced) {
            solveFailed_and_sendPacket();
        } else if (currentIndex == -2) {
            solveFailed_and_sendPacket();
        } else if (hasStarted && this.currentIndex >= 0 && this.currentIndex < this.totalPages) {
            solveFailed_and_sendPacket();
        }
        super.onClose();
    }

    @Override
    protected void init() {
        super.init();
        computePanelBounds();
        this.clearWidgets();
        if (this.currentIndex == -1) {
            initStart();
        } else if (this.currentIndex == -2 && this.failed) {
            initFailed();
        } else if (this.currentIndex < this.totalPages) {
            initDuring();
        } else {
            initFinished();
        }
    }

    private void initFailed() {
        computePanelBounds();
        this.clearWidgets();
        int btnW = 136;
        int btnH = 21;
        int bx = this.width / 2 - btnW / 2;
        int by = panelTop + HEADER_H + 58;
        Button btn2 = new MinigameUI.BrassButton(
                bx, by, btnW, btnH,
                Component.translatable("screen.math_solver.try_again"),
                true, null, bbtn -> this.restart()
        );
        btn2.setTooltip(Tooltip.create(Component.translatable("screen.math_solver.max_trial", maxTrial)));
        if (this.maxTrial <= 0) {
            btn2.active = false;
        }
        this.addRenderableWidget(btn2);

        Button btn = new MinigameUI.BrassButton(
                bx, by + btnH + 8, btnW, btnH,
                Component.translatable("screen.math_solver.failed_close"),
                false, null, bbtn -> this.onClose()
        );
        this.addRenderableWidget(btn);
    }

    private void initDuring() {
        computePanelBounds();
        this.clearWidgets();
        if (currentIndex < 0 || currentIndex >= this.MathProblems.size()) {
            return;
        }
        boolean compact = this.height <= 285;
        int padX = compact ? 16 : 20;
        int gapX = 10;
        int gapY = compact ? 6 : 7;
        int btnW = (panelW - padX * 2 - gapX) / 2;
        int btnH = compact ? 20 : 22;
        int startX = panelLeft + padX;
        int startY = panelTop + HEADER_H + (compact ? 68 : 76);

        var opts = this.MathProblems.get(currentIndex);
        int i = 0;
        for (var opt : opts.getOptions()) {
            i++;
            final int nowSelectionID = i;
            int col = (i - 1) % 2;
            int row = (i - 1) / 2;
            Button btn = new MinigameUI.BrassButton(
                    startX + col * (btnW + gapX),
                    startY + row * (btnH + gapY),
                    btnW, btnH,
                    Component.translatable(opt),
                    false, String.valueOf(nowSelectionID),
                    bbtn -> this.selectedSelection(nowSelectionID)
            );
            btn.setTooltip(Tooltip.create(Component.translatable("screen.math_solver.option_btn.tooltip", nowSelectionID)));
            this.addRenderableWidget(btn);
        }
    }

    private void initFinished() {
        computePanelBounds();
        this.clearWidgets();
        int btnW = 128;
        int btnH = 22;
        this.addRenderableWidget(new MinigameUI.BrassButton(
                this.width / 2 - btnW / 2, panelTop + HEADER_H + 68, btnW, btnH,
                Component.translatable("screen.math_solver.close"),
                true, null, bbtn -> this.onClose()
        ));
    }

    private void initStart() {
        computePanelBounds();
        this.clearWidgets();
        int btnW = 136;
        int btnH = 22;
        var startHint = forced
                ? Component.translatable("screen.math_solver.start_hint_forced", maxTrial).withStyle(ChatFormatting.RED)
                : Component.translatable("screen.math_solver.start_hint", maxTrial);
        Button btn = new MinigameUI.BrassButton(
                this.width / 2 - btnW / 2, panelTop + HEADER_H + 54, btnW, btnH,
                Component.translatable("screen.math_solver.start"),
                true, null, bbtn -> this.startMathSolving()
        );
        btn.setTooltip(Tooltip.create(startHint));
        this.addRenderableWidget(btn);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        MinigameUI.dim(g, this.width, this.height);
        MinigameUI.panel(g, panelLeft, panelTop, panelLeft + panelW, panelTop + panelH, HEADER_H);
        MinigameUI.drawHeaderTitle(g, this.font, this.title, panelLeft, panelTop, panelW, HEADER_H);
        MinigameUI.drawCloseMicroButton(g, panelLeft + panelW - 21, panelTop + 4, 16, mouseX, mouseY);

        int cx = panelLeft + panelW / 2;
        boolean compact = this.height <= 285;
        int padX = compact ? 16 : 20;

        if (totalPages > 0 && currentIndex >= 0 && currentIndex < this.totalPages) {
            String pageStr = TrainHudChrome.cleanPlainText(
                    Component.translatable("screen.math_solver.page_info", currentIndex + 1, totalPages));
            NocturnalUiMotion.drawSafeString(g, this.font, pageStr, panelLeft + padX, panelTop + HEADER_H + 8, MinigameUI.WHITE, true);

            if (startTime > 0 && this.hasStarted && !this.failed && this.minecraft != null && this.minecraft.level != null) {
                long spendTime = this.minecraft.level.getGameTime() - this.startTime;
                long leftTicks = Math.max(0L, maxTime - spendTime);
                long leftSec = leftTicks / 20L;
                String timeStr = TrainHudChrome.cleanPlainText(
                        Component.translatable("screen.math_solver.time_info", String.valueOf(leftSec)));
                NocturnalUiMotion.drawSafeString(
                        g, this.font, timeStr,
                        panelLeft + panelW - padX - this.font.width(timeStr), panelTop + HEADER_H + 8,
                        leftSec <= 5 ? MinigameUI.RED : MinigameUI.YELLOW, true
                );
                float ratio = maxTime > 0 ? (leftTicks / (float) maxTime) : 0f;
                MinigameUI.progressBar(
                        g, panelLeft + padX, panelTop + HEADER_H + 20, panelW - padX * 2, 5,
                        ratio, leftSec <= 5 ? MinigameUI.RED : MinigameUI.BRASS
                );
            }

            if (currentIndex < this.MathProblems.size()) {
                int wellY = panelTop + HEADER_H + (compact ? 30 : 34);
                int wellH = compact ? 28 : 32;
                MinigameUI.drawWell(g, panelLeft + padX, wellY, panelW - padX * 2, wellH);
                String q = SleeperModalChrome.truncatePlain(
                        this.font, this.MathProblems.get(currentIndex).getQuestion(), panelW - padX * 2 - 16);
                NocturnalUiMotion.drawSafeString(
                        g, this.font, q,
                        cx - this.font.width(q) / 2, wellY + (wellH - 8) / 2,
                        MinigameUI.YELLOW, true
                );
            }
        } else if (this.currentIndex >= this.totalPages) {
            String ok = TrainHudChrome.cleanPlainText(Component.translatable("screen.math_solver.success"));
            NocturnalUiMotion.drawSafeString(g, this.font, ok, cx - this.font.width(ok) / 2, panelTop + HEADER_H + 34, MinigameUI.GREEN, true);
        } else if (this.failed && this.currentIndex == -2) {
            String err = TrainHudChrome.cleanPlainText(Component.translatable("screen.math_solver.failed"));
            NocturnalUiMotion.drawSafeString(g, this.font, err, cx - this.font.width(err) / 2, panelTop + HEADER_H + 28, MinigameUI.RED, true);
        } else if (!this.hasStarted && this.currentIndex == -1) {
            Component startHint = forced
                    ? Component.translatable("screen.math_solver.start_hint_forced", maxTrial)
                    : Component.translatable("screen.math_solver.start_hint", maxTrial);
            String hs = SleeperModalChrome.truncatePlain(this.font, TrainHudChrome.cleanPlainText(startHint), panelW - 28);
            NocturnalUiMotion.drawSafeString(
                    g, this.font, hs,
                    cx - this.font.width(hs) / 2, panelTop + HEADER_H + 28,
                    forced ? MinigameUI.RED : MinigameUI.YELLOW, true
            );
        }

        super.render(g, mouseX, mouseY, partialTick);

        String hintStr = SleeperModalChrome.truncatePlain(
                this.font, TrainHudChrome.cleanPlainText(Component.translatable("screen.math_solver.hint")), panelW - 24);
        NocturnalUiMotion.drawSafeString(
                g, this.font, hintStr,
                cx - this.font.width(hintStr) / 2, panelTop + panelH - 16,
                MinigameUI.MUTED, false
        );
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && mouseX >= panelLeft + panelW - 21 && mouseX < panelLeft + panelW - 5
                && mouseY >= panelTop + 4 && mouseY < panelTop + 20) {
            onClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    public void selectedSelection(int selectionIndex) {
        if (this.currentIndex < 0 || this.currentIndex >= this.MathProblems.size()) {
            return;
        }
        trace.add(selectionIndex - 1);
        var currentMath = this.MathProblems.get(this.currentIndex);
        if (currentMath.getCorrectIndex() + 1 == selectionIndex) {
            this.nextProblem();
        } else {
            this.solveFailed();
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.onClose();
            return true;
        } else if (keyCode == GLFW.GLFW_KEY_1) {
            selectedSelection(1);
            return true;
        } else if (keyCode == GLFW.GLFW_KEY_2) {
            selectedSelection(2);
            return true;
        } else if (keyCode == GLFW.GLFW_KEY_3) {
            selectedSelection(3);
            return true;
        } else if (keyCode == GLFW.GLFW_KEY_4) {
            selectedSelection(4);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
