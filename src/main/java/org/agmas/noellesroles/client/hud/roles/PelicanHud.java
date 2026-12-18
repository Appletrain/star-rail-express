// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class PelicanHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.PELICAN_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || SREClient.isPlayerSpectator())
                return;
            PelicanPlayerComponent comp = PelicanPlayerComponent.KEY.maybePeek(client.player).orElse(null);
            if (comp == null) return;
            if (comp.cooldownTicks > 0) {
                SKILLS.line(Component.translatable("tip.noellesroles.cooldown", comp.cooldownTicks / 20), 0xFF5555);
            }
            SKILLS.line(Component.translatable("hud.noellesroles.pelican.progress",
                    comp.eatenCount, comp.requiredEaten), ModRoles.PELICAN.color());
        });
    }
}
