// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.game.roles.neutral.admirer.AdmirerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class AdmirerHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.ADMIRER_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (SREClient.isPlayerSpectator())
                return;
            AdmirerPlayerComponent admirerComp = AdmirerPlayerComponent.KEY.getNullable(client.player);
            if (admirerComp == null) return;
            if (!admirerComp.isActiveAdmirer())
                return;
            if (!SREClient.isPlayerAliveAndInSurvival())
                return;
            int screenHeight = client.getWindow().getGuiScaledHeight();
            int x = 10;
            int y = screenHeight - 70;
            Font textRenderer = client.font;
            Component roleText = Component.translatable("hud.noellesroles.admirer.title")
                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD);
            context.drawString(textRenderer, roleText, x, y, 0xFFFFFF);
            y += 12;
            if (admirerComp.boundTargetName != null && !admirerComp.boundTargetName.isEmpty()) {
                Component targetText = Component.translatable("hud.noellesroles.admirer.target", admirerComp.boundTargetName)
                        .withStyle(ChatFormatting.GOLD);
                context.drawString(textRenderer, targetText, x, y, 0xFFFFFF);
                y += 12;
            }
            Component energyText = Component.translatable("hud.noellesroles.admirer.energy",
                    admirerComp.energy, AdmirerPlayerComponent.MAX_ENERGY);
            int energyColor = getEnergyColor(admirerComp.getEnergyPercent());
            context.drawString(textRenderer, energyText, x, y, energyColor);
            y += 12;
            int barWidth = 80;
            int barHeight = 6;
            int filledWidth = (int) (barWidth * admirerComp.getEnergyPercent());
            context.fill(x, y, x + barWidth, y + barHeight, 0x88000000);
            context.fill(x, y, x + filledWidth, y + barHeight, energyColor | 0xFF000000);
            y += 10;
            if (admirerComp.isGazing) {
                Component gazingText;
                if (admirerComp.gazingTargetCount > 0) {
                    gazingText = Component.translatable("hud.noellesroles.admirer.gazing_target")
                            .withStyle(ChatFormatting.GREEN);
                } else {
                    gazingText = Component.translatable("hud.noellesroles.admirer.gazing_no_target")
                            .withStyle(ChatFormatting.YELLOW);
                }
                context.drawString(textRenderer, gazingText, x, y, 0xFFFFFF);
            } else {
                Component hintText = Component.translatable("hud.noellesroles.admirer.hint").withStyle(ChatFormatting.GRAY);
                context.drawString(textRenderer, hintText, x, y, 0xFFFFFF);
            }
        });
    }
    private static int getEnergyColor(float percent) {
        if (percent >= 0.9f) {
            return 0xFF0000;
        } else if (percent >= 0.6f) {
            return 0xFF8800;
        } else if (percent >= 0.3f) {
            return 0xFFFF00;
        } else { return 0xAA00FF; }
    }
}
