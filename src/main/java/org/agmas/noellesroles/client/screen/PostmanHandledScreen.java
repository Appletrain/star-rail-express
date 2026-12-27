// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.SleeperButton;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.gui.screen.MinigameUI;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.agmas.noellesroles.game.roles.innocence.ayayaya.AyayayaPlayerComponent;
import org.agmas.noellesroles.packet.PostmanC2SPacket;

public class PostmanHandledScreen extends AbstractContainerScreen<PostmanScreenHandler> {
    private AyayayaPlayerComponent postmanComponent;
    private Button confirmButton;

    public PostmanHandledScreen(PostmanScreenHandler handler, Inventory inventory, Component title) {
        super(handler, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 133;
        this.inventoryLabelY = -9999;
        this.titleLabelY = -9999;
    }

    @Override
    protected void init() {
        super.init();
        this.inventoryLabelY = -9999;
        this.titleLabelY = -9999;
        if (minecraft != null && minecraft.player != null) {
            this.postmanComponent = AyayayaPlayerComponent.KEY.getNullable(minecraft.player);
        }
        int buttonWidth = 66;
        int buttonX = this.leftPos + 104;
        int buttonY = this.topPos + 33;
        this.confirmButton = new SleeperButton(
                buttonX, buttonY, buttonWidth, 18,
                Component.translatable("screen.noellesroles.postman.confirm"),
                true, button -> onConfirm()
        );
        this.addRenderableWidget(confirmButton);
        updateButtonState();
    }

    @Override
    public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
        SleeperModalChrome.drawBackdrop(context, this.width, this.height, 1.0f);
    }

    @Override
    protected void renderLabels(GuiGraphics context, int mouseX, int mouseY) {
        // Labels rendered cleanly in render() with NocturnalUiMotion.drawSafeString.
    }

