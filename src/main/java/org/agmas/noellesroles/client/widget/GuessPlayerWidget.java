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
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.screen.GuessRoleScreen;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

public class GuessPlayerWidget extends Button implements PlayerSeat {
    public final GuessRoleScreen screen;
    public final PlayerInfo player;
    private final @Nullable String rawGuessedRole;
    private @Nullable SleeperModalChrome.Rect clipBounds;
    private boolean keyboardFocused;
    private float hoverProgress;
    private long lastRenderMs = -1L;

    public GuessPlayerWidget(GuessRoleScreen screen, int x, int y, int size,
                             @NotNull PlayerInfo player, @Nullable String guessedRole) {
        this(screen, x, y, SleeperModalChrome.PLAYER_CARD_W, SleeperModalChrome.PLAYER_CARD_H, player, guessedRole);
    }

    public GuessPlayerWidget(GuessRoleScreen screen, int x, int y, int width, int height,
                             @NotNull PlayerInfo player, @Nullable String guessedRole) {
        super(x, y, width, height, Component.nullToEmpty(player.getProfile().getName()),
                (button) -> screen.onPlayerSelected(player.getProfile().getId(), player.getProfile().getName()),
                DEFAULT_NARRATION);
        this.screen = screen;
        this.player = player;
        this.rawGuessedRole = (guessedRole != null && !guessedRole.isBlank()) ? guessedRole : null;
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
        ResourceLocation skin = player.getSkin() != null
                ? player.getSkin().texture()
                : DefaultPlayerSkin.get(player.getProfile().getId()).texture();
        boolean hasNote = rawGuessedRole != null;
        String badge = hasNote
                ? rawGuessedRole
                : Component.translatable("screen.noellesroles.modal.badge.unnoted").getString();
        int accent = hasNote ? SleeperModalChrome.BRASS_HI : 0xFF6B7389;
        SleeperModalChrome.drawPlayerCard(
                context, font, getX(), getY(), getWidth(), getHeight(),
                skin, player.getProfile().getName(),
                badge, accent, hov, keyboardFocused, false, lift
        );
    }

    public void renderHoverTooltip(GuiGraphics context, Font font, int mouseX, int mouseY) {
        if (isInsideClip(mouseX, mouseY) && this.isHovered()) {
            Component line1 = Component.literal(player.getProfile().getName()).withStyle(ChatFormatting.GOLD);
            Component line2 = rawGuessedRole != null
                    ? Component.translatable("screen.noellesroles.modal.tooltip.noted", rawGuessedRole).withStyle(ChatFormatting.YELLOW)
                    : Component.translatable("screen.noellesroles.modal.tooltip.unnoted").withStyle(ChatFormatting.GRAY);
            context.renderTooltip(font, List.of(line1, line2), Optional.empty(), mouseX, mouseY);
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

    @Override public PlayerInfo seatInfo() { return player; }
}
