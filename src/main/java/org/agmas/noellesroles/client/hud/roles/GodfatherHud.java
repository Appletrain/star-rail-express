// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.game.roles.neutral.mafia.GodfatherComponent;
import org.agmas.noellesroles.role.ModRoles;
public class GodfatherHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.GODFATHER_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || SREClient.isPlayerSpectator()) return;
            GodfatherComponent comp = GodfatherComponent.KEY.maybePeek(client.player).orElse(null);
            if (comp == null) return;
            if (comp.recruitCooldownUntil > 0 && client.player.level() != null) {
                long now = client.player.level().getGameTime();
                if (now < comp.recruitCooldownUntil) {
                    long seconds = (comp.recruitCooldownUntil - now) / 20 + 1;
                    Component cd = Component.translatable("hud.noellesroles.godfather.cooldown", seconds);
                    SKILLS.above(cd, ModRoles.GODFATHER.color());
                }
            }
            Component ammo = Component.translatable("hud.noellesroles.godfather.ammo", comp.loadedBullets, comp.maxLoadedBullets);
            SKILLS.above(ammo, ModRoles.GODFATHER.color());
            int recruited = comp.familyMembers.size();
            Component fam = Component.translatable("hud.noellesroles.godfather.family", recruited, comp.recruitLimit);
            SKILLS.above(fam, ModRoles.GODFATHER.color());
        });
    }
}
