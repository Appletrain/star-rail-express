// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import org.agmas.noellesroles.client.MinigameTrace;
import org.agmas.noellesroles.packet.MinigameChallenge.Kind;
import org.agmas.noellesroles.packet.MinigameRules;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.gui.screen.MinigameUI;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.packet.KeyForgeGameC2Packet;
import org.lwjgl.glfw.GLFW;

import java.util.Random;

public class KeyForgeGameScreen extends Screen {
    private static final int MAX_DIFFICULTY = 6;
    private int elapsed;
    private static final int MAX_TOLERANCE_MISS = 5;
    private static final int HEADER_H = 24;

    private final MinigameTrace trace = MinigameTrace.take(Kind.FORGE);
    private int selectedDifficulty = 1;
    private boolean playing = false;
    private int hitCount = 0;
    private int missCount = 0;
    private final int currentInspiration;
    private float markerPos = 0f;
    private float markerVelocity = 0.03f;
    private float targetCenter = 0.5f;
    private final Random rng = new Random();
    private final MinigameUI.InstrumentSpring entrySpring = new MinigameUI.InstrumentSpring();

    private int panelLeft, panelTop, panelW, panelH;

    public KeyForgeGameScreen(int currentInspiration) {
        super(Component.translatable("screen.noellesroles.key_forge.title"));
        this.currentInspiration = Math.max(0, currentInspiration);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        super.init();
        entrySpring.open();
        if (!playing) {
            this.markerVelocity = MinigameRules.speed(this.selectedDifficulty);
            randomizeTarget();
        }
        rebuildControls();
    }

    private void rebuildControls() {
        clearWidgets();
        boolean compact = this.height <= 285 || this.width <= 500;
        this.panelW = Math.min(340, Math.max(264, this.width - 24));
        this.panelH = compact ? 182 : 194;
        this.panelLeft = (this.width - panelW) / 2;
        this.panelTop = MinigameUI.solveInstrumentTop(this.height, panelH);

        if (!this.playing) {
            int centerX = panelLeft + panelW / 2;
            int btnY = panelTop + panelH - (compact ? 42 : 46);
            addRenderableWidget(new MinigameUI.BrassButton(
                    centerX - 106, btnY, 26, 20,
                    Component.literal("<"), false, null,
                    b -> adjustDifficulty(-1)
            ));
            addRenderableWidget(new MinigameUI.BrassButton(
                    centerX - 74, btnY, 148, 20,
                    Component.translatable("screen.noellesroles.key_forge.start_btn"), true, null,
                    b -> tryStartForging()
            ));
            addRenderableWidget(new MinigameUI.BrassButton(
                    centerX + 80, btnY, 26, 20,
                    Component.literal(">"), false, null,
                    b -> adjustDifficulty(1)
            ));
        }
    }

    private void adjustDifficulty(int delta) {
        this.selectedDifficulty = Math.max(1, Math.min(MAX_DIFFICULTY, this.selectedDifficulty + delta));
        this.markerVelocity = MinigameRules.speed(this.selectedDifficulty);
    }

    private void tryStartForging() {
        int required = getInspirationCost();
        if (this.currentInspiration < required) {
            if (this.minecraft != null && this.minecraft.player != null) {
                this.minecraft.player.displayClientMessage(
                        Component.translatable("message.noellesroles.locksmith.inspiration_insufficient",
                                required, this.currentInspiration), true);
            }
            return;
        }
        trace.start(this.selectedDifficulty);
        this.rng.setSeed(trace.seed());
        elapsed = 0;
        this.playing = true;
        this.hitCount = 0;
        this.missCount = 0;
        this.markerPos = 0f;
        this.markerVelocity = MinigameRules.speed(this.selectedDifficulty);
        randomizeTarget();
        rebuildControls();
    }

