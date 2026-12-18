// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.neutral.amon.AmonPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public final class AmonHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.AMON_ID, (context, tickCounter) -> {
            if (SREClient.isPlayerSpectator()) return;
            var player = Minecraft.getInstance().player;
            AmonPlayerComponent amon = ModComponents.AMON.getNullable(player);
            if (amon == null) return;
            if (amon.finalePhase) {
                int seconds = (amon.finaleTicks + 19) / 20;
                SKILLS.line(Component.translatable("hud.noellesroles.amon.finale_time", seconds), 0xFFD700);
                SKILLS.line(Component.translatable("hud.noellesroles.amon.reserve", amon.reserveLives), 0xC79BE6);
                return;
            }
            SKILLS.line(Component.translatable("hud.noellesroles.amon.seeds", amon.clientSeeds, amon.seedCap), 0x8A6FB0);
            SKILLS.line(Component.translatable("hud.noellesroles.amon.matured", amon.clientMatured), 0xC79BE6);
            if (amon.clientMatured > 0) {
                SKILLS.line(Component.translatable("hud.noellesroles.amon.usurp_ready"), 0x55FF55);
            }
            SKILLS.line(Component.translatable("hud.noellesroles.amon.usurped", amon.usurpCount), amon.hasUsurped ? 0xFFD700 : 0xAAAAAA);
            var ability = (SREAbilityPlayerComponent) SREAbilityPlayerComponent.KEY.get(player);
            int cd = ability.getSkillState(SRE.id("amon_plant_seed")).cooldown;
            if (cd > 0) {
                SKILLS.line(Component.translatable("hud.noellesroles.amon.cooldown", (cd + 19) / 20), 0xFF7755);
            } else {
                SKILLS.line(Component.translatable("hud.noellesroles.amon.ready"), 0x55FF55);
            }
        });
    }
}
