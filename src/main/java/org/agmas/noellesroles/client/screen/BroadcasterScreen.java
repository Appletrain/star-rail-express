// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.SleeperButton;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.roles.innocence.broadcaster.BroadcasterPlayerComponent;
import org.agmas.noellesroles.packet.BroadcasterC2SPacket;

/**
 * 「列车车厢广播扩音调度台 (Train Carriage PA Broadcast Console)」
 *
 * <p>升级至 {@link SleeperModalChrome} 午夜摩洛哥深蓝皮革 + 双层 45° 拉丝黄铜切角外框 + 内凹黄铜输入槽与
 * {@link SleeperButton}，根除原版灰石按钮与二次高斯模糊。</p>
 */
@Environment(EnvType.CLIENT)
public class BroadcasterScreen extends Screen {
    private static final int MAX_BROADCAST_LEN = BroadcasterPlayerComponent.MAX_MESSAGE_LENGTH;

    private final ModalTransition modalTransition = SleeperModalChrome.newModalTransition();
    private EditBox messageField;
    private Button confirmButton;
    private Button closeButton;
    @SuppressWarnings("unused")
    private int remainingUses = 0;

    private Rect panelRect;
    private Rect closeBtnRect;
    private Rect inputWellRect;

    public BroadcasterScreen() {
        super(Component.translatable("screen.noellesroles.broadcaster.title"));
    }

    private void computeLayout() {
        boolean compact = this.height <= 285 || this.width <= 500;
        int panelW = Math.min(compact ? 316 : 344, Math.max(264, this.width - 24));
        int panelH = compact ? 132 : 144;
        int panelX = (this.width - panelW) / 2;
        int panelY = Math.max(10, (this.height - panelH) / 2 - (compact ? 6 : 0));

        this.panelRect = new Rect(panelX, panelY, panelW, panelH);
        this.closeBtnRect = new Rect(panelX + panelW - 22, panelY + 5, 16, 16);
        int padX = 14;
        this.inputWellRect = new Rect(panelX + padX, panelY + SleeperModalChrome.HEADER_HEIGHT + 28, panelW - padX * 2, 22);
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        computeLayout();

        String storedStr = null;
        if (minecraft != null && minecraft.player != null) {
            BroadcasterPlayerComponent comp = BroadcasterPlayerComponent.KEY.getNullable(minecraft.player);
            if (comp != null) {
                storedStr = comp.getStoredStr();
            }
        }

        messageField = new EditBox(
                font,
                inputWellRect.x() + 7,
                inputWellRect.y() + 7,
                inputWellRect.w() - 14,
                12,
                Component.translatable("screen.noellesroles.broadcaster.message")
        );
        messageField.setBordered(false);
        messageField.setTextColor(SleeperModalChrome.TEXT_CHAMPAGNE);
        messageField.setMaxLength(MAX_BROADCAST_LEN);
        messageField.setValue(storedStr != null ? storedStr : "");
        messageField.setHint(Component.translatable("screen.noellesroles.broadcaster.placeholder")
                .withStyle(ChatFormatting.GRAY));
        addRenderableWidget(messageField);
        setInitialFocus(messageField);

        int btnW = 104;
        int btnH = 20;
        int btnY = panelRect.bottom() - btnH - 12;
        closeButton = addRenderableWidget(new SleeperButton(
                panelRect.x() + panelRect.w() / 2 - btnW - 6,
                btnY, btnW, btnH,
                Component.translatable("screen.noellesroles.broadcaster.close"),
                false, button -> onClose()
        ));
        confirmButton = addRenderableWidget(new SleeperButton(
                panelRect.x() + panelRect.w() / 2 + 6,
                btnY, btnW, btnH,
                Component.translatable("screen.noellesroles.broadcaster.confirm"),
                true, button -> onConfirm()
        ));
    }

    private void onConfirm() {
        if (minecraft == null || minecraft.player == null) {
            return;
        }
        String message = messageField != null ? messageField.getValue().trim() : "";
        if (!message.isEmpty()) {
            ClientPlayNetworking.send(new BroadcasterC2SPacket(message));
        }
        BroadcasterPlayerComponent comp = BroadcasterPlayerComponent.KEY.getNullable(minecraft.player);
        if (comp != null) {
            comp.setStoredStr(message);
        }
        if (this.minecraft != null) {
            this.minecraft.setScreen(null);
        }
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && closeBtnRect != null && closeBtnRect.contains(mouseX, mouseY)) {
            onClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        if (panelRect == null) {
            computeLayout();
        }
        long nowMs = Util.getMillis();
        modalTransition.update(nowMs, SleeperModalChrome.isLowMotion());
        SleeperModalChrome.drawBackdrop(g, this.width, this.height, modalTransition);
        SleeperModalChrome.beginModalContent(g, modalTransition);
        try {
            SleeperModalChrome.drawModalFrame(
                    g, this.font, panelRect, closeBtnRect, this.title, false, mouseX, mouseY
            );

            String hint = SleeperModalChrome.truncatePlain(
                    font,
                    TrainHudChrome.cleanPlainText(Component.translatable("screen.noellesroles.broadcaster.hint")),
                    panelRect.w() - 72
            );
            NocturnalUiMotion.drawSafeString(
                    g, font, hint,
                    inputWellRect.x(),
                    panelRect.y() + SleeperModalChrome.HEADER_HEIGHT + 11,
                    SleeperModalChrome.TEXT_SECONDARY, false
            );

            int len = messageField != null ? messageField.getValue().length() : 0;
            String counter = len + "/" + MAX_BROADCAST_LEN;
            NocturnalUiMotion.drawSafeString(
                    g, font, counter,
                    inputWellRect.right() - font.width(counter),
                    panelRect.y() + SleeperModalChrome.HEADER_HEIGHT + 11,
                    SleeperModalChrome.TEXT_MUTED, false
            );

            boolean focused = messageField != null && messageField.isFocused();
            int borderHi = focused ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.BRASS_DIM;
            VectorBatch well = VectorBatch.begin(g);
            well.fillChamferGradientOctagon(
                    inputWellRect.x(), inputWellRect.y(), inputWellRect.w(), inputWellRect.h(),
                    2.5f, 0xEE050811, 0xF4080E1C);
            well.strokeChamferOctagonRing(
                    inputWellRect.x(), inputWellRect.y(), inputWellRect.w(), inputWellRect.h(),
                    2.5f, 1.0f, borderHi, focused ? SleeperModalChrome.BRASS : SleeperModalChrome.BRASS_DIM,
                    SleeperModalChrome.BRASS_DARK);
            well.end();

            super.render(g, mouseX, mouseY, delta);
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void resize(Minecraft client, int width, int height) {
        String text = messageField != null ? messageField.getValue() : "";
        super.resize(client, width, height);
        if (messageField != null) {
            messageField.setValue(text);
        }
    }

    @Override
    public void onClose() {
        if (messageField != null && minecraft != null && minecraft.getConnection() != null) {
            ClientPlayNetworking.send(new BroadcasterC2SPacket(messageField.getValue(), true));
        }
        if (this.minecraft != null) {
            this.minecraft.setScreen(null);
        } else {
            super.onClose();
        }
    }
}
