// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import org.agmas.noellesroles.game.roles.innocence.ayayaya.AyayayaPlayerComponent;
import org.agmas.noellesroles.packet.PostmanC2SPacket;
public class PostmanHandledScreen extends AbstractContainerScreen<PostmanScreenHandler> {
    @SuppressWarnings("unused")
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("minecraft", "textures/gui/container/hopper.png");
    private AyayayaPlayerComponent postmanComponent;
    private Button confirmButton;
    public PostmanHandledScreen(PostmanScreenHandler handler, Inventory inventory, Component title) {
        super(handler, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 133;
        this.inventoryLabelY = this.imageHeight - 94;
    }
    @Override protected void init() {
        super.init();
        this.postmanComponent = AyayayaPlayerComponent.KEY.getNullable(minecraft.player);
        int buttonWidth = 70;
        int buttonX = this.leftPos + 106;
        int buttonY = this.topPos + 32;
        this.confirmButton = Button.builder(Component.translatable("screen.noellesroles.postman.confirm"), button -> onConfirm()
        ).bounds(buttonX, buttonY, buttonWidth, 20).build();
        this.addRenderableWidget(confirmButton);
        updateButtonState();
    }
    @Override protected void renderBg(GuiGraphics context, float delta, int mouseX, int mouseY) {
        int x = (this.width - this.imageWidth) / 2;
        int y = (this.height - this.imageHeight) / 2;
        context.fill(x, y, x + this.imageWidth, y + 90, 0xC0101010);
        context.fill(x, y + 90, x + this.imageWidth, y + this.imageHeight, 0xC0202020);
        context.fill(x, y + 89, x + this.imageWidth, y + 91, 0xFF8B8B8B);
        int slotX = x + 79;
        int slotY = y + 34;
        context.fill(slotX - 1, slotY - 1, slotX + 18, slotY, 0xFF55FF55);
        context.fill(slotX - 1, slotY + 17, slotX + 18, slotY + 18, 0xFF55FF55);
        context.fill(slotX - 1, slotY, slotX, slotY + 17, 0xFF55FF55);
        context.fill(slotX + 17, slotY, slotX + 18, slotY + 17, 0xFF55FF55);
        context.fill(slotX, slotY, slotX + 17, slotY + 17, 0xFF8B8B8B);
    }
    @Override public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        this.postmanComponent = AyayayaPlayerComponent.KEY.getNullable(minecraft.player);
        if (postmanComponent == null || !postmanComponent.isDeliveryActive()) {
            this.onClose();
            return;
        }
        Component title = Component.translatable("screen.noellesroles.postman.title")
            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        context.drawString(font, title, this.leftPos + this.imageWidth / 2 - font.width(title) / 2,
            this.topPos + 6, 0xFFFFFF, true);
        String targetName = postmanComponent.targetName;
        Component targetText = Component.translatable("screen.noellesroles.postman.trade_with",Component.literal(targetName).withStyle(ChatFormatting.YELLOW)).withStyle(ChatFormatting.GRAY);
        context.drawString(font, targetText, this.leftPos + this.imageWidth / 2 - font.width(targetText) / 2,
            this.topPos + 20, 0xFFFFFF, true);
        Component slotLabel = Component.translatable("screen.general.put_item").withStyle(ChatFormatting.WHITE);
        context.drawString(font, slotLabel, this.leftPos + 80 + 8 - font.width(slotLabel) / 2, this.topPos + 55, 0xAAAAAA, true);
        boolean isReceiver = postmanComponent.isReceiver;
        boolean myConfirmed = isReceiver ? postmanComponent.targetConfirmed : postmanComponent.senderConfirmed;
        boolean otherConfirmed = isReceiver ? postmanComponent.senderConfirmed : postmanComponent.targetConfirmed;
        Component myStatus = myConfirmed ?
            Component.translatable("screen.noellesroles.postman.you_confirm").withStyle(ChatFormatting.GREEN) :
            Component.translatable("screen.noellesroles.postman.you_not_confirm").withStyle(ChatFormatting.RED);
        Component otherStatus = otherConfirmed ?
            Component.translatable("screen.noellesroles.postman.other_confirm",targetName).withStyle(ChatFormatting.GREEN) :
            Component.translatable("screen.noellesroles.postman.other_not_confirm",targetName).withStyle(ChatFormatting.RED);
        context.drawString(font, myStatus, this.leftPos + 10, this.topPos + 65, 0xFFFFFF, true);
        context.drawString(font, otherStatus, this.leftPos + 10, this.topPos + 77, 0xFFFFFF, true);
        Component hint;
        if (postmanComponent.isBothConfirmed()) {
            hint = Component.translatable("screen.noellesroles.postman.exchanging").withStyle(ChatFormatting.GREEN);
        } else { hint = Component.translatable("screen.noellesroles.postman.hint").withStyle(ChatFormatting.GRAY); }
        context.drawString(font, hint, this.leftPos + this.imageWidth / 2 - font.width(hint) / 2,
            this.topPos + this.imageHeight + 5, 0xFFFFFF, true);
        updateButtonState();
        this.renderTooltip(context, mouseX, mouseY);
    }
    private void updateButtonState() {
        if (postmanComponent == null || confirmButton == null) return;
        boolean isReceiver = postmanComponent.isReceiver;
        boolean myConfirmed = isReceiver ? postmanComponent.targetConfirmed : postmanComponent.senderConfirmed;
        boolean bothConfirmed = postmanComponent.isBothConfirmed();
        confirmButton.active = !myConfirmed && !bothConfirmed;
        if (myConfirmed) {
            confirmButton.setMessage(Component.translatable("screen.noellesroles.postman.confirmed").withStyle(ChatFormatting.GRAY));
        } else { confirmButton.setMessage(Component.translatable("screen.noellesroles.postman.confirm")); }
    }
    private void onConfirm() {
        if (postmanComponent != null && postmanComponent.deliveryTarget != null) {
            ClientPlayNetworking.send(new PostmanC2SPacket(PostmanC2SPacket.Action.CONFIRM, postmanComponent.deliveryTarget
            ));
        } else if (menu.getTargetPlayerUuid() != null) {
            ClientPlayNetworking.send(new PostmanC2SPacket(PostmanC2SPacket.Action.CONFIRM, menu.getTargetPlayerUuid()
            ));
        }
        updateButtonState();
    }
    @Override public void containerTick() {
        super.containerTick();
        this.postmanComponent = AyayayaPlayerComponent.KEY.getNullable(minecraft.player);
        updateButtonState();
        if (postmanComponent != null && !postmanComponent.isDeliveryActive()) { this.onClose(); }
    }
    @Override public boolean isPauseScreen() { return false; }
}
