// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.role.touhou.THMiscRoles;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
public class THReimuHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(THMiscRoles.HAKUREI_REIMU_ID, (context, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || SREClient.isPlayerSpectator())
                return;
            var abilityCCA = SREAbilityPlayerComponent.KEY.get(client.player);
            Component text = Component.translatable("skill.noellesroles.reimu.tip",
                    NoellesrolesClient.abilityBind.getTranslatedKeyMessage()).withStyle(ChatFormatting.GREEN);
            if (abilityCCA.duration > 0) {
                text = Component.translatable("skill.noellesroles.reimu.duration", abilityCCA.duration / 20)
                        .withStyle(ChatFormatting.AQUA);
            } else if (abilityCCA.cooldown > 0) {
                text = Component.translatable("skill.noellesroles.reimu.cooldown", abilityCCA.cooldown / 20)
                        .withStyle(ChatFormatting.RED);
            }
            SKILLS.line(text, 0xFFFFFF);
        });
    }
}
