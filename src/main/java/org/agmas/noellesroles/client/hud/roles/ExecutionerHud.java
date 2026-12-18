// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.game.roles.killer.executioner.ExecutionerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public abstract class ExecutionerHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.EXECUTIONER_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            final LocalPlayer player = client.player;
            ExecutionerPlayerComponent component = ExecutionerPlayerComponent.KEY.getNullable(player);
            if (component == null) return;
            if (component.targetSelected && component.target != null) {
                var info = client.player.connection.getPlayerInfo(component.target);
                if (info != null) {
                    Component targetText = Component.translatable("hud.executioner.target",
                            info.getProfile().getName()).withStyle(ChatFormatting.GOLD);
                    SKILLS.line(targetText, 0xFFAA00, info.getSkin().texture());
                }
            } else {
                Component waitingText = Component.translatable("hud.executioner.no_target").withStyle(ChatFormatting.GRAY);
                SKILLS.line(waitingText, CommonColors.GRAY);
            }
        });
    }
}
