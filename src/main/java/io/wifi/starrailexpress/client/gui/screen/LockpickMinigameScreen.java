// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec2;
import org.agmas.noellesroles.client.animation.AbstractAnimation;
import org.agmas.noellesroles.client.animation.BezierAnimation;
import org.agmas.noellesroles.client.widget.TextureWidget;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Queue;

public class LockpickMinigameScreen extends Screen {
    private static class SimulatedLock {
        private final ArrayList<Integer> series;
        private final int length;
        private final float resistance;
        private final RandomSource random;

        SimulatedLock(int length, float resistance) {
            this.length = length;
            this.resistance = resistance;
            this.series = new ArrayList<>(length);
            this.random = RandomSource.create();
            resetSeries();
        }

        void resetSeries() {
            series.clear();
            for (int i = 0; i < length; ++i) {
                series.add(-1);
            }
            for (int i = 0, randomIdx = random.nextInt(length); i < length; ++i) {
                while (series.get(randomIdx) != -1) {
                    randomIdx = random.nextInt(length);
                }
                series.set(randomIdx, i);
            }
        }

        void setDeterministicOrder() {
            series.clear();
            for (int i = 0; i < length; i++) {
                series.add(i);
            }
        }

        int getSeriesUnlockIdx(int idx) {
            return series.get(idx);
        }

        float getResistance() {
            return resistance;
        }

        RandomSource getRandom() {
            return random;
        }
    }

    private static class LockPickWidget extends TextureWidget {
        private int length;
        private int bodyWidth;
        private int pixelSize;
        private static final int textureWidth = 16;
        private static final int textureHeight = 2;

        LockPickWidget() {
            super(0, 0, 0, 0, 16, 2,
                    ResourceLocation.fromNamespaceAndPath("noellesroles", "textures/gui/lock_game_lock_pick.png"));
        }

        void initLockPick(int x, int y, int length, int bodyLength, int pixelSize) {
            this.setX(x);
            this.setY(y);
            this.length = length;
            this.bodyWidth = bodyLength;
            this.pixelSize = pixelSize;
            this.width = ((length - 1) * bodyLength + textureWidth) * pixelSize;
            this.height = textureHeight * pixelSize;
        }

        @Override
        protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float f) {
            for (int i = 0, offsetX = 0, curWidth = bodyWidth; i < length; ++i, offsetX += bodyWidth * pixelSize) {
                if (i == length - 1) {
                    curWidth = textureWidth;
                }
                guiGraphics.blit(TEXTURE, this.getX() + offsetX, this.getY(), curWidth * pixelSize, this.height, 0, 0,
                        curWidth, textureHeight, textureWidth, textureHeight);
            }
        }

