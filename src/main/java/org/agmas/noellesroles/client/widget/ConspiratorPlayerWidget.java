// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.widget;

import io.wifi.starrailexpress.contract.client.PlayerSeat;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.screen.ConspiratorScreen;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class ConspiratorPlayerWidget extends Button implements PlayerSeat {
    public final ConspiratorScreen screen;
    public final AbstractClientPlayer player;
    public boolean highlight = true;
    private @Nullable SleeperModalChrome.Rect clipBounds;
    private boolean keyboardFocused;
    private float hoverProgress;
    private long lastRenderMs = -1L;

    public ConspiratorPlayerWidget(ConspiratorScreen screen, int x, int y, int size,
                                   @NotNull AbstractClientPlayer player, int index) {
        this(screen, x, y, SleeperModalChrome.PLAYER_CARD_W, SleeperModalChrome.PLAYER_CARD_H, player, index);
    }

    public ConspiratorPlayerWidget(ConspiratorScreen screen, int x, int y, int width, int height,
                                   @NotNull AbstractClientPlayer player, int index) {
        super(x, y, width, height, player.getName(),
                (button) -> screen.onPlayerSelected(player.getUUID(), player.getName().getString()), DEFAULT_NARRATION);
        this.screen = screen;
        this.player = player;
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
        float lift = SleeperModalChrome.isLowMotion() ? 0.0f : hoverProgress * 2.0f;
        Font font = Minecraft.getInstance().font;
        String badge = Component.translatable("screen.noellesroles.modal.badge.target").getString();
        int badgeColor = hov ? SleeperModalChrome.BRASS_HI : 0xFF77829B;
        SleeperModalChrome.drawPlayerCard(
                context, font, getX(), getY(), getWidth(), getHeight(),
                player.getSkin().texture(), player.getName().getString(),
                badge, badgeColor, hov, keyboardFocused, !highlight, lift
        );
    }

    public void renderHoverTooltip(GuiGraphics context, Font font, int mouseX, int mouseY) {
        if (isInsideClip(mouseX, mouseY) && this.isHovered()) {
            context.renderTooltip(font, player.getName(), mouseX, mouseY);
        }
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

    @Override public AbstractClientPlayer seatEntity() { return player; }
}
