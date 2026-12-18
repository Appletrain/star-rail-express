// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.game.roles.killer.trapper.TrapperPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class TrapperHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.TRAPPER_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null)
                return;
            if (SREClient.isPlayerSpectator())
                return;
            if (!SREClient.isPlayerAliveAndInSurvival())
                return;
            TrapperPlayerComponent comp = TrapperPlayerComponent.KEY.getNullable(client.player);
            if (comp == null)
                return;
            Component toggleText = Component.translatable("hud.trapper.toggle_mode",
                    NoellesrolesClient.nextAbilityBind.getTranslatedKeyMessage());
            SKILLS.line(toggleText, 0xAAAAAA);
            int typeColor = switch (comp.getSelectedTrapType()) {
                case TrapperPlayerComponent.TRAP_TYPE_MUD -> 0x8B5A2B;
                case TrapperPlayerComponent.TRAP_TYPE_NET -> 0xE0E0E0;
                default -> 0xFF8C00;
            };
            SKILLS.line(Component.translatable(comp.getTrapTypeName()), typeColor);
            SKILLS.line(Component.translatable("hud.noellesroles.trapper.tripwires",
                    comp.syncedTripwireCount, TrapperPlayerComponent.MAX_TRIPWIRES), 0xFF8C00);
            SKILLS.line(Component.translatable("hud.noellesroles.trapper.total",
                    comp.syncedTotalCount, TrapperPlayerComponent.MAX_TOTAL_TRAPS), 0xFFFF00);
            drawCooldown("hud.noellesroles.trapper.cd.tripwire", comp.tripwireCooldownTicks);
            drawCooldown("hud.noellesroles.trapper.cd.mud", comp.mudCooldownTicks);
            if (comp.hasNetGun) {
                drawCooldown("hud.noellesroles.trapper.cd.net", comp.netGunCooldownTicks);
            } else {
                SKILLS.line(Component.translatable("hud.noellesroles.trapper.net_cost",
                        TrapperPlayerComponent.NET_GUN_COST), 0xAAAAAA);
            }
        });
    }
    private static void drawCooldown(String key, int cooldownTicks) {
        if (cooldownTicks > 0) {
            SKILLS.line(Component.translatable(key,
                    String.format("%.1f", cooldownTicks / 20.0f)), CommonColors.RED);
        } else {
            SKILLS.line(Component.translatable(key,
                    Component.translatable("hud.noellesroles.trapper.ready")), CommonColors.GREEN);
        }
    }
}