        int getLockPickWidth() {
            return textureWidth;
        }
    }

    private static final int LOCK_LENGTH = 6;
    private static final float RESISTANCE = 0.08f;
    private static final int HEADER_H = 24;
    private static final int lockWidth = 6;
    private static final int lockHeight = 16;
    private static final int lockCoreWidth = 2;
    private static final int lockCoreHeight = 11;
    private static final int lockInterval = 5;

    private final Runnable onSuccess;
    private final SimulatedLock simulatedLock;
    private final ArrayList<TextureWidget> lockCores = new ArrayList<>();
    private final Queue<AbstractAnimation> animations = new ArrayDeque<>();
    private final MinigameUI.InstrumentSpring entrySpring = new MinigameUI.InstrumentSpring();

    private LockPickWidget lockPick;
    private int pixelSize = 6;
    private int panelLeft, panelTop, panelW, panelH;
    private int lockStartX, lockStartY;
    private int curIdx = 0;
    private int unlockingIdx = 0;
    private int auditInitialUnlocked = -1;
    private int auditInitialCursor = -1;

    public LockpickMinigameScreen(BlockPos questPos, Runnable onSuccess) {
        super(Component.translatable("screen.starrailexpress.lockpick_minigame"));
        this.onSuccess = onSuccess;
        this.simulatedLock = new SimulatedLock(LOCK_LENGTH, RESISTANCE);
    }

    public void seedDeterministicAuditState(int unlockedPins, int activePinIndex) {
        this.simulatedLock.setDeterministicOrder();
        this.auditInitialUnlocked = Mth.clamp(unlockedPins, 0, LOCK_LENGTH - 1);
        this.auditInitialCursor = Mth.clamp(activePinIndex, 0, LOCK_LENGTH - 1);
        if (this.width > 0 && this.height > 0) {
            init();
        }
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        lockCores.clear();
        animations.clear();
        entrySpring.open();

        boolean compact = this.height <= 285 || this.width <= 500;
        int totalPixels = LOCK_LENGTH * 5 + 1;
        int maxLockAreaH = compact ? 84 : 108;
        int maxLockAreaW = Math.max(150, this.width - 96);
        this.pixelSize = Mth.clamp(Math.min(maxLockAreaW / totalPixels, maxLockAreaH / lockHeight), 3, 6);

        int lockPixelW = totalPixels * pixelSize;
        int lockPixelH = lockHeight * pixelSize;

        this.panelW = Math.min(this.width - 24, Math.max(276, lockPixelW + 84));
        this.panelH = HEADER_H + lockPixelH + (compact ? 48 : 56);
        this.panelLeft = (this.width - panelW) / 2;
        this.panelTop = MinigameUI.solveInstrumentTop(this.height, panelH);

        this.lockStartX = panelLeft + (panelW - lockPixelW) / 2;
        this.lockStartY = panelTop + HEADER_H + (compact ? 20 : 24);
        int lockCoreStartX = lockStartX + 2 * pixelSize;
        int lockCoreStartY = lockStartY + 2 * pixelSize;

        this.curIdx = auditInitialCursor >= 0 ? auditInitialCursor : 0;
        this.unlockingIdx = auditInitialUnlocked >= 0 ? auditInitialUnlocked : 0;

        lockPick = new LockPickWidget();
        int basePickX = lockStartX - (lockPick.getLockPickWidth() + (LOCK_LENGTH - 1) * (lockWidth - 1) - 4) * pixelSize;
        int lockPickX = basePickX + curIdx * lockInterval * pixelSize;
        int lockPickY = lockStartY + 13 * pixelSize;
        lockPick.initLockPick(lockPickX, lockPickY, LOCK_LENGTH, lockInterval, pixelSize);
        addRenderableWidget(lockPick);

        for (int i = 0, offsetX = 0; i < LOCK_LENGTH; ++i, offsetX += (lockWidth - 1) * pixelSize) {
            int curWidth = i == LOCK_LENGTH - 1 ? 6 : 5;
            TextureWidget lockBody = new TextureWidget(lockStartX + offsetX, lockStartY,
                    curWidth * pixelSize, lockHeight * pixelSize, curWidth, lockHeight, lockWidth, lockHeight,
                    ResourceLocation.fromNamespaceAndPath("noellesroles", "textures/gui/lock_game_lock.png"));
            addRenderableWidget(lockBody);

            boolean lifted = isPinUnlocked(i);
            int coreY = lifted ? (lockCoreStartY - pixelSize) : lockCoreStartY;
            TextureWidget lockCore = new TextureWidget(lockCoreStartX + offsetX, coreY,
                    lockCoreWidth * pixelSize, lockCoreHeight * pixelSize, lockCoreWidth, lockCoreHeight,
                    ResourceLocation.fromNamespaceAndPath("noellesroles", "textures/gui/lock_game_core.png"));
            addRenderableWidget(lockCore);
            lockCores.add(lockCore);
        }
    }

    private boolean isPinUnlocked(int pinIndex) {
        for (int i = 0; i < unlockingIdx; i++) {
            if (simulatedLock.getSeriesUnlockIdx(i) == pinIndex) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        entrySpring.update();
        MinigameUI.dim(g, this.width, this.height, entrySpring.alpha());

        MinigameUI.panel(g, panelLeft, panelTop, panelLeft + panelW, panelTop + panelH, HEADER_H);
        MinigameUI.drawHeaderTitle(g, this.font, this.title, panelLeft, panelTop, panelW, HEADER_H);
        MinigameUI.drawCloseMicroButton(g, panelLeft + panelW - 21, panelTop + 4, 16, mouseX, mouseY);

        // Pin tumbler status diamonds above each cylinder chamber
        int pipY = lockStartY - 8;
        for (int i = 0; i < LOCK_LENGTH; i++) {
            int pinCenterX = lockStartX + i * (lockWidth - 1) * pixelSize + 3 * pixelSize;
            boolean unlocked = isPinUnlocked(i);
            boolean active = (i == curIdx);
            int pipCol = unlocked ? MinigameUI.GREEN : (active ? MinigameUI.BRASS_HI : MinigameUI.BRASS_DIM);
            TrainHudChrome.drawMicroDiamond(g, pinCenterX, pipY, pipCol);
        }

        // Scissor lockpick tail cleanly inside the recessed velvet well so it never bleeds outside panelLeft
        g.enableScissor(panelLeft + 7, panelTop + HEADER_H + 4, panelLeft + panelW - 7, panelTop + panelH - 22);
        super.render(g, mouseX, mouseY, partialTick);
        g.disableScissor();

        animations.forEach(animation -> animation.renderUpdate(partialTick));
        animations.removeIf(AbstractAnimation::isFinished);

        String hintStr = SleeperModalChrome.truncatePlain(
                this.font,
                TrainHudChrome.cleanPlainText(Component.translatable("screen.starrailexpress.lockpick_hint")),
                panelW - 24
        );
        NocturnalUiMotion.drawSafeString(
                g, this.font, hintStr,
                panelLeft + (panelW - this.font.width(hintStr)) / 2,
                panelTop + panelH - 17,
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

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        int upMovement = 1;
        return switch (keyCode) {
            case GLFW.GLFW_KEY_W -> {
                if (isPinUnlocked(curIdx)) {
                    yield true;
                }
                animations.add(new BezierAnimation(lockPick,
                        new Vec2(0, -upMovement * pixelSize), new Vec2(0, -upMovement * pixelSize), new Vec2(0, 0), 5));
                if (curIdx == simulatedLock.getSeriesUnlockIdx(unlockingIdx)) {
                    animations.add(new BezierAnimation(lockCores.get(curIdx),
                            new Vec2(0, -upMovement * pixelSize), new Vec2(0, -upMovement * pixelSize),
                            new Vec2(0, -upMovement * pixelSize), 5));
                    ++unlockingIdx;
                    if (unlockingIdx == LOCK_LENGTH) {
                        onSuccess.run();
                        onClose();
                    }
                } else {
                    animations.add(new BezierAnimation(lockCores.get(curIdx),
                            new Vec2(0, -upMovement * pixelSize), new Vec2(0, -upMovement * pixelSize), new Vec2(0, 0), 5));
                    if (simulatedLock.getRandom().nextFloat() < simulatedLock.getResistance()) {
                        simulatedLock.resetSeries();
                        unlockingIdx = 0;
                        int resetCoreY = lockStartY + 2 * pixelSize;
                        for (TextureWidget core : lockCores) {
                            core.setY(resetCoreY);
                        }
                    }
                }
                yield true;
            }
            case GLFW.GLFW_KEY_A -> {
                if (curIdx > 0) {
                    animations.add(new BezierAnimation(lockPick, new Vec2(-lockInterval * pixelSize, 0), 10));
                    --curIdx;
                }
                yield true;
            }
            case GLFW.GLFW_KEY_D -> {
                if (curIdx < LOCK_LENGTH - 1) {
                    animations.add(new BezierAnimation(lockPick, new Vec2(lockInterval * pixelSize, 0), 10));
                    ++curIdx;
                }
                yield true;
            }
            default -> super.keyPressed(keyCode, scanCode, modifiers);
        };
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
