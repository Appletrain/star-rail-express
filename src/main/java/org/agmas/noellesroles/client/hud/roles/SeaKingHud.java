// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.role.ModRoles;
public class SeaKingHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.SEA_KING_ID, (guiGraphics, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (SREClient.gameComponent == null) { return; }
            if (!SREClient.isPlayerAliveAndInSurvival()) { return; }
            SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.get(client.player);
            if (ability == null) { return; }
            if (ability.cooldown > 0) {
                int seconds = (ability.cooldown + 19) / 20;
                Component cooldownText = Component.translatable("hud.noellesroles.sea_king.skill_cooldown", seconds)
                        .withStyle(ChatFormatting.RED);
                SKILLS.line(cooldownText, 0xFFFFFF);
            } else {
                Component readyText = Component.translatable("hud.noellesroles.sea_king.skill_ready")
                        .withStyle(ChatFormatting.GREEN);
                SKILLS.line(readyText, 0xFFFFFF);
            }
        });
    }
}
