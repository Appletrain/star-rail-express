// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.packet.MovingPlatformConfigC2SPacket;
import org.jetbrains.annotations.NotNull;
@Environment(EnvType.CLIENT)
public class MovingPlatformConfigScreen extends Screen {
    private final BlockPos blockPos;
    private final int currentDistance;
    private final double currentSpeed;
    private final double currentCollisionSize;
    private EditBox distanceInput;
    private EditBox speedInput;
    private EditBox collisionInput;
    private Button saveButton;
    public MovingPlatformConfigScreen(BlockPos blockPos, int distance, double speed, double collisionSize) {
        super(Component.translatable("screen.noellesroles.moving_platform.title"));
        this.blockPos = blockPos;
        this.currentDistance = distance;
        this.currentSpeed = speed;
        this.currentCollisionSize = collisionSize;
    }
    @Override protected void init() {
        super.init();
        int centerX = width / 2;
        int startY = height / 2 - 60;
        distanceInput = new EditBox(font, centerX - 80, startY, 60, 20, Component.translatable("screen.noellesroles.moving_platform.distance_input"));
        distanceInput.setValue(String.valueOf(currentDistance));
        addRenderableWidget(distanceInput);
        speedInput = new EditBox(font, centerX - 80, startY + 30, 60, 20, Component.translatable("screen.noellesroles.moving_platform.speed_input"));
        speedInput.setValue(String.valueOf(currentSpeed));
        addRenderableWidget(speedInput);
        collisionInput = new EditBox(font, centerX - 80, startY + 60, 60, 20, Component.translatable("screen.noellesroles.moving_platform.collision_input"));
        collisionInput.setValue(String.valueOf(currentCollisionSize));
        addRenderableWidget(collisionInput);
        saveButton = Button.builder(Component.translatable("screen.noellesroles.moving_platform.save"), btn -> saveConfig())
                .bounds(centerX - 30, startY + 90, 60, 20).build();
        addRenderableWidget(saveButton);
    }
    private void saveConfig() {
        int distance;
        double speed, collisionSize;
        try {
            distance = Integer.parseInt(distanceInput.getValue());
            speed = Double.parseDouble(speedInput.getValue());
            collisionSize = Double.parseDouble(collisionInput.getValue());
        } catch (NumberFormatException e) { return; }
        distance = Math.clamp(distance, 1, 50);
        speed = Math.clamp(speed, 0.01, 1.0);
        collisionSize = Math.clamp(collisionSize, 0.5, 3.0);
        ClientPlayNetworking.send(new MovingPlatformConfigC2SPacket(blockPos, distance, speed, collisionSize));
        Minecraft.getInstance().setScreen(null);
    }
    @Override public void render(@NotNull GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        int centerX = width / 2;
        int startY = height / 2 - 60;
        g.drawCenteredString(font, title, centerX, startY - 20, 0xFFFFFF);
        g.drawString(font, Component.translatable("screen.noellesroles.moving_platform.distance").getString(), centerX - 80, startY - 12, 0xAAAAAA);
        g.drawString(font, Component.translatable("screen.noellesroles.moving_platform.unit_block").getString(), centerX - 14, startY + 6, 0x888888);
        g.drawString(font, Component.translatable("screen.noellesroles.moving_platform.speed").getString(), centerX - 80, startY + 18, 0xAAAAAA);
        g.drawString(font, Component.translatable("screen.noellesroles.moving_platform.collision").getString(), centerX - 80, startY + 48, 0xAAAAAA);
    }
    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (Minecraft.getInstance().options.keyInventory.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
