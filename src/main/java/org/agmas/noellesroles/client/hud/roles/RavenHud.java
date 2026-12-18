// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.neutral.raven.RavenPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import java.util.Locale;
public final class RavenHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.RAVEN_ID, (context, tickCounter) -> {
            if (SREClient.isPlayerSpectator()) return;
            var player = Minecraft.getInstance().player;
            RavenPlayerComponent raven = ModComponents.RAVEN.getNullable(player);
            if (raven == null) return;
            SKILLS.line(Component.translatable("hud.noellesroles.raven.charge_progress",
                            String.format(Locale.ROOT, "%.2f", raven.moodProgress),
                            String.format(Locale.ROOT, "%.2f", raven.moodProgressThreshold)), 0x8B5EB8);
            SKILLS.line(Component.translatable("hud.noellesroles.raven.charges", raven.charges, RavenPlayerComponent.MAX_CHARGES), 0x6B4B9E);
            SKILLS.line(Component.translatable("hud.noellesroles.raven.kills", raven.kills, raven.requiredKills), 0xA66DCC);
            if (raven.cooldownTicks > 0) {
                int seconds = (raven.cooldownTicks + 19) / 20;
                SKILLS.line(Component.translatable("hud.noellesroles.raven.cooldown", seconds), 0xAAAAAA);
            }
            if (raven.isHunting()) {
                int seconds = (raven.huntTicks + 19) / 20;
                SKILLS.above(Component.translatable("hud.noellesroles.raven.hunt_time", seconds), 0xCC8844);
            }
            if (raven.isHunting() && raven.targetRoleId != null) {
                SKILLS.above(Component.translatable("hud.noellesroles.raven.target", roleDisplayName(raven.targetRoleId)), 0xFF5555);
            }
            if (raven.isHunting()) {
                SKILLS.above(Component.translatable("hud.noellesroles.raven.return_hint"), 0xFFD700);
            }
        });
    }
    private static Component roleDisplayName(ResourceLocation roleId) {
        return Component.translatable("announcement.star.role." + roleId.getPath());
    }
}
