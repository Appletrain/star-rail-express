// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;
public final class CakeMakerHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.CAKE_MAKER_ID, (context, tickCounter) -> {
            var client = Minecraft.getInstance();
            if (client.player == null) return;
            var comp = ModComponents.CAKE_MAKER.getNullable(client.player);
            if (comp == null) return;
            if (comp.cooldown > 0) {
                int seconds = (comp.cooldown + 19) / 20;
                var text = Component.translatable("hud.cake_maker.cooldown", seconds).withStyle(ChatFormatting.RED);
                SKILLS.line(text, 0xFF5555);
            } else {
                var text = Component.translatable("hud.cake_maker.ready").withStyle(ChatFormatting.GREEN);
                SKILLS.line(text, 0x55FF55);
            }
        });
    }
}
