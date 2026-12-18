// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.innocence.mortician.MorticianPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class MorticianHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.MORTICIAN_ID, (guiGraphics, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (SREClient.gameComponent == null) { return; }
            if (!SREClient.isPlayerAliveAndInSurvival()) { return; }
            MorticianPlayerComponent component = ModComponents.MORTICIAN.getNullable(client.player);
            if (component == null) { return; }
            if (component.isCooldownReady()) {
                Component readyText = Component.translatable("hud.noellesroles.mortician.ready").withStyle(ChatFormatting.GREEN);
                SKILLS.line(readyText, 0xFFFFFF);
            } else {
                Component cooldownText = Component.translatable("hud.noellesroles.mortician.cooldown",
                        component.getRemainingCooldown()).withStyle(ChatFormatting.RED);
                SKILLS.line(cooldownText, 0xAAAAAA);
            }
        });
    }
}
