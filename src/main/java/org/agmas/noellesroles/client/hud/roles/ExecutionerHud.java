// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.game.roles.killer.executioner.ExecutionerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public abstract class ExecutionerHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.EXECUTIONER_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            final Font renderer = client.font;
            final LocalPlayer player = client.player;
            ExecutionerPlayerComponent component = ExecutionerPlayerComponent.KEY.getNullable(player);
            if (component == null) return;
            context.pose().pushPose();
            int screenWidth = context.guiWidth();
            int screenHeight = context.guiHeight();
            int yOffset = screenHeight - 28 - org.agmas.noellesroles.client.hud.CommonClientHudRenderer.BOTTOM_RIGHT_HUD_LIFT;
            int xOffset = screenWidth - 180;
            if (component.targetSelected && component.target != null) {
                var info = client.player.connection.getPlayerInfo(component.target);
                if (info != null) {
                    context.drawPlayerFace(info.getSkin().texture(), xOffset, yOffset, 12);
                    Component targetText = Component.translatable("hud.executioner.target",
                            info.getProfile().getName()).withStyle(ChatFormatting.GOLD);
                    context.drawString(renderer, targetText, xOffset + 16, yOffset + 2, 0xFFAA00);
                }
            } else {
                Component waitingText = Component.translatable("hud.executioner.no_target").withStyle(ChatFormatting.GRAY);
                context.drawString(renderer, waitingText, xOffset, yOffset, CommonColors.GRAY);
            }
            context.pose().popPose();
        });
    }
}
