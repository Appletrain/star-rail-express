// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.commander;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.role.ModRoles;
import java.awt.*;
@Environment(EnvType.CLIENT)
public class CommanderHudRender {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.COMMANDER_ID, (guiGraphics, deltaTracker) -> {
            var client = Minecraft.getInstance();
            if (client == null || client.player == null)
                return;
            {
                var comc = SREAbilityPlayerComponent.KEY.maybeGet(client.player).orElse(null);
                if (comc == null)
                    return;
                var channelText = Component.translatable("message.commander.channel.normal").withStyle(ChatFormatting.GREEN);
                var channelTip = Component.translatable("message.commander.channel.normal.tip").withStyle(ChatFormatting.WHITE);
                var bindTip = Component.translatable("message.commander.channel.normal.tip.bind", NoellesrolesClient.abilityBind
                                        .getTranslatedKeyMessage().copy().withStyle(ChatFormatting.AQUA))
                        .withStyle(ChatFormatting.GRAY);
                if (comc.status == 1) {
                    channelText = Component.translatable("message.commander.channel.killer").withStyle(ChatFormatting.RED);
                    channelTip = Component.translatable("message.commander.channel.killer.tip").withStyle(ChatFormatting.WHITE);
                }
                SKILLS.line(bindTip, Color.WHITE.getRGB());
                var text = Component.translatable("message.commander.channel.tip", channelText).withStyle(ChatFormatting.GOLD);
                SKILLS.line(text, Color.WHITE.getRGB());
                SKILLS.line(channelTip, Color.WHITE.getRGB());
                if (comc.status == 1) {
                    SKILLS.line(Component.translatable("message.commander.channel.killer.tip2")
                            .withStyle(ChatFormatting.WHITE), Color.WHITE.getRGB());
                }
                return;
            }
        });
    }
}
