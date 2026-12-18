// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.widget;

import io.wifi.starrailexpress.contract.client.PlayerSeat;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.screen.MercenaryContractScreen;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public class MercenaryContractPlayerWidget extends Button implements PlayerSeat {
    private final MercenaryContractScreen screen;
    private final UUID playerUuid;
    private final String playerName;
    private final ResourceLocation skinTexture;
    private @Nullable SleeperModalChrome.Rect clipBounds;
    private boolean keyboardFocused;
    private float hoverProgress;
    private long lastRenderMs = -1L;

    public MercenaryContractPlayerWidget(MercenaryContractScreen screen, int x, int y, int size, UUID playerUuid,
                                         String playerName, ResourceLocation skinTexture) {
        this(screen, x, y, SleeperModalChrome.PLAYER_CARD_W, SleeperModalChrome.PLAYER_CARD_H,
                playerUuid, playerName, skinTexture);
    }

    public MercenaryContractPlayerWidget(MercenaryContractScreen screen, int x, int y, int width, int height,
                                         UUID playerUuid, String playerName, ResourceLocation skinTexture) {
        super(x, y, width, height, Component.literal(playerName != null ? playerName : ""),
                b -> screen.onPlayerSelected(playerUuid, playerName), DEFAULT_NARRATION);
        this.screen = screen;
        this.playerUuid = playerUuid;
        this.playerName = playerName != null ? playerName : "";
        this.skinTexture = skinTexture;
    }

    public UUID playerUuid() {
        return playerUuid;
    }

    public String playerName() {
        return playerName;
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
        String badge = Component.translatable("screen.noellesroles.modal.badge.contract").getString();
        int accent = hov ? SleeperModalChrome.FACTION_KILLER_COLOR : 0xFF8C6B6E;
        SleeperModalChrome.drawPlayerCard(
                context, font, getX(), getY(), getWidth(), getHeight(),
                skinTexture, playerName, badge, accent, hov, keyboardFocused, false, lift
        );
    }

    public void renderHoverTooltip(GuiGraphics context, Font font, int mouseX, int mouseY) {
        if (isInsideClip(mouseX, mouseY) && this.isHovered()) {
            context.renderTooltip(font, Component.literal(playerName), mouseX, mouseY);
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
