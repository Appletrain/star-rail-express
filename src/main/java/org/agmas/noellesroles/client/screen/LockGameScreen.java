// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import org.agmas.noellesroles.client.MinigameTrace;
import org.agmas.noellesroles.packet.MinigameChallenge.Kind;
import org.agmas.noellesroles.packet.MinigameRules;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.gui.screen.MinigameUI;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import org.agmas.noellesroles.client.animation.AbstractAnimation;
import org.agmas.noellesroles.client.animation.BezierAnimation;
import org.agmas.noellesroles.client.widget.TextureWidget;
import org.agmas.noellesroles.content.entity.LockEntity;
import org.agmas.noellesroles.packet.LockGameC2Packet;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Queue;

public class LockGameScreen extends Screen {
    private static class LockPickWidget extends TextureWidget {
        public LockPickWidget() {
            this(0, 0, 2, 0, 0);
        }

        public LockPickWidget(int x, int y, int length, int bodyLength, int pixelSize) {
            super(x, y, ((length - 1) * bodyLength + textureWidth) * pixelSize, textureHeight * pixelSize,
                    textureWidth, textureHeight, ResourceLocation.fromNamespaceAndPath(
                            "noellesroles", "textures/gui/lock_game_lock_pick.png"));
            this.pixelSize = pixelSize;
            this.length = length;
            this.bodyWidth = bodyLength;
        }

        public void initLockPick(int x, int y, int length, int bodyLength, int pixelSize) {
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
                guiGraphics.blit(TEXTURE, this.getX() + offsetX, this.getY(), curWidth * pixelSize, this.height,
                        textureU, textureV, curWidth, this.renderHeight, textureWidth, textureHeight);
            }
        }

        public int getLockPickWidth() {
            return textureWidth;
        }

        @SuppressWarnings("unused")
        public int getLockPickBodyWidth() {
            return bodyWidth;
        }

