// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.game.roles.innocence.great_detective.GreatDetectivePlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class GreatDetectiveHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.GREAT_DETECTIVE_ID, (context, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            GreatDetectivePlayerComponent detectiveComponent = GreatDetectivePlayerComponent.KEY.getNullable(client.player);
            if (detectiveComponent == null) return;
            if (detectiveComponent.isInCooldown()) {
                long time = detectiveComponent.getCooldownLeftTime();
                float cdSeconds = time / 20;
                Component cdText = Component.translatable("hud.noellesroles.great_detective.cooldown",
                        String.format("%.1f", cdSeconds));
                SKILLS.line(cdText, CommonColors.RED);
            } else {
                Component readyText = Component.translatable("hud.noellesroles.great_detective.ready");
                SKILLS.line(readyText, CommonColors.GREEN);
            }
        });
    }
}
