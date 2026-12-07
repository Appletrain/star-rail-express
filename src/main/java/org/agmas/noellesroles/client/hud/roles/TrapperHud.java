// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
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
            int screenWidth = client.getWindow().getGuiScaledWidth();
            int screenHeight = client.getWindow().getGuiScaledHeight();
            int x = screenWidth - 150;
            int y = screenHeight - 86;
            Font font = client.font;
            Component toggleText = Component.translatable("hud.trapper.toggle_mode",
                    NoellesrolesClient.nextAbilityBind.getTranslatedKeyMessage());
            context.drawString(font, toggleText, x, y, 0xAAAAAA);
            int typeColor = switch (comp.getSelectedTrapType()) {
                case TrapperPlayerComponent.TRAP_TYPE_MUD -> 0x8B5A2B;
                case TrapperPlayerComponent.TRAP_TYPE_NET -> 0xE0E0E0;
                default -> 0xFF8C00;
            };
            context.drawString(font, Component.translatable(comp.getTrapTypeName()), x, y + 12, typeColor);
            context.drawString(font, Component.translatable("hud.noellesroles.trapper.tripwires",
                    comp.syncedTripwireCount, TrapperPlayerComponent.MAX_TRIPWIRES), x, y + 24, 0xFF8C00);
            context.drawString(font, Component.translatable("hud.noellesroles.trapper.total",
                    comp.syncedTotalCount, TrapperPlayerComponent.MAX_TOTAL_TRAPS), x, y + 36, 0xFFFF00);
            drawCooldown(context, font, x, y + 48, "hud.noellesroles.trapper.cd.tripwire", comp.tripwireCooldownTicks);
            drawCooldown(context, font, x, y + 60, "hud.noellesroles.trapper.cd.mud", comp.mudCooldownTicks);
            if (comp.hasNetGun) {
                drawCooldown(context, font, x, y + 72, "hud.noellesroles.trapper.cd.net", comp.netGunCooldownTicks);
            } else {
                context.drawString(font, Component.translatable("hud.noellesroles.trapper.net_cost",
                        TrapperPlayerComponent.NET_GUN_COST), x, y + 72, 0xAAAAAA);
            }
        });
    }
    private static void drawCooldown(io.wifi.utils.client.betterrender.FakeGuiGraphics context, Font font,
            int x, int y, String key, int cooldownTicks) {
        if (cooldownTicks > 0) {
            context.drawString(font, Component.translatable(key,
                    String.format("%.1f", cooldownTicks / 20.0f)), x, y, CommonColors.RED);
        } else {
            context.drawString(font, Component.translatable(key,
                    Component.translatable("hud.noellesroles.trapper.ready")), x, y, CommonColors.GREEN);
        }
    }
}
