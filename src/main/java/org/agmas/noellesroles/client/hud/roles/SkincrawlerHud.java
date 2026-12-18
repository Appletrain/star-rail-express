// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.game.roles.killer.skincrawler.SkincrawlerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class SkincrawlerHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.SKINCRAWLER_ID, (context, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (SREClient.isPlayerSpectator()) return;
            var comp = SkincrawlerPlayerComponent.KEY.getNullable(client.player);
            if (comp == null) return;
            Component text;
            if (comp.stealCooldown > 0) {
                int sec = (comp.stealCooldown + 19) / 20;
                text = Component.translatable("hud.noellesroles.skincrawler.cooldown", sec).withStyle(ChatFormatting.GRAY);
            } else { text = Component.translatable("hud.noellesroles.skincrawler.ready").withStyle(ChatFormatting.GREEN); }
            SKILLS.above(text, 0xFFFFFF);
            Component blockText = Component.translatable("hud.noellesroles.skincrawler.block_charges", comp.blockCharges)
                    .withStyle(comp.blockCharges > 0 ? ChatFormatting.GREEN : ChatFormatting.RED);
            SKILLS.above(blockText, 0xFFFFFF);
        });
    }
}
