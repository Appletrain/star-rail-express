// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.game.roles.vigilante.ghost_eye.GhostEyePlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class GhostEyeHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.GHOST_EYE_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (SREClient.isPlayerSpectator())
                return;
            GhostEyePlayerComponent ghostComp = GhostEyePlayerComponent.KEY.getNullable(client.player);
            if (ghostComp == null) return;
            int color = ModRoles.GHOST_EYE.color();
            MutableComponent scanLine;
            if (ghostComp.revealTicks > 0) {
                scanLine = Component.translatable("hud.ghost_eye.scanning", String.format("%.1f", ghostComp.revealTicks / 20.0));
            } else {
                scanLine = Component.translatable("hud.ghost_eye.scan_countdown",
                        String.format("%s", ghostComp.scanCountdown / 20));
            }
            SKILLS.line(scanLine, color);
            final var abilityComp = (SREAbilityPlayerComponent) SREAbilityPlayerComponent.KEY.get(client.player);
            MutableComponent abilityLine;
            if (abilityComp.cooldown > 0) {
                abilityLine = Component.translatable("hud.ghost_eye.cooldown", abilityComp.cooldown / 20);
            } else { abilityLine = Component.translatable("hud.ghost_eye.ready"); }
            SKILLS.line(abilityLine, color);
        });
    }
}