    @Override
    protected void renderBg(GuiGraphics g, float delta, int mouseX, int mouseY) {
        int x = this.leftPos - 8;
        int y = this.topPos - 6;
        int w = this.imageWidth + 16;
        int h = this.imageHeight + 22;
        MinigameUI.panel(g, x, y, x + w, y + h, 22, false);
        MinigameUI.drawWell(g, this.leftPos + 2, this.topPos + 28, this.imageWidth - 4, 60);
        MinigameUI.drawWell(g, this.leftPos + 4, this.topPos + 92, this.imageWidth - 8, 24);

        for (Slot slot : this.menu.slots) {
            int sx = this.leftPos + slot.x - 1;
            int sy = this.topPos + slot.y - 1;
            boolean primaryParcel = slot.y < 80;
            g.fill(sx, sy, sx + 18, sy + 18, primaryParcel ? 0xEE13203A : 0xCC060A14);
            g.renderOutline(sx, sy, 18, 18, primaryParcel ? SleeperModalChrome.BRASS_HI : 0x888A6A35);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        if (minecraft == null || minecraft.player == null) {
            return;
        }
        this.postmanComponent = AyayayaPlayerComponent.KEY.getNullable(minecraft.player);
        boolean synced = hasMatchingDelivery();
        if (!synced && menu.getTargetPlayerUuid() == null) return;

        Component hdr = Component.translatable("screen.noellesroles.postman.title");
        MinigameUI.drawHeaderTitle(g, this.font, hdr, this.leftPos - 8, this.topPos - 6, this.imageWidth + 16, 22);

        String targetName = synced && postmanComponent.targetName != null && !postmanComponent.targetName.isEmpty()
                ? postmanComponent.targetName
                : menu.getInitialPartnerName();
        String targetStr = TrainHudChrome.cleanPlainText(
                Component.translatable("screen.noellesroles.postman.trade_with", targetName));
        NocturnalUiMotion.drawSafeString(
                g, this.font, targetStr,
                this.leftPos + (this.imageWidth - this.font.width(targetStr)) / 2,
                this.topPos + 18, SleeperModalChrome.TEXT_SECONDARY, false
        );

        String slotLabel = TrainHudChrome.cleanPlainText(Component.translatable("screen.general.put_item"));
        NocturnalUiMotion.drawSafeString(
                g, this.font, slotLabel,
                this.leftPos + 88 - this.font.width(slotLabel) / 2,
                this.topPos + 54, SleeperModalChrome.TEXT_MUTED, false
        );

        boolean isReceiver = synced ? postmanComponent.isReceiver : menu.isInitialReceiver();
        boolean myConfirmed = synced && (isReceiver ? postmanComponent.targetConfirmed : postmanComponent.senderConfirmed);
        boolean otherConfirmed = synced && (isReceiver ? postmanComponent.senderConfirmed : postmanComponent.targetConfirmed);
        boolean bothConfirmed = synced && postmanComponent.isBothConfirmed();

        String myStr = TrainHudChrome.cleanPlainText(myConfirmed
                ? Component.translatable("screen.noellesroles.postman.you_confirm")
                : Component.translatable("screen.noellesroles.postman.you_not_confirm"));
        String otherStr = TrainHudChrome.cleanPlainText(otherConfirmed
                ? Component.translatable("screen.noellesroles.postman.other_confirm", targetName)
                : Component.translatable("screen.noellesroles.postman.other_not_confirm", targetName));

        NocturnalUiMotion.drawSafeString(g, this.font, myStr, this.leftPos + 8, this.topPos + 65,
                myConfirmed ? MinigameUI.GREEN : SleeperModalChrome.TEXT_DANGER_SOFT, false);
        NocturnalUiMotion.drawSafeString(g, this.font, otherStr, this.leftPos + 8, this.topPos + 76,
                otherConfirmed ? MinigameUI.GREEN : SleeperModalChrome.TEXT_DANGER_SOFT, false);

        String hintStr = TrainHudChrome.cleanPlainText(bothConfirmed
                ? Component.translatable("screen.noellesroles.postman.exchanging")
                : Component.translatable("screen.noellesroles.postman.hint"));
        String fitHint = SleeperModalChrome.truncatePlain(this.font, hintStr, this.imageWidth);
        NocturnalUiMotion.drawSafeString(
                g, this.font, fitHint,
                this.leftPos + (this.imageWidth - this.font.width(fitHint)) / 2,
                this.topPos + this.imageHeight + 2,
                bothConfirmed ? MinigameUI.GREEN : SleeperModalChrome.TEXT_MUTED, false
        );

        updateButtonState();
        this.renderTooltip(g, mouseX, mouseY);
    }

    private boolean hasMatchingDelivery() {
        return postmanComponent != null && postmanComponent.isDeliveryActive()
                && postmanComponent.deliveryTarget.equals(menu.getTargetPlayerUuid());
    }

    private void updateButtonState() {
        if (confirmButton == null) return;
        if (menu.getTargetPlayerUuid() == null) {
            confirmButton.active = false;
            return;
        }
        boolean synced = hasMatchingDelivery();
        boolean isReceiver = synced ? postmanComponent.isReceiver : menu.isInitialReceiver();
        boolean myConfirmed = synced && (isReceiver ? postmanComponent.targetConfirmed : postmanComponent.senderConfirmed);
        boolean bothConfirmed = synced && postmanComponent.isBothConfirmed();
        confirmButton.active = !myConfirmed && !bothConfirmed;
        if (myConfirmed) {
            confirmButton.setMessage(Component.translatable("screen.noellesroles.postman.confirmed"));
        } else {
            confirmButton.setMessage(Component.translatable("screen.noellesroles.postman.confirm"));
        }
    }

    private void onConfirm() {
        if (menu.getTargetPlayerUuid() == null) return;
        ClientPlayNetworking.send(new PostmanC2SPacket(PostmanC2SPacket.Action.CONFIRM, menu.getTargetPlayerUuid()));
        updateButtonState();
    }

    @Override
    public void containerTick() {
        super.containerTick();
        if (minecraft != null && minecraft.player != null) {
            this.postmanComponent = AyayayaPlayerComponent.KEY.getNullable(minecraft.player);
        }
        // Server stillValid() owns container closure so delayed sparse-slot sync never auto-closes the screen.
        updateButtonState();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
