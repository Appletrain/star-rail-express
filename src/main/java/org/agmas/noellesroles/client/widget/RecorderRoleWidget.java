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
import org.agmas.noellesroles.client.screen.RecorderScreen;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;

public class RecorderRoleWidget extends Button {
    public final RecorderScreen screen;
    public final SRERole role;
    private @Nullable SleeperModalChrome.Rect clipBounds;
    private boolean keyboardFocused;
    private float hoverProgress;
    private long lastRenderMs = -1L;

    public RecorderRoleWidget(RecorderScreen screen, int x, int y, int width, int height, SRERole role, int index) {
        super(x, y, width, height, getRoleName(role), (button) -> screen.onRoleSelected(role), DEFAULT_NARRATION);
        this.screen = screen;
        this.role = role;
    }

    private static Component getRoleName(SRERole role) {
        return role == null ? Component.translatable("screen.noellesroles.modal.role_clear") : RoleUtils.getRoleName(role);
    }

    public void setClipBounds(@Nullable SleeperModalChrome.Rect clipBounds) {
        this.clipBounds = clipBounds;
    }

    public void setKeyboardFocused(boolean keyboardFocused) {
        this.keyboardFocused = keyboardFocused;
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
        SleeperModalChrome.drawRoleStubCard(
                context, font, getX(), getY(), getWidth(), getHeight(),
                role, getRoleName(role), hov, keyboardFocused, hoverProgress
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
