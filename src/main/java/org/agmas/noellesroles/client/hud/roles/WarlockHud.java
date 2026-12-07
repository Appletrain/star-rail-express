// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.game.roles.killer.warlock.WarlockPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class WarlockHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.WARLOCK_ID, (context, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (SREClient.isPlayerSpectator() || client.level == null || client.player == null)
                return;
            var comp = WarlockPlayerComponent.KEY.getNullable(client.player);
            if (comp == null)
                return;
            Font font = client.font;
            int sy = client.getWindow().getGuiScaledHeight();
            long gameTime = client.level.getGameTime();
            int y = sy - 46;
            Component essenceText = Component.translatable("hud.noellesroles.warlock.essences", comp.essences.size())
                    .withStyle(comp.essences.isEmpty() ? ChatFormatting.GRAY : ChatFormatting.LIGHT_PURPLE);
            context.drawString(font, essenceText, 8, y, 0xFFFFFF);
            y += 12;
            long cursedCount = comp.cursedPlayers.values().stream().filter(end -> end > gameTime).count();
            if (cursedCount > 0) {
                Component curseText = Component.translatable("hud.noellesroles.warlock.cursing", cursedCount)
                        .withStyle(ChatFormatting.DARK_PURPLE);
                context.drawString(font, curseText, 8, y, 0xFFFFFF);
                y += 12;
            }
            if (comp.domainOpen && comp.domainEndTick > gameTime) {
                int sec = (int) ((comp.domainEndTick - gameTime + 19) / 20);
                Component domainText = Component.translatable("hud.noellesroles.warlock.domain", sec)
                        .withStyle(ChatFormatting.DARK_AQUA);
                context.drawString(font, domainText, 8, y, 0xFFFFFF);
            } else if (comp.domainCooldownEndTick > gameTime) {
                int sec = (int) ((comp.domainCooldownEndTick - gameTime + 19) / 20);
                Component cdText = Component.translatable("hud.noellesroles.warlock.domain_cd", sec)
                        .withStyle(ChatFormatting.GRAY);
                context.drawString(font, cdText, 8, y, 0xFFFFFF);
            }
        });
    }
}
