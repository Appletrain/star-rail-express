// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.innocence.adventurer.AdventurerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public final class AdventurerHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.ADVENTURER_ID, (context, tickCounter) -> {
            if (SREClient.isPlayerSpectator()) return;
            var player = Minecraft.getInstance().player;
            AdventurerPlayerComponent adv = ModComponents.ADVENTURER.getNullable(player);
            if (adv == null) return;
            SKILLS.line(Component.translatable("hud.noellesroles.adventurer.immunities"), 0x55FF55);
            if (adv.waypointCooldown > 0) {
                int sec = (adv.waypointCooldown + 19) / 20;
                SKILLS.line(Component.translatable("hud.noellesroles.adventurer.waypoint_cd", sec), 0xAAAAAA);
            } else {
                SKILLS.line(Component.translatable("hud.noellesroles.adventurer.waypoint_ready"), 0xFFD700);
            }
        });
    }
}
