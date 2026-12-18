// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.game.roles.neutral.gambler.GamblerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
public class GamblerHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.GAMBLER_ID, (context, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (SREClient.isPlayerSpectator())
                return;
            GamblerPlayerComponent gamblerComponent = GamblerPlayerComponent.KEY.getNullable(client.player);
            if (gamblerComponent == null) return;
            int roleDrawLeft = gamblerComponent.drawInterval - gamblerComponent.roleDrawTimer;
            if (gamblerComponent.selectedRole != null) {
                Component readyText = Component.translatable("hud.noellesroles.gambler.selected_tip",
                        RoleUtils.getRoleName(gamblerComponent.selectedRole));
                SKILLS.line(readyText, CommonColors.GREEN);
                Component readyText2 = Component.translatable("hud.noellesroles.gambler.revolver_tip",
                        RoleUtils.getRoleName(gamblerComponent.selectedRole));
                SKILLS.above(readyText2, CommonColors.GREEN);
            }
            if (gamblerComponent.availableRoles.size() > 0) {
                Component readyText = Component.translatable("hud.noellesroles.gambler.tip",
                        Component.keybind("key.noellesroles.ability"));
                SKILLS.line(readyText, CommonColors.GREEN);
            }
            int cdSeconds = (roleDrawLeft + 19) / 20;
            Component cdText = Component.translatable("hud.noellesroles.gambler.cooldown", String.format("%d", cdSeconds));
            SKILLS.line(cdText, CommonColors.RED);
        });
    }
}
