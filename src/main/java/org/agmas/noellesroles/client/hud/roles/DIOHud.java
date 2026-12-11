// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.game.roles.killer.dio.DIOPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class DIOHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.DIO_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (SREClient.isPlayerSpectator())
                return;
            if (!SREClient.isPlayerAliveAndInSurvival())
                return;
            DIOPlayerComponent dioComponent = DIOPlayerComponent.KEY.getNullable(client.player);
            if (dioComponent == null) return;
            int screenWidth = client.getWindow().getGuiScaledWidth();
            int screenHeight = client.getWindow().getGuiScaledHeight();
            int x = screenWidth - 120;
            int y = screenHeight - 100;
            Font textRenderer = client.font;
            int timeStopCharges = dioComponent.getTimeStopCharges();
            int maxCharges = DIOPlayerComponent.MAX_TIME_STOP_CHARGES;
            int cooldown = dioComponent.timeStopCooldown;
            Component timeStopTitle = Component.translatable("hud.noellesroles.dio.the_world")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
            context.drawString(textRenderer, timeStopTitle, x, y, 0xFFD700);
            int chargesColor;
            if (timeStopCharges == 0) {
                chargesColor = CommonColors.RED;
            } else if (timeStopCharges >= maxCharges) {
                chargesColor = CommonColors.GREEN;
            } else { chargesColor = 0xFFFF00; }
            Component chargesText = Component.translatable("hud.noellesroles.dio.charges", timeStopCharges, maxCharges);
            context.drawString(textRenderer, chargesText, x, y + 12, chargesColor);
            if (cooldown > 0) {
                float cooldownSeconds = cooldown / 20.0f;
                Component cooldownText = Component.translatable("hud.noellesroles.dio.cooldown",
                        String.format("%.0f", cooldownSeconds));
                context.drawString(textRenderer, cooldownText, x, y + 24, CommonColors.RED);
            } else if (timeStopCharges > 0) {
                Component readyText = Component.translatable("hud.noellesroles.dio.ready",
                        NoellesrolesClient.abilityBind.getTranslatedKeyMessage());
                context.drawString(textRenderer, readyText, x, y + 24, CommonColors.GREEN);
            }
            int carnivalY = y + 40;
            Component carnivalTitle = Component.translatable("hud.noellesroles.dio.final_carnival")
                    .withStyle(ChatFormatting.DARK_RED);
            context.drawString(textRenderer, carnivalTitle, x, carnivalY, 0x8B0000);
            if (!dioComponent.hasFinalCarnival()) {
                int feedCount = dioComponent.getTotalFeedCount();
                int threshold = DIOPlayerComponent.FINAL_CARNIVAL_THRESHOLD;
                Component progressText = Component.translatable("hud.noellesroles.dio.carnival_locked", feedCount, threshold);
                context.drawString(textRenderer, progressText, x, carnivalY + 12, 0xAAAAAA);
            } else if (dioComponent.isFinalCarnivalActive) {
                float remainingSeconds = dioComponent.tempLifeRemaining / 20.0f;
                Component activeText = Component.translatable("hud.noellesroles.dio.carnival_active",
                        String.format("%.1f", remainingSeconds));
                context.drawString(textRenderer, activeText, x, carnivalY + 12, CommonColors.RED);
            } else {
                Component unlockedText = Component.translatable("hud.noellesroles.dio.carnival_ready");
                context.drawString(textRenderer, unlockedText, x, carnivalY + 12, CommonColors.GREEN);
            }
            int feedY = carnivalY + 30;
            int feedCount = dioComponent.getTotalFeedCount();
            Component feedText = Component.translatable("hud.noellesroles.dio.total_feeds", feedCount);
            context.drawString(textRenderer, feedText, x, feedY, 0xDDDDDD);
        });
    }
}
