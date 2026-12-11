// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.game.roles.innocence.great_detective.GreatDetectivePlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class GreatDetectiveHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.GREAT_DETECTIVE_ID, (context, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            GreatDetectivePlayerComponent detectiveComponent = GreatDetectivePlayerComponent.KEY.getNullable(client.player);
            if (detectiveComponent == null) return;
            int screenWidth = client.getWindow().getGuiScaledWidth();
            int screenHeight = client.getWindow().getGuiScaledHeight();
            int x = screenWidth - 10;
            int y = screenHeight - 20 - org.agmas.noellesroles.client.hud.CommonClientHudRenderer.BOTTOM_RIGHT_HUD_LIFT;
            Font font = client.font;
            if (detectiveComponent.isInCooldown()) {
                long time = detectiveComponent.getCooldownLeftTime();
                float cdSeconds = time / 20;
                Component cdText = Component.translatable("hud.noellesroles.great_detective.cooldown",
                        String.format("%.1f", cdSeconds));
                context.drawString(font, cdText, x - font.width(cdText), y, CommonColors.RED);
            } else {
                Component readyText = Component.translatable("hud.noellesroles.great_detective.ready");
                context.drawString(font, readyText, x - font.width(readyText), y, CommonColors.GREEN);
            }
        });
    }
}
