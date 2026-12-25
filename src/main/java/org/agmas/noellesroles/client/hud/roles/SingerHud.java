// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.innocence.singer.SingerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class SingerHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.SINGER_ID, (context, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (SREClient.isPlayerSpectator())
                return;
            SingerPlayerComponent singerComp = ModComponents.SINGER.getNullable(client.player);
            if (singerComp == null) return;
            if (!singerComp.isActive)
                return;
            Font textRenderer = client.font;
            int screenWidth = client.getWindow().getGuiScaledWidth();
            int screenHeight = client.getWindow().getGuiScaledHeight();
            int baseY = screenHeight - 80;
            Component titleText = Component.translatable("hud.noellesroles.singer.title").withStyle(ChatFormatting.LIGHT_PURPLE);
            int titleWidth = textRenderer.width(titleText);
            context.drawString(textRenderer, titleText, (screenWidth - titleWidth) / 2, baseY - 20, 0xFF69B4);
            Component abilityText;
            int abilityColor;
            if (singerComp.isPlayingMusic()) {
                abilityText = Component.translatable("hud.noellesroles.singer.playing",
                        String.format("%.0f", ((float) singerComp.musicRemainingTicks / 20))).withStyle(ChatFormatting.AQUA);
                abilityColor = 0x55FFFF;
            } else if (singerComp.abilityCooldown > 0) {
                abilityText = Component.translatable("message.noellesroles.singer.on_cooldown",
                        (singerComp.abilityCooldown + 19) / 20).withStyle(ChatFormatting.YELLOW);
                abilityColor = 0xFFFF55;
            } else {
                abilityText = Component.translatable("hud.noellesroles.singer.idle").withStyle(ChatFormatting.GREEN);
                abilityColor = 0x55FF55;
            }
            int abilityWidth = textRenderer.width(abilityText);
            context.drawString(textRenderer, abilityText, (screenWidth - abilityWidth) / 2, baseY, abilityColor);
        });
    }
}
