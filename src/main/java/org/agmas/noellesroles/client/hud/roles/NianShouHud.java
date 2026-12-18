// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.MutableComponent;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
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
            MutableComponent text = net.minecraft.network.chat.Component
                    .translatable("hud.noellesroles.nianshou.red_packets", redPacketCount);
            SKILLS.line(text, 0xFFD700);
        });
    }
}
