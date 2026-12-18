// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.game.roles.innocence.detective.AgentPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class AgentHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.AGENT_ID, (context, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            AgentPlayerComponent detectiveComponent = AgentPlayerComponent.KEY.getNullable(client.player);
            if (detectiveComponent == null) return;
            if (detectiveComponent.cooldown > 0) {
                float cdSeconds = detectiveComponent.getCooldownSeconds();
                Component cdText = Component.translatable("hud.noellesroles.detective.cooldown",
                        String.format("%.1f", cdSeconds));
                SKILLS.line(cdText, CommonColors.RED);
            } else {
                Component readyText = Component.translatable("hud.noellesroles.detective.ready_cost");
                SKILLS.line(readyText, CommonColors.GREEN);
            }
        });
    }
}
