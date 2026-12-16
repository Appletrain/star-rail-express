// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.Random;

public class KeyMakingMinigameScreen extends Screen {
    private static final int REQUIRED_HITS = 5;
    private static final float ZONE_HALF_WIDTH = 0.14f;
    private static final float MARKER_SPEED = 0.045f;
    private static final int HEADER_H = 24;

    private final Runnable onSuccess;
    private final Random rng = new Random();
    private final MinigameUI.InstrumentSpring entrySpring = new MinigameUI.InstrumentSpring();

    private int hitCount = 0;
    private float markerPos = 0f;
    private float markerVelocity = MARKER_SPEED;
    private float targetCenter = 0.5f;
    private int uiTicks = 0;
    private int flashTicks = 0;

    public KeyMakingMinigameScreen(BlockPos questPos, Runnable onSuccess) {
        super(Component.translatable("screen.starrailexpress.key_making_minigame"));
        this.onSuccess = onSuccess;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        super.init();
        entrySpring.open();
        hitCount = 0;
        markerPos = 0f;
        markerVelocity = MARKER_SPEED;
        flashTicks = 0;
        randomizeTarget();
    }

    @Override
    public void tick() {
        super.tick();
        uiTicks++;
        if (flashTicks > 0) {
            flashTicks--;
        }
        markerPos += markerVelocity;
        if (markerPos >= 1f) {
            markerPos = 1f;
            markerVelocity = -Math.abs(markerVelocity);
        } else if (markerPos <= 0f) {
            markerPos = 0f;
            markerVelocity = Math.abs(markerVelocity);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_SPACE) {
            attemptStrike();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void attemptStrike() {
        float distance = Math.abs(markerPos - targetCenter);
        if (distance <= ZONE_HALF_WIDTH) {
            hitCount++;
            flashTicks = 6;
            if (hitCount >= REQUIRED_HITS) {
                onSuccess.run();
                onClose();
                return;
            }
        }
        randomizeTarget();
    }

    private void randomizeTarget() {
        targetCenter = 0.15f + rng.nextFloat() * 0.70f;
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        entrySpring.update();
        MinigameUI.dim(g, this.width, this.height, entrySpring.alpha());

        boolean compact = this.height <= 285 || this.width <= 500;
        int panelW = Math.min(332, Math.max(250, this.width - 24));
        int panelH = compact ? 156 : 168;
        int panelLeft = (this.width - panelW) / 2;
        int panelTop = MinigameUI.solveInstrumentTop(this.height, panelH);
        int centerX = panelLeft + panelW / 2;
        int dy = entrySpring.yOffsetPx();

        g.pose().pushPose();
        if (dy != 0) {
            g.pose().translate(0.0f, (float) dy, 0.0f);
        }

        MinigameUI.panel(g, panelLeft, panelTop, panelLeft + panelW, panelTop + panelH, HEADER_H);
        MinigameUI.drawHeaderTitle(g, this.font, this.title, panelLeft, panelTop, panelW, HEADER_H);
        MinigameUI.drawCloseMicroButton(g, panelLeft + panelW - 21, panelTop + 4, 16, mouseX, mouseY - dy);

        // Progress label & 5 brass tumbler notch pips
        String progStr = TrainHudChrome.cleanPlainText(
                Component.translatable("screen.starrailexpress.key_making_progress", hitCount, REQUIRED_HITS));
        NocturnalUiMotion.drawSafeString(
                g, this.font, progStr,
                centerX - this.font.width(progStr) / 2, panelTop + HEADER_H + 12,
                MinigameUI.WHITE, true
        );

        int pipPitch = 14;
        int pipStartX = centerX - ((REQUIRED_HITS - 1) * pipPitch) / 2;
        int pipY = panelTop + HEADER_H + 28;
        for (int i = 0; i < REQUIRED_HITS; i++) {
            int col = i < hitCount ? MinigameUI.GREEN : MinigameUI.BRASS_DIM;
            TrainHudChrome.drawMicroDiamond(g, pipStartX + i * pipPitch, pipY, col);
        }

        int barWidth = Math.min(236, panelW - 44);
        int barHeight = 14;
        int barX = centerX - barWidth / 2;
        int barY = panelTop + HEADER_H + (compact ? 46 : 52);

        MinigameUI.drawWell(g, barX - 4, barY - 4, barWidth + 8, barHeight + 8);
        float zoneGlow = flashTicks > 0 ? 1.0f : (0.68f + 0.22f * MinigameUI.pulse(uiTicks, 0.2f));
        int zoneStart = barX + Math.round((targetCenter - ZONE_HALF_WIDTH) * barWidth);
        int zoneEnd = barX + Math.round((targetCenter + ZONE_HALF_WIDTH) * barWidth);

        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(
                zoneStart, barY, Math.max(4, zoneEnd - zoneStart), barHeight, 2.0f,
                MinigameUI.withAlpha(MinigameUI.GREEN, zoneGlow),
                MinigameUI.withAlpha(0xFF287254, zoneGlow)
        );
        geo.strokeChamferOctagonRing(
                zoneStart, barY, Math.max(4, zoneEnd - zoneStart), barHeight, 2.0f, 0.8f,
                MinigameUI.BRASS_HI, MinigameUI.BRASS, MinigameUI.BRASS_DIM
        );
        int markerX = barX + Math.round(markerPos * barWidth);
        geo.diamond(markerX, barY - 5.5f, 4.0f, 4.0f, MinigameUI.BRASS_HI);
        geo.rect(markerX - 1.0f, barY - 3.0f, markerX + 1.0f, barY + barHeight + 4.0f, MinigameUI.BRASS_HI);
        geo.end();

        String hintStr = SleeperModalChrome.truncatePlain(
                this.font,
                TrainHudChrome.cleanPlainText(Component.translatable("screen.starrailexpress.key_making_hint")),
                panelW - 28
        );
        NocturnalUiMotion.drawSafeString(
                g, this.font, hintStr,
                centerX - this.font.width(hintStr) / 2,
                panelTop + panelH - 22,
                MinigameUI.MUTED, false
        );

        super.render(g, mouseX, mouseY - dy, partialTick);
        g.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        boolean compact = this.height <= 285 || this.width <= 500;
        int panelW = Math.min(332, Math.max(250, this.width - 24));
        int panelH = compact ? 156 : 168;
        int panelLeft = (this.width - panelW) / 2;
        int panelTop = MinigameUI.solveInstrumentTop(this.height, panelH);
        if (button == 0 && mouseX >= panelLeft + panelW - 21 && mouseX < panelLeft + panelW - 5
                && mouseY >= panelTop + 4 && mouseY < panelTop + 20) {
            onClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
