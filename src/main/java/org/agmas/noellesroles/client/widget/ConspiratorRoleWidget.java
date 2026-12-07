// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.widget;
import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.screen.ConspiratorScreen;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import java.awt.*;
public class ConspiratorRoleWidget extends Button {
    public final ConspiratorScreen screen;
    public final SRERole role;
    private final int buttonWidth;
    private final int buttonHeight;
    public ConspiratorRoleWidget(ConspiratorScreen screen, int x, int y, int width, int height,
            @NotNull SRERole role, int index) {
        super(x, y, width, height,
                ((role == null) ? Component.translatable("announcement.star.role.null") : RoleUtils.getRoleName(role)),
                (button) -> screen.onRoleSelected(role), DEFAULT_NARRATION);
        this.screen = screen;
        this.role = role;
        this.buttonWidth = width;
        this.buttonHeight = height;
    }
    @Override protected void renderWidget(GuiGraphics context, int mouseX, int mouseY, float delta) {
        Font textRenderer = Minecraft.getInstance().font;
        Color roleColor = Color.WHITE;
        if (role != null) { roleColor = new Color(role.color()); }
        int bgAlpha = this.isHovered() ? 200 : 150;
        Color bgColor = new Color(Math.max(0, roleColor.getRed() / 3), Math.max(0, roleColor.getGreen() / 3),
                Math.max(0, roleColor.getBlue() / 3), bgAlpha);
        context.fill(getX(), getY(), getX() + buttonWidth, getY() + buttonHeight, bgColor.getRGB());
        Color borderColor = this.isHovered()
                ? new Color(Math.min(255, roleColor.getRed() + 50), Math.min(255, roleColor.getGreen() + 50),
                        Math.min(255, roleColor.getBlue() + 50))
                : roleColor;
        context.renderOutline(getX(), getY(), buttonWidth, buttonHeight, borderColor.getRGB());
        Component roleName = Component.translatable("announcement.star.role.null");
        if (role != null) { roleName = RoleUtils.getRoleName(role); }
        int textWidth = textRenderer.width(roleName);
        int textX = getX() + (buttonWidth - textWidth) / 2;
        int textY = getY() + (buttonHeight - 8) / 2;
        context.drawString(textRenderer, roleName, textX, textY, roleColor.getRGB());
        if (this.isHovered()) { drawSlotHighlight(context, getX(), getY()); }
    }
    private void drawSlotHighlight(GuiGraphics context, int x, int y) {
        Color roleColor = Color.WHITE;
        if (role != null)
            roleColor = new Color(role.color());
        int color = new Color(roleColor.getRed(), roleColor.getGreen(), roleColor.getBlue(), 80).getRGB();
        context.fillGradient(RenderType.guiOverlay(), x, y, x + buttonWidth, y + buttonHeight, color, color, 0);
    }
    @Override public void renderString(GuiGraphics context, Font textRenderer, int color) {
    }
}