        protected int length;
        protected int bodyWidth;
        protected int pixelSize;
        protected static final int textureWidth = 16;
        protected static final int textureHeight = 2;
    }

    private static final int HEADER_H = 24;

    private int pixelSize = 6;
    private int panelLeft, panelTop, panelW, panelH;
    private int lockStartX, lockStartY;
    private final ArrayList<TextureWidget> lockCores;
    private final Queue<AbstractAnimation> animations;
    private final LockPickWidget lockPick;
    private final LockEntity lockEntity;
    private final Vec3i lockPos;
    private final int lockInterval = 5;
    private int curIdx = 0;
    private final MinigameTrace trace = MinigameTrace.take(Kind.LOCK);
    private final java.util.Random resistance = new java.util.Random(~trace.seed());
    private final int[] pins;
    private int unlockingIdx = 0;

    public LockGameScreen(Vec3i pos, LockEntity lockEntity) {
        super(Component.translatable("screen.noellesroles.lock_game"));
        this.lockPos = pos;
        this.lockEntity = lockEntity;
        this.pins = MinigameRules.pins(trace.seed(), lockEntity == null ? 0 : lockEntity.getLength());
        this.lockCores = new ArrayList<>();
        this.animations = new ArrayDeque<>();
        this.lockPick = new LockPickWidget();
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        lockCores.clear();
        animations.clear();

        final int lockWidth = 6;
        final int lockHeight = 16;
        final int lockCoreWidth = 2;
        final int lockCoreHeight = 11;
        if (this.lockEntity == null) {
            onClose();
            return;
        }

        boolean compact = this.height <= 285 || this.width <= 500;
        int len = Math.max(1, lockEntity.getLength());
        int totalPixels = len * 5 + 1;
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
        int lockPickX = lockStartX
                - (lockPick.getLockPickWidth() + (len - 1) * (lockWidth - 1) - 4) * pixelSize
                + curIdx * lockInterval * pixelSize;
        int lockPickY = lockStartY + 13 * pixelSize;
        lockPick.initLockPick(lockPickX, lockPickY, len, lockInterval, pixelSize);
        addRenderableWidget(lockPick);

        for (int i = 0, offsetX = 0; i < len; ++i, offsetX += (lockWidth - 1) * pixelSize) {
            int curWidth = i == len - 1 ? 6 : 5;
            TextureWidget lockBody = new TextureWidget(lockStartX + offsetX, lockStartY,
                    curWidth * pixelSize, lockHeight * pixelSize, curWidth, lockHeight, lockWidth, lockHeight,
                    ResourceLocation.fromNamespaceAndPath("noellesroles", "textures/gui/lock_game_lock.png"));
            addRenderableWidget(lockBody);
            TextureWidget lockCore = new TextureWidget(lockCoreStartX + offsetX, lockCoreStartY,
                    lockCoreWidth * pixelSize, lockCoreHeight * pixelSize, lockCoreWidth, lockCoreHeight,
                    ResourceLocation.fromNamespaceAndPath("noellesroles", "textures/gui/lock_game_core.png"));
            addRenderableWidget(lockCore);
            this.lockCores.add(lockCore);
        }
    }

    private boolean isPinUnlocked(int pinIdx) {
        if (lockEntity == null) {
            return false;
        }
        for (int i = 0; i < unlockingIdx; i++) {
            if (pinIdx == pins[i]) {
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
        MinigameUI.dim(g, this.width, this.height);
        MinigameUI.panel(g, panelLeft, panelTop, panelLeft + panelW, panelTop + panelH, HEADER_H);
        MinigameUI.drawHeaderTitle(g, this.font, this.title, panelLeft, panelTop, panelW, HEADER_H);
        MinigameUI.drawCloseMicroButton(g, panelLeft + panelW - 21, panelTop + 4, 16, mouseX, mouseY);

        if (lockEntity != null) {
            int len = lockEntity.getLength();
            int pipY = lockStartY - 8;
            for (int i = 0; i < len; i++) {
                int pinCenterX = lockStartX + i * 5 * pixelSize + 3 * pixelSize;
                int col = isPinUnlocked(i) ? MinigameUI.GREEN : (i == curIdx ? MinigameUI.BRASS_HI : MinigameUI.BRASS_DIM);
                TrainHudChrome.drawMicroDiamond(g, pinCenterX, pipY, col);
            }
        }

        g.enableScissor(panelLeft + 7, panelTop + HEADER_H + 4, panelLeft + panelW - 7, panelTop + panelH - 22);
        super.render(g, mouseX, mouseY, partialTick);
        g.disableScissor();

        animations.forEach(animation -> animation.renderUpdate(partialTick));
        animations.removeIf(AbstractAnimation::isFinished);

        String tipStr = SleeperModalChrome.truncatePlain(
                this.font,
                TrainHudChrome.cleanPlainText(Component.translatable("screen.noellesroles.loot.lockGameTip")),
                panelW - 24
        );
        NocturnalUiMotion.drawSafeString(
                g, this.font, tipStr,
                panelLeft + (panelW - this.font.width(tipStr)) / 2,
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
        if (lockEntity == null) {
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        int upMovement = 1;
        return switch (keyCode) {
            case GLFW.GLFW_KEY_W -> {
                if (isPinUnlocked(curIdx)) {
                    yield false;
                }
                animations.add(new BezierAnimation(lockPick, new Vec2(0, -upMovement * pixelSize),
                        new Vec2(0, -upMovement * pixelSize), new Vec2(0, 0), 5));
                trace.add(curIdx);
                if (curIdx == pins[unlockingIdx]) {
                    animations.add(new BezierAnimation(lockCores.get(curIdx), new Vec2(0, -upMovement * pixelSize),
                            new Vec2(0, -upMovement * pixelSize), new Vec2(0, -upMovement * pixelSize), 5));
                    ++unlockingIdx;
                    if (unlockingIdx == lockEntity.getLength()) {
                        trace.submit();
                        ClientPlayNetworking.send(new LockGameC2Packet(new BlockPos(lockPos), lockEntity.getId(), true));
                        onClose();
                    }
                } else {
                    animations.add(new BezierAnimation(lockCores.get(curIdx), new Vec2(0, -upMovement * pixelSize),
                            new Vec2(0, -upMovement * pixelSize), new Vec2(0, 0), 5));
                    if (resistance.nextFloat() < trace.resistance(lockEntity.getResistance())) {
                        trace.submit();
                        ClientPlayNetworking.send(new LockGameC2Packet(new BlockPos(lockPos), lockEntity.getId(), false));
                        onClose();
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
                if (curIdx < lockEntity.getLength() - 1) {
                    animations.add(new BezierAnimation(lockPick, new Vec2(lockInterval * pixelSize, 0), 10));
                    ++curIdx;
                }
                yield true;
            }
            default -> super.keyPressed(keyCode, scanCode, modifiers);
        };
    }

    public void addAnimation(BezierAnimation animation) {
        animations.offer(animation);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
