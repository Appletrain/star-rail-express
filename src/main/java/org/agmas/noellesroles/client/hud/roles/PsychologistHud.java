// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.client.SREClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.innocence.psychologist.PsychologistPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
@Environment(EnvType.CLIENT)
public class PsychologistHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.PSYCHOLOGIST_ID, (context, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (client == null || client.player == null || SREClient.isPlayerSpectator())
                return;
            PsychologistPlayerComponent psychComp = ModComponents.PSYCHOLOGIST.getNullable(client.player);
            if (psychComp == null)
                return;
            int screenHeight = client.getWindow().getGuiScaledHeight();
            int x = 10;
            int y = screenHeight - 80;
            Font textRenderer = client.font;
            Component titleText = Component.translatable("announcement.star.role.psychologist")
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
            context.drawString(textRenderer, titleText, x, y, 0xFFFFFF);
            y += 12;
            SREPlayerMoodComponent selfMood = SREPlayerMoodComponent.KEY.getNullable(client.player);
            if (selfMood == null)
                return;
            float sanity = selfMood.getMood();
            int sanityPercent = (int) (sanity * 100);
            ChatFormatting sanColor = sanity >= PsychologistPlayerComponent.SANITY_THRESHOLD ? ChatFormatting.GREEN
                    : sanity >= 0.5f ? ChatFormatting.YELLOW : ChatFormatting.RED;
            Component sanText = Component.literal("San: " + sanityPercent + "/100").withStyle(sanColor);
            context.drawString(textRenderer, sanText, x, y, 0xFFFFFF);
            y += 12;
            if (psychComp.isHealing) {
                int healedSeconds = (int) psychComp.getHealingSeconds();
                int totalSeconds = PsychologistPlayerComponent.HEALING_DURATION / 20;
                Component healingText = Component.translatable("hud.noellesroles.psychologist.healing",
                        psychComp.healingTargetName, healedSeconds, totalSeconds).withStyle(ChatFormatting.GREEN);
                context.drawString(textRenderer, healingText, x, y, 0xFFFFFF);
                y += 12;
                int barWidth = 100;
                int barHeight = 5;
                float progress = PsychologistPlayerComponent.HEALING_DURATION > 0
                        ? Mth.clamp((float) psychComp.healingTicks / PsychologistPlayerComponent.HEALING_DURATION, 0.0f, 1.0f)
                        : 0.0f;
                int filledWidth = Mth.clamp(Math.round(barWidth * progress), 0, barWidth);
                context.fill(x, y, x + barWidth, y + barHeight, 0x80000000);
                context.fill(x, y, x + filledWidth, y + barHeight, 0xFF00FF00);
                y += barHeight + 5;
            } else if (psychComp.cooldown > 0) {
                Component cooldownText = Component.translatable("hud.noellesroles.psychologist.cooldown",
                        psychComp.getCooldownSeconds()).withStyle(ChatFormatting.GRAY);
                context.drawString(textRenderer, cooldownText, x, y, 0xFFFFFF);
                y += 12;
            } else if (sanity >= PsychologistPlayerComponent.SANITY_THRESHOLD) {
                Component readyText = Component.translatable("hud.noellesroles.psychologist.ready")
                        .withStyle(ChatFormatting.GREEN);
                context.drawString(textRenderer, readyText, x, y, 0xFFFFFF);
                y += 12;
            } else {
                Component notReadyText = Component.translatable("hud.noellesroles.psychologist.not_ready")
                        .withStyle(ChatFormatting.YELLOW);
                context.drawString(textRenderer, notReadyText, x, y, 0xFFFFFF);
            }
        });
    }
}
