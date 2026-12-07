// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.widget;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.util.ShopEntry;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.roles.neutral.amon.AmonPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.AmonSelectTargetC2SPacket;
import org.jetbrains.annotations.NotNull;
import java.awt.*;
@Environment(EnvType.CLIENT)
public class AmonPlayerWidget extends Button {
    public final LimitedInventoryScreen screen;
    public final PlayerInfo targetPlayer;
    public AmonPlayerWidget(LimitedInventoryScreen screen, int x, int y, @NotNull PlayerInfo targetPlayer) {
        super(x, y, 16, 16, Component.literal(targetPlayer.getProfile().getName()), (button) -> {
            AbstractClientPlayer player = Minecraft.getInstance().player;
            if (player != null && !player.hasEffect(ModEffects.SAFE_TIME)) {
                ClientPlayNetworking.send(new AmonSelectTargetC2SPacket(targetPlayer.getProfile().getId()));
            }
        }, DEFAULT_NARRATION);
        this.screen = screen;
        this.targetPlayer = targetPlayer;
    }
    @Override protected void renderWidget(GuiGraphics context, int mouseX, int mouseY, float delta) {
        AbstractClientPlayer player = Minecraft.getInstance().player;
        if (player == null || targetPlayer == null) return;
        AmonPlayerComponent comp = AmonPlayerComponent.KEY.getNullable(player);
        if (comp == null) return;
        var skin = targetPlayer.getSkin();
        var font = Minecraft.getInstance().font;
        if (skin == null || skin.texture() == null || font == null) return;
        boolean possessed = comp.clientPossessTarget != null
                && comp.clientPossessTarget.equals(targetPlayer.getProfile().getId());
        super.renderWidget(context, mouseX, mouseY, delta);
        context.blitSprite(ShopEntry.Type.WEAPON.getTexture(), this.getX() - 7, this.getY() - 7, 30, 30);
        PlayerFaceRenderer.draw(context, skin.texture(), this.getX(), this.getY(), 16);
        if (possessed) { context.renderOutline(this.getX() - 1, this.getY() - 1, 18, 18, Color.RED.getRGB()); }
        if (this.isHovered()) {
            context.renderTooltip(font, Component.nullToEmpty(targetPlayer.getProfile().getName()),
                    this.getX() - 4 - font.width(targetPlayer.getProfile().getName()) / 2,
                    this.getY() - 9);
        }
    }
    @Override public void renderString(GuiGraphics context, Font textRenderer, int color) {
    }
}
