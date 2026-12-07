// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.widget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.screen.GuessRoleScreen;
import org.jetbrains.annotations.NotNull;
import java.awt.*;
public class GuessPlayerWidget extends Button {
    public final GuessRoleScreen screen;
    public final PlayerInfo player;
    private final int size;
    private final String guessedRole;
    public GuessPlayerWidget(GuessRoleScreen screen, int x, int y, int size,
                             @NotNull PlayerInfo player, String guessedRole) {
        super(x, y, size, size + 15, Component.nullToEmpty(player.getProfile().getName()),
                (button) -> screen.onPlayerSelected(player.getProfile().getId(), player.getProfile().getName()),
                DEFAULT_NARRATION);
        this.screen = screen;
        this.player = player;
        this.size = size;
        this.guessedRole = guessedRole != null ? guessedRole : "???";
    }
    @Override protected void renderWidget(GuiGraphics context, int mouseX, int mouseY, float delta) {
        int bgColor = this.isHovered() ? new Color(100, 50, 150, 200).getRGB() : new Color(50, 25, 75, 150).getRGB();
        context.fill(getX() - 2, getY() - 2, getX() + size + 2, getY() + size + 15, bgColor);
        int borderColor = this.isHovered() ? new Color(150, 100, 200).getRGB() : new Color(75, 50, 100).getRGB();
        context.renderOutline(getX() - 2, getY() - 2, size + 4, size + 17, borderColor);
        PlayerFaceRenderer.draw(context, player.getSkin(), getX(), getY(), size);
        Font font = Minecraft.getInstance().font;
        Component roleText = Component.literal(guessedRole);
        int textWidth = font.width(roleText);
        int textX = getX() + (size - textWidth) / 2;
        int textY = getY() + size + 4;
        context.drawString(font, roleText, textX, textY, 0xFFFFFF, true);
        if (this.isHovered()) {
            drawShopSlotHighlight(context, getX(), getY(), 0);
            int nameWidth = font.width(player.getProfile().getName());
            context.renderTooltip(font, Component.nullToEmpty(player.getProfile().getName()),
                    getX() - 12 + (size - nameWidth) / 2, getY() - 2);
        }
    }
    private void drawShopSlotHighlight(GuiGraphics context, int x, int y, int z) {
        int color = new Color(150, 100, 200, 100).getRGB();
        context.fillGradient(RenderType.guiOverlay(), x, y, x + size, y + size, color, color, z);
    }
    @Override public void renderString(GuiGraphics context, Font textRenderer, int color) {
    }
}
