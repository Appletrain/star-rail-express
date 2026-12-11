// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.widget;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.screen.ConspiratorScreen;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;

public class ConspiratorRoleWidget extends Button {
    public final @Nullable ConspiratorScreen screen;
    public final @Nullable SRERole role;
    private @Nullable SleeperModalChrome.Rect clipBounds;
    private boolean keyboardFocused;
    private boolean selectedMark;
    private float hoverProgress;
    private long lastRenderMs = -1L;

    public ConspiratorRoleWidget(@Nullable ConspiratorScreen screen, int x, int y, int width, int height,
                                 @Nullable SRERole role, int index) {
        super(x, y, width, height,
                role == null ? Component.translatable("screen.noellesroles.modal.role_clear") : RoleUtils.getRoleName(role),
                (button) -> {
                    if (screen != null) {
                        screen.onRoleSelected(role);
                    }
                },
                DEFAULT_NARRATION);
        this.screen = screen;
        this.role = role;
    }

    public void setClipBounds(@Nullable SleeperModalChrome.Rect clipBounds) {
        this.clipBounds = clipBounds;
    }

    public void setKeyboardFocused(boolean keyboardFocused) {
        this.keyboardFocused = keyboardFocused;
    }

    public void setSelectedMark(boolean selectedMark) {
        this.selectedMark = selectedMark;
    }

    public boolean isInsideClip(double mx, double my) {
        return clipBounds == null || clipBounds.contains(mx, my);
    }

    @Override
    public boolean isMouseOver(double mouseX, double mouseY) {
        return isInsideClip(mouseX, mouseY) && super.isMouseOver(mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!isInsideClip(mouseX, mouseY)) {
            return false;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void renderWidget(GuiGraphics context, int mouseX, int mouseY, float delta) {
        boolean hov = (isInsideClip(mouseX, mouseY) && this.isHovered()) || keyboardFocused;
        stepHover(hov);
        Font font = Minecraft.getInstance().font;
        Component label = role == null
                ? Component.translatable("screen.noellesroles.modal.role_clear")
                : RoleUtils.getRoleName(role);
        SleeperModalChrome.drawRoleStubCard(
                context, font, getX(), getY(), getWidth(), getHeight(),
                role, label, hov, selectedMark || keyboardFocused, hoverProgress
        );
    }

    private void stepHover(boolean hoveredNow) {
        long now = Util.getMillis();
        float target = hoveredNow ? 1.0f : 0.0f;
        if (SleeperModalChrome.isLowMotion() || lastRenderMs < 0L) {
            hoverProgress = target;
            lastRenderMs = now;
            return;
        }
        float dt = Mth.clamp((now - lastRenderMs) / 1000.0f, 0.0f, 0.1f);
        lastRenderMs = now;
        hoverProgress = Mth.lerp(1.0f - (float) Math.exp(-20.0f * dt), hoverProgress, target);
    }

    @Override
    public void renderString(GuiGraphics context, Font textRenderer, int color) {
    }
}
