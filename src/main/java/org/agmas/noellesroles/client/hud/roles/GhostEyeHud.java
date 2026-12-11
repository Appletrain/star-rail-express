// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.game.roles.vigilante.ghost_eye.GhostEyePlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class GhostEyeHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.GHOST_EYE_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (SREClient.isPlayerSpectator())
                return;
            Font font = client.font;
            GhostEyePlayerComponent ghostComp = GhostEyePlayerComponent.KEY.getNullable(client.player);
            if (ghostComp == null) return;
            int x = context.guiWidth() - 12;
            int color = ModRoles.GHOST_EYE.color();
            MutableComponent scanLine;
            if (ghostComp.revealTicks > 0) {
                scanLine = Component.translatable("hud.ghost_eye.scanning", String.format("%.1f", ghostComp.revealTicks / 20.0));
            } else {
                scanLine = Component.translatable("hud.ghost_eye.scan_countdown",
                        String.format("%s", ghostComp.scanCountdown / 20));
            }
            int y = context.guiHeight() - 20 - org.agmas.noellesroles.client.hud.CommonClientHudRenderer.BOTTOM_RIGHT_HUD_LIFT - font.lineHeight - 2;
            context.drawString(font, scanLine, x - font.width(scanLine), y, color);
            final var abilityComp = (SREAbilityPlayerComponent) SREAbilityPlayerComponent.KEY.get(client.player);
            MutableComponent abilityLine;
            if (abilityComp.cooldown > 0) {
                abilityLine = Component.translatable("hud.ghost_eye.cooldown", abilityComp.cooldown / 20);
            } else { abilityLine = Component.translatable("hud.ghost_eye.ready"); }
            context.drawString(font, abilityLine, x - font.width(abilityLine), context.guiHeight() - 20 - org.agmas.noellesroles.client.hud.CommonClientHudRenderer.BOTTOM_RIGHT_HUD_LIFT, color);
        });
    }
}
