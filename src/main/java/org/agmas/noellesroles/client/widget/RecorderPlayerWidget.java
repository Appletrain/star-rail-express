// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.widget;

import io.wifi.starrailexpress.contract.client.PlayerSeat;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.screen.RecorderScreen;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class RecorderPlayerWidget extends Button implements PlayerSeat {
    public final RecorderScreen screen;
    public final UUID playerUuid;
    public final String playerName;
    private final ResourceLocation skinTexture;
    public boolean highlight = true;
    private final boolean hasGuessed;
    private @Nullable SleeperModalChrome.Rect clipBounds;
    private boolean keyboardFocused;
    private float hoverProgress;
    private long lastRenderMs = -1L;

    public RecorderPlayerWidget(RecorderScreen screen, int x, int y, int size,
                                UUID playerUuid, String playerName, ResourceLocation skinTexture, int index, boolean hasGuessed) {
        this(screen, x, y, SleeperModalChrome.PLAYER_CARD_W, SleeperModalChrome.PLAYER_CARD_H,
                playerUuid, playerName, skinTexture, index, hasGuessed);
    }

    public RecorderPlayerWidget(RecorderScreen screen, int x, int y, int width, int height,
                                UUID playerUuid, String playerName, ResourceLocation skinTexture, int index, boolean hasGuessed) {
        super(x, y, width, height, Component.literal(playerName != null ? playerName : ""),
                (button) -> screen.onPlayerSelected(playerUuid, playerName), DEFAULT_NARRATION);
        this.screen = screen;
        this.playerUuid = playerUuid;
        this.playerName = playerName != null ? playerName : "";
        this.skinTexture = skinTexture;
        this.hasGuessed = hasGuessed;
    }

    public boolean hasGuessed() {
        return hasGuessed;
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
        String badge = hasGuessed
                ? Component.translatable("screen.noellesroles.recorder.hasrecorded").getString()
                : Component.translatable("screen.noellesroles.modal.badge.pending").getString();
        int accent = hasGuessed ? 0xFF63C795 : (hov ? SleeperModalChrome.BRASS : 0xFF727C96);
        SleeperModalChrome.drawPlayerCard(
                context, font, getX(), getY(), getWidth(), getHeight(),
                skinTexture, playerName, badge, accent, hov, keyboardFocused, !highlight, lift
        );
    }

    public void renderHoverTooltip(GuiGraphics context, Font font, int mouseX, int mouseY) {
        if (isInsideClip(mouseX, mouseY) && this.isHovered()) {
            Component line1 = Component.literal(playerName).withStyle(ChatFormatting.GOLD);
            if (hasGuessed) {
                Component line2 = Component.translatable("screen.noellesroles.recorder.hasrecorded")
                        .withStyle(ChatFormatting.GREEN);
                context.renderTooltip(font, List.of(line1, line2), Optional.empty(), mouseX, mouseY);
            } else {
                context.renderTooltip(font, line1, mouseX, mouseY);
            }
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

    @Override public UUID seatId() { return playerUuid; }
}
