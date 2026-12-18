// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.role.ModRoles;
public final class VeteranHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.VETERAN_ID, (context, tickCounter) -> {
            var client = Minecraft.getInstance();
            if (client.player == null) return;
            var ability = SREAbilityPlayerComponent.KEY.get(client.player);
            if (ability.cooldown > 0) {
                double seconds = ability.cooldown / 20.0;
                var text = Component.translatable("hud.veteran.cooldown", String.format("%.1f", seconds))
                        .withStyle(ChatFormatting.RED);
                SKILLS.line(text, 0xFF5555);
            } else {
                var text = Component.translatable("hud.veteran.ready").withStyle(ChatFormatting.GREEN);
                SKILLS.line(text, 0x55FF55);
            }
        });
    }
}
