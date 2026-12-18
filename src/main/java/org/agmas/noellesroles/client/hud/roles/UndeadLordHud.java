// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.game.roles.killer.undead_lord.UndeadLordPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class UndeadLordHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.UNDEAD_LORD.identifier(), (context, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null) { return; }
            var comp = UndeadLordPlayerComponent.KEY.maybePeek(client.player).orElse(null);
            var ability = SREAbilityPlayerComponent.KEY.maybeGet(client.player).orElse(null);
            if (comp == null || ability == null) { return; }
            Component countText = Component.translatable("hud.noellesroles.undead_lord.count",
                    comp.syncedUndeadCount, Math.max(1, comp.syncedMaxUndead));
            SKILLS.line(countText, 0x9457FF);
            Component skillText;
            int color;
            if (ability.cooldown > 0) {
                int seconds = (ability.cooldown + 19) / 20;
                skillText = Component.translatable("hud.noellesroles.undead_lord.cooldown", seconds);
                color = CommonColors.RED;
            } else {
                skillText = Component.translatable("hud.noellesroles.undead_lord.ready");
                color = CommonColors.GREEN;
            }
            SKILLS.line(skillText, color);
            if (comp.syncedAmpActive) {
                Component ampText = Component.translatable("hud.noellesroles.undead_lord.amp");
                SKILLS.above(ampText, 0xFFAA00);
            }
        });
    }
}
