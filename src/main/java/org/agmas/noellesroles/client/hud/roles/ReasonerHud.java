// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.neutral.reasoner.ReasonerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public final class ReasonerHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.REASONER_ID, (context, tickCounter) -> {
            if (SREClient.isPlayerSpectator()) return;
            var player = Minecraft.getInstance().player;
            ReasonerPlayerComponent comp = ModComponents.REASONER.getNullable(player);
            if (comp == null) return;
            int solved = comp.getSolvedCount();
            if (!comp.isCompassGiven()) {
                int remainTicks = comp.getCompassRemainingTicks();
                int secs = (int) Math.ceil(remainTicks / 20.0f);
                SKILLS.above(Component.translatable("hud.noellesroles.reasoner.compass", secs), 0xFF7FD4E0);
            }
            SKILLS.above(Component.translatable("hud.noellesroles.reasoner.progress", solved, 5), 0xFFD4B25C);
        });
    }
}
