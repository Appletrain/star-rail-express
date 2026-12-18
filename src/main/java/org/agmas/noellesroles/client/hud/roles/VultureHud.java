// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.game.roles.neutral.vulture.VulturePlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class VultureHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.VULTURE_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (SREClient.isPlayerSpectator())
                return;
            SREAbilityPlayerComponent abilityPlayerComponent = (SREAbilityPlayerComponent) SREAbilityPlayerComponent.KEY
                    .get(client.player);
            VulturePlayerComponent vulturePlayerComponent = VulturePlayerComponent.KEY.getNullable(client.player);
            if (vulturePlayerComponent == null) return;
            Component line = Component.translatable("tip.vulture", vulturePlayerComponent.bodiesEaten,
                    vulturePlayerComponent.bodiesRequired);
            if (abilityPlayerComponent.cooldown > 0) {
                line = Component.translatable("tip.noellesroles.cooldown", abilityPlayerComponent.cooldown / 20);
            }
            SKILLS.line(line, ModRoles.VULTURE.color());
        });
    }
}
