// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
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
            int x = context.guiWidth() - 190;
            int y = context.guiHeight() - 57;
            if (amon.finalePhase) {
                int seconds = (amon.finaleTicks + 19) / 20;
                context.drawString(Minecraft.getInstance().font,
                        Component.translatable("hud.noellesroles.amon.finale_time", seconds), x, y, 0xFFD700);
                context.drawString(Minecraft.getInstance().font,
                        Component.translatable("hud.noellesroles.amon.reserve", amon.reserveLives), x, y + 11, 0xC79BE6);
                return;
            }
            context.drawString(Minecraft.getInstance().font,
                    Component.translatable("hud.noellesroles.amon.seeds", amon.clientSeeds, amon.seedCap), x, y, 0x8A6FB0);
            context.drawString(Minecraft.getInstance().font,
                    Component.translatable("hud.noellesroles.amon.matured", amon.clientMatured), x, y + 11, 0xC79BE6);
            if (amon.clientMatured > 0) {
                context.drawString(Minecraft.getInstance().font, Component.translatable("hud.noellesroles.amon.usurp_ready"),
                        x, y + 22, 0x55FF55);
            }
            context.drawString(Minecraft.getInstance().font,
                    Component.translatable("hud.noellesroles.amon.usurped", amon.usurpCount),
                    x, y + 33, amon.hasUsurped ? 0xFFD700 : 0xAAAAAA);
            var ability = (SREAbilityPlayerComponent) SREAbilityPlayerComponent.KEY.get(player);
            int cd = ability.getSkillState(SRE.id("amon_plant_seed")).cooldown;
            if (cd > 0) {
                context.drawString(Minecraft.getInstance().font,
                        Component.translatable("hud.noellesroles.amon.cooldown", (cd + 19) / 20), x, y + 44, 0xFF7755);
            } else {
                context.drawString(Minecraft.getInstance().font, Component.translatable("hud.noellesroles.amon.ready"),
                        x, y + 44, 0x55FF55);
            }
        });
    }
}
