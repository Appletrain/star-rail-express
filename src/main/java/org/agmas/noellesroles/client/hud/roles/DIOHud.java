// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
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
            int timeStopCharges = dioComponent.getTimeStopCharges();
            int maxCharges = DIOPlayerComponent.MAX_TIME_STOP_CHARGES;
            int cooldown = dioComponent.timeStopCooldown;
            Component timeStopTitle = Component.translatable("hud.noellesroles.dio.the_world")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
            SKILLS.line(timeStopTitle, 0xFFD700);
            int chargesColor;
            if (timeStopCharges == 0) {
                chargesColor = CommonColors.RED;
            } else if (timeStopCharges >= maxCharges) {
                chargesColor = CommonColors.GREEN;
            } else { chargesColor = 0xFFFF00; }
            Component chargesText = Component.translatable("hud.noellesroles.dio.charges", timeStopCharges, maxCharges);
            SKILLS.line(chargesText, chargesColor);
            if (cooldown > 0) {
                float cooldownSeconds = cooldown / 20.0f;
                Component cooldownText = Component.translatable("hud.noellesroles.dio.cooldown",
                        String.format("%.0f", cooldownSeconds));
                SKILLS.line(cooldownText, CommonColors.RED);
            } else if (timeStopCharges > 0) {
                Component readyText = Component.translatable("hud.noellesroles.dio.ready",
                        NoellesrolesClient.abilityBind.getTranslatedKeyMessage());
                SKILLS.line(readyText, CommonColors.GREEN);
            }
            Component carnivalTitle = Component.translatable("hud.noellesroles.dio.final_carnival")
                    .withStyle(ChatFormatting.DARK_RED);
            SKILLS.line(carnivalTitle, 0x8B0000);
            if (!dioComponent.hasFinalCarnival()) {
                int feedCount = dioComponent.getTotalFeedCount();
                int threshold = DIOPlayerComponent.FINAL_CARNIVAL_THRESHOLD;
                Component progressText = Component.translatable("hud.noellesroles.dio.carnival_locked", feedCount, threshold);
                SKILLS.line(progressText, 0xAAAAAA);
            } else if (dioComponent.isFinalCarnivalActive) {
                float remainingSeconds = dioComponent.tempLifeRemaining / 20.0f;
                Component activeText = Component.translatable("hud.noellesroles.dio.carnival_active",
                        String.format("%.1f", remainingSeconds));
                SKILLS.line(activeText, CommonColors.RED);
            } else {
                Component unlockedText = Component.translatable("hud.noellesroles.dio.carnival_ready");
                SKILLS.line(unlockedText, CommonColors.GREEN);
            }
            int feedCount = dioComponent.getTotalFeedCount();
            Component feedText = Component.translatable("hud.noellesroles.dio.total_feeds", feedCount);
            SKILLS.line(feedText, 0xDDDDDD);
        });
    }
}
