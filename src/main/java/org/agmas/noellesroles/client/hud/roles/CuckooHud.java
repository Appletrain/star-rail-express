// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.game.roles.neutral.cuckoo.CuckooPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import java.awt.*;
public abstract class CuckooHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.CUCKOO_ID, (guiGraphics, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null) return;
            CuckooPlayerComponent comp = CuckooPlayerComponent.KEY.getNullable(client.player);
            if (comp == null) return;
            Component eggText = Component.translatable("hud.noellesroles.cuckoo.eggs",
                    comp.survivingEggs, comp.requiredEggs).withStyle(ChatFormatting.GOLD);
            SKILLS.above(eggText, Color.WHITE.getRGB());
            if (comp.placeCooldown > 0) {
                Component cdText = Component.translatable("hud.noellesroles.cuckoo.cooldown",
                        comp.placeCooldown / 20).withStyle(ChatFormatting.AQUA);
                SKILLS.above(cdText, Color.WHITE.getRGB());
            } else {
                Component readyText = Component.translatable("hud.noellesroles.cuckoo.ready").withStyle(ChatFormatting.GREEN);
                SKILLS.above(readyText, Color.WHITE.getRGB());
            }
        });
    }
}
