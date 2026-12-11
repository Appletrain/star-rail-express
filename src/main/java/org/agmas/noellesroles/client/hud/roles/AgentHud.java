// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.game.roles.innocence.detective.AgentPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class AgentHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.AGENT_ID, (context, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            AgentPlayerComponent detectiveComponent = AgentPlayerComponent.KEY.getNullable(client.player);
            if (detectiveComponent == null) return;
            int screenWidth = client.getWindow().getGuiScaledWidth();
            int screenHeight = client.getWindow().getGuiScaledHeight();
            int x = screenWidth - 120;
            int y = screenHeight - 30 - org.agmas.noellesroles.client.hud.CommonClientHudRenderer.BOTTOM_RIGHT_HUD_LIFT;
            Font textRenderer = client.font;
            if (detectiveComponent.cooldown > 0) {
                float cdSeconds = detectiveComponent.getCooldownSeconds();
                Component cdText = Component.translatable("hud.noellesroles.detective.cooldown",
                        String.format("%.1f", cdSeconds));
                context.drawString(textRenderer, cdText, x, y, CommonColors.RED);
            } else {
                Component readyText = Component.translatable("hud.noellesroles.detective.ready_cost");
                context.drawString(textRenderer, readyText, x, y, CommonColors.GREEN);
            }
        });
    }
}
