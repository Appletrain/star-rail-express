// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.game.roles.killer.morphling.MorphlingPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class MorphlingHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.MORPHLING_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (SREClient.isPlayerSpectator())
                return;
            final var morphComp = MorphlingPlayerComponent.KEY.getNullable(client.player);
            if (morphComp == null) return;
            final var morphTicks = morphComp.getMorphTicks();
            int seconds = (int) (morphTicks * 0.05);
            boolean is_cooldown = false;
            if (seconds < 0) {
                seconds = -seconds;
                is_cooldown = true;
            }
            MutableComponent content;
            if (seconds > 0) {
                if (is_cooldown) {
                    content = Component.translatable("morphling.cooldown", (seconds));
                } else { content = Component.translatable("morphling.tip", (seconds)); }
            } else
                content = Component.translatable("morphling.ready");
            SKILLS.above(content, ModRoles.MORPHLING.color());
            final var abilityComp = (SREAbilityPlayerComponent) SREAbilityPlayerComponent.KEY.get(client.player);
            MutableComponent dummyLine;
            if (abilityComp.cooldown > 0) {
                dummyLine = Component.translatable("morphling.dummy.cooldown", abilityComp.cooldown / 20);
            } else { dummyLine = Component.translatable("morphling.dummy.ready"); }
            SKILLS.above(dummyLine, ModRoles.MORPHLING.color());
        });
    }
}