    private int getInspirationCost() {
        return MinigameRules.cost(this.selectedDifficulty);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.playing) {
            return;
        }
        elapsed++;
        this.markerPos += this.markerVelocity;
        if (this.markerPos >= 1f) {
            this.markerPos = 1f;
            this.markerVelocity = -Math.abs(this.markerVelocity);
        } else if (this.markerPos <= 0f) {
            this.markerPos = 0f;
            this.markerVelocity = Math.abs(this.markerVelocity);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!this.playing) {
            if (keyCode == GLFW.GLFW_KEY_LEFT) {
                adjustDifficulty(-1);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_RIGHT) {
                adjustDifficulty(1);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                tryStartForging();
                return true;
            }
        } else if (keyCode == GLFW.GLFW_KEY_SPACE) {
            trace.add(elapsed);
            float distance = Math.abs(this.markerPos - this.targetCenter);
            if (distance <= MinigameRules.width(this.selectedDifficulty)) {
                this.hitCount++;
                if (this.hitCount >= getInspirationCost()) {
                    submitResult(true);
                    return true;
                }
                randomizeTarget();
            } else {
                this.missCount++;
                if (this.missCount >= MAX_TOLERANCE_MISS) {
                    submitResult(false);
                    return true;
                }
                randomizeTarget();
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return true;
    }

    private void submitResult(boolean success) {
        trace.submit();
        ClientPlayNetworking.send(new KeyForgeGameC2Packet(this.selectedDifficulty, success));
        this.onClose();
    }

    private void randomizeTarget() {
        this.targetCenter = MinigameRules.target(this.rng);
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        entrySpring.update();
        MinigameUI.dim(g, this.width, this.height, entrySpring.alpha());

        int centerX = panelLeft + panelW / 2;
        MinigameUI.panel(g, panelLeft, panelTop, panelLeft + panelW, panelTop + panelH, HEADER_H);
        MinigameUI.drawHeaderTitle(g, this.font, this.title, panelLeft, panelTop, panelW, HEADER_H);
        MinigameUI.drawCloseMicroButton(g, panelLeft + panelW - 21, panelTop + 4, 16, mouseX, mouseY);

        int yCursor = panelTop + HEADER_H + 10;
        String diffStr = TrainHudChrome.cleanPlainText(
                Component.translatable("screen.noellesroles.key_forge.difficulty", this.selectedDifficulty));
        NocturnalUiMotion.drawSafeString(g, this.font, diffStr, centerX - this.font.width(diffStr) / 2, yCursor, MinigameUI.WHITE, true);

        // 6 brass tier diamonds
        int pipPitch = 12;
        int pipStartX = centerX - ((MAX_DIFFICULTY - 1) * pipPitch) / 2;
        for (int i = 1; i <= MAX_DIFFICULTY; i++) {
            int col = i <= this.selectedDifficulty ? MinigameUI.BRASS_HI : MinigameUI.BRASS_DARK;
            TrainHudChrome.drawMicroDiamond(g, pipStartX + (i - 1) * pipPitch, yCursor + 15, col);
        }

        Component rewardText = Component.translatable("screen.noellesroles.key_forge.reward." + this.selectedDifficulty);
        String rewStr = SleeperModalChrome.truncatePlain(
                this.font,
                TrainHudChrome.cleanPlainText(Component.translatable("screen.noellesroles.key_forge.current_reward", rewardText)),
                panelW - 28
        );
        NocturnalUiMotion.drawSafeString(g, this.font, rewStr, centerX - this.font.width(rewStr) / 2, yCursor + 24, MinigameUI.YELLOW, true);

        int req = getInspirationCost();
        String inspStr = TrainHudChrome.cleanPlainText(
                Component.translatable("screen.sre.key_forge.inspiration_status", req, this.currentInspiration));
        int inspCol = this.currentInspiration >= req ? MinigameUI.GREEN : MinigameUI.RED;
        NocturnalUiMotion.drawSafeString(g, this.font, inspStr, centerX - this.font.width(inspStr) / 2, yCursor + 38, inspCol, false);

        super.render(g, mouseX, mouseY, partialTick);

        if (!this.playing) {
            String tipStr = SleeperModalChrome.truncatePlain(
                    this.font,
                    TrainHudChrome.cleanPlainText(Component.translatable("screen.noellesroles.key_forge.tips.select")),
                    panelW - 24
            );
            NocturnalUiMotion.drawSafeString(
                    g, this.font, tipStr,
                    centerX - this.font.width(tipStr) / 2, panelTop + panelH - 18,
                    MinigameUI.MUTED, false
            );
            return;
        }

        int barWidth = Math.min(232, panelW - 44);
        int barHeight = 14;
        int barX = centerX - barWidth / 2;
        int barY = yCursor + 60;
        MinigameUI.drawWell(g, barX - 4, barY - 4, barWidth + 8, barHeight + 8);

        int zoneStart = barX + Math.round((this.targetCenter - MinigameRules.width(this.selectedDifficulty)) * barWidth);
        int zoneEnd = barX + Math.round((this.targetCenter + MinigameRules.width(this.selectedDifficulty)) * barWidth);

        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(
                zoneStart, barY, Math.max(4, zoneEnd - zoneStart), barHeight, 2.0f,
                MinigameUI.GREEN, 0xFF287254
        );
        geo.strokeChamferOctagonRing(
                zoneStart, barY, Math.max(4, zoneEnd - zoneStart), barHeight, 2.0f, 0.8f,
                MinigameUI.BRASS_HI, MinigameUI.BRASS, MinigameUI.BRASS_DIM
        );
        int markerX = barX + Math.round(this.markerPos * barWidth);
        geo.diamond(markerX, barY - 5.5f, 4.0f, 4.0f, MinigameUI.BRASS_HI);
        geo.rect(markerX - 1.0f, barY - 3.0f, markerX + 1.0f, barY + barHeight + 4.0f, MinigameUI.BRASS_HI);
        geo.end();

        String progStr = TrainHudChrome.cleanPlainText(
                Component.translatable("screen.noellesroles.key_forge.progress", this.hitCount, req));
        String tolStr = TrainHudChrome.cleanPlainText(
                Component.translatable("screen.sre.key_forge.tolerance_status", this.missCount, MAX_TOLERANCE_MISS));
        NocturnalUiMotion.drawSafeString(g, this.font, progStr, barX, barY + 22, MinigameUI.WHITE, true);
        NocturnalUiMotion.drawSafeString(
                g, this.font, tolStr,
                barX + barWidth - this.font.width(tolStr), barY + 22,
                this.missCount > 0 ? MinigameUI.RED : MinigameUI.MUTED, false
        );

        String hitTip = SleeperModalChrome.truncatePlain(
                this.font,
                TrainHudChrome.cleanPlainText(Component.translatable("screen.noellesroles.key_forge.tips.hit")),
                panelW - 24
        );
        NocturnalUiMotion.drawSafeString(
                g, this.font, hitTip,
                centerX - this.font.width(hitTip) / 2, panelTop + panelH - 18,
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
}
