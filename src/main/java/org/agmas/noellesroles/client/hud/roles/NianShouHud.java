// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.MutableComponent;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.game.roles.neutral.nian_shou.NianShouPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class NianShouHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.NIAN_SHOU_ID, (guiGraphics, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            var nianShouComponent = NianShouPlayerComponent.KEY.getNullable(client.player);
            if (nianShouComponent == null)
                return;
            int redPacketCount = nianShouComponent.getRedPacketCount();
            var font = client.font;
            int x = guiGraphics.guiWidth() - 10;
            int y = guiGraphics.guiHeight() - 30 - org.agmas.noellesroles.client.hud.CommonClientHudRenderer.BOTTOM_RIGHT_HUD_LIFT;
            MutableComponent text = net.minecraft.network.chat.Component
                    .translatable("hud.noellesroles.nianshou.red_packets", redPacketCount);
            guiGraphics.drawString(font, text, x - font.width(text), y, 0xFFD700, true);
        });
    }
}
