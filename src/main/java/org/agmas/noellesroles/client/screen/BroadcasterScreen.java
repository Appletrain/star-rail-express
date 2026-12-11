// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.roles.innocence.broadcaster.BroadcasterPlayerComponent;
import org.agmas.noellesroles.packet.BroadcasterC2SPacket;
@Environment(EnvType.CLIENT)
public class BroadcasterScreen extends Screen {
    private EditBox messageField;
    private Button confirmButton;
    private Button closeButton;
    @SuppressWarnings("unused")
    private int remainingUses = 0;
    public BroadcasterScreen() { super(Component.translatable("screen.noellesroles.broadcaster.title")); }
    @Override protected void init() {
        super.init();
        String stored_str = null;
        if (minecraft != null && minecraft.player != null) {
            BroadcasterPlayerComponent comp = BroadcasterPlayerComponent.KEY.getNullable(minecraft.player);
            if (comp != null)
                stored_str = comp.getStoredStr();
        }
        int fieldWidth = 300;
        int fieldHeight = 20;
        int fieldX = (width - fieldWidth) / 2;
        int fieldY = height / 2 - 10;
        messageField = new EditBox(font, fieldX, fieldY, fieldWidth, fieldHeight,
                Component.translatable("screen.noellesroles.broadcaster.message"));
        messageField.setValue(stored_str != null ? stored_str : "");
        messageField.setMaxLength(200);
        messageField.setHint(Component.translatable("screen.noellesroles.broadcaster.placeholder")
                .withStyle(ChatFormatting.GRAY));
        addWidget(messageField);
        setInitialFocus(messageField);
        {
            int buttonWidth = 100;
            int buttonHeight = 20;
            int buttonX = (width) / 2 + 8;
            int buttonY = fieldY + fieldHeight + 10;
            confirmButton = Button.builder(Component.translatable("screen.noellesroles.broadcaster.confirm"),
                    button -> onConfirm()).bounds(buttonX, buttonY, buttonWidth, buttonHeight).build();
            addRenderableWidget(confirmButton);
        }
        {
            int buttonWidth = 100;
            int buttonHeight = 20;
            int buttonX = (width) / 2 - buttonWidth - 8;
            int buttonY = fieldY + fieldHeight + 10;
            closeButton = Button.builder(Component.translatable("screen.noellesroles.broadcaster.close"), button -> onClose())
                    .bounds(buttonX, buttonY, buttonWidth, buttonHeight).build();
            addRenderableWidget(closeButton);
        }
    }
    private void onConfirm() {
        if (minecraft == null || minecraft.player == null)
            return;
        String message = messageField != null ? messageField.getValue().trim() : "";
        if (!message.isEmpty()) { ClientPlayNetworking.send(new BroadcasterC2SPacket(message)); }
        BroadcasterPlayerComponent comp = BroadcasterPlayerComponent.KEY.getNullable(minecraft.player);
        if (comp != null) { comp.setStoredStr(message); }
        if (this.minecraft != null)
            this.minecraft.setScreen((Screen) null);
    }
    @Override public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        Component title = Component.translatable("screen.noellesroles.broadcaster.title")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
        context.drawCenteredString(font, title, width / 2, 40, 0xFFFFFF);
        Component hint = Component.translatable("screen.noellesroles.broadcaster.hint").withStyle(ChatFormatting.GRAY);
        context.drawCenteredString(font, hint, width / 2, height / 2 - 30, 0x888888);
        if (messageField != null) {
            messageField.render(context, mouseX, mouseY, delta);
        }
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void resize(Minecraft client, int width, int height) {
        String text = messageField != null ? messageField.getValue() : "";
        super.resize(client, width, height);
        if (messageField != null) {
            messageField.setValue(text);
        }
    }
    @Override public void onClose() {
        if (messageField != null) { ClientPlayNetworking.send(new BroadcasterC2SPacket(messageField.getValue(), true)); }
        if (this.minecraft != null) {
            this.minecraft.setScreen((Screen) null);
        } else {
            super.onClose();
        }
    }
}
