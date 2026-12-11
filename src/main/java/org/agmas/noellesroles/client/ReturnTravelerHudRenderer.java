// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.game.roles.innocence.return_traveler.ReturnTravelerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import java.awt.Color;
public class ReturnTravelerHudRenderer {
    private static float clientCdTicks = 0f;
    private static int lastServerCd = 0;
    private static long lastMs = 0L;
    public static void registerRendererEvent() {
        RoleHudRenderCallback.EVENT.register(ModRoles.RETURN_TRAVELER.identifier(), (graphics, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || !SREClient.gameComponent.isRole(client.player, ModRoles.RETURN_TRAVELER))
                return;
            if (!GameUtils.isPlayerAliveAndSurvival(client.player))
                return;
            var component = ReturnTravelerPlayerComponent.KEY.getNullable(client.player);
            if (component == null) return;
            var font = client.font;
            int srvCd = component.oldFerryCooldown;
            long nowMs = System.currentTimeMillis();
            if (lastMs == 0L) lastMs = nowMs;
            float dtTicks = (float) Math.min(10.0, (nowMs - lastMs) / 50.0);
            lastMs = nowMs;
            if (srvCd != lastServerCd) {
                clientCdTicks = srvCd;
                lastServerCd = srvCd;
            } else { clientCdTicks = Math.max(0f, clientCdTicks - dtTicks); }
            boolean oldFerry = component.currentMode == ReturnTravelerPlayerComponent.MODE_OLD_FERRY;
            int rightX = graphics.guiWidth() - 30;
            int footerY = graphics.guiHeight() - 30;
            int y = footerY - 40;
            int white = Color.WHITE.getRGB();
            Component title = Component.translatable("message.noellesroles.return_traveler.hud.title")
                    .withStyle(ChatFormatting.GRAY);
            graphics.drawString(font, title, rightX - font.width(title), y, white);
            y += font.lineHeight + 3;
            Component ofState;
            if (clientCdTicks > 0) {
                int secs = (int) Math.ceil(clientCdTicks / 20.0f);
                ofState = Component.translatable("message.noellesroles.return_traveler.hud.cooldown", secs)
                        .withStyle(ChatFormatting.RED);
            } else {
                ofState = Component.translatable("message.noellesroles.return_traveler.hud.ready")
                        .withStyle(ChatFormatting.GREEN);
            }
            Component ofLine = Component.empty().append(Component.literal(oldFerry ? "▶ " : "   ")
                            .withStyle(oldFerry ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY))
                    .append(Component.translatable("message.noellesroles.return_traveler.hud.old_ferry")
                            .withStyle(ChatFormatting.GOLD)).append(Component.literal(": ")).append(ofState);
            graphics.drawString(font, ofLine, rightX - font.width(ofLine), y, white);
            y += font.lineHeight + 3;
            Component ltState = component.lastTrainUsed
                    ? Component.translatable("message.noellesroles.return_traveler.hud.used").withStyle(ChatFormatting.RED)
                    : Component.translatable("message.noellesroles.return_traveler.hud.ready").withStyle(ChatFormatting.GREEN);
            Component ltLine = Component.empty().append(Component.literal(!oldFerry ? "▶ " : "   ")
                            .withStyle(!oldFerry ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY))
                    .append(Component.translatable("message.noellesroles.return_traveler.hud.last_train")
                            .withStyle(ChatFormatting.AQUA)).append(Component.literal(": ")).append(ltState);
            graphics.drawString(font, ltLine, rightX - font.width(ltLine), y, white);
        });
    }
}
