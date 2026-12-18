// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.game.roles.innocence.boxer.BoxerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class BoxerHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.FIGHTER_ID, (context, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            BoxerPlayerComponent boxerComponent = BoxerPlayerComponent.KEY.getNullable(client.player);
            if (boxerComponent == null) return;
            if (boxerComponent.isInvulnerable) {
                Component activeText = Component.translatable("hud.noellesroles.boxer.active",
                        String.format("%.1f", boxerComponent.getInvulnerabilitySeconds()));
                int color = 0xFFFF00;
                SKILLS.line(activeText, color);
            } else if (boxerComponent.cooldown > 0) {
                float cdSeconds = boxerComponent.getCooldownSeconds();
                Component cdText = Component.translatable("hud.noellesroles.boxer.cooldown", String.format("%.1f", cdSeconds));
                SKILLS.line(cdText, CommonColors.RED);
            } else {
                Component readyText = Component.translatable("hud.noellesroles.boxer.ready");
                SKILLS.line(readyText, CommonColors.GREEN);
            }
        });
    }
}
