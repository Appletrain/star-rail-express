// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.game.roles.innocence.boxer.BoxerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class BoxerHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.FIGHTER_ID, (context, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            BoxerPlayerComponent boxerComponent = BoxerPlayerComponent.KEY.getNullable(client.player);
            if (boxerComponent == null) return;
            int screenWidth = client.getWindow().getGuiScaledWidth();
            int screenHeight = client.getWindow().getGuiScaledHeight();
            int x = screenWidth - 150;
            int y = screenHeight - 30 - org.agmas.noellesroles.client.hud.CommonClientHudRenderer.BOTTOM_RIGHT_HUD_LIFT;
            Font textRenderer = client.font;
            if (boxerComponent.isInvulnerable) {
                Component activeText = Component.translatable("hud.noellesroles.boxer.active",
                        String.format("%.1f", boxerComponent.getInvulnerabilitySeconds()));
                int color = 0xFFFF00;
                context.drawString(textRenderer, activeText, x, y, color);
            } else if (boxerComponent.cooldown > 0) {
                float cdSeconds = boxerComponent.getCooldownSeconds();
                Component cdText = Component.translatable("hud.noellesroles.boxer.cooldown", String.format("%.1f", cdSeconds));
                context.drawString(textRenderer, cdText, x, y, CommonColors.RED);
            } else {
                Component readyText = Component.translatable("hud.noellesroles.boxer.ready");
                context.drawString(textRenderer, readyText, x, y, CommonColors.GREEN);
            }
        });
    }
}
