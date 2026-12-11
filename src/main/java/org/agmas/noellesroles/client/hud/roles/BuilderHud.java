// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.game.roles.innocence.builder.BuilderPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class BuilderHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.BUILDER_ID, (context, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null)
                return;
            BuilderPlayerComponent builderComponent = BuilderPlayerComponent.KEY.getNullable(client.player);
            if (builderComponent == null) return;
            Font textRenderer = client.font;
            int screenWidth = client.getWindow().getGuiScaledWidth();
            int screenHeight = client.getWindow().getGuiScaledHeight();
            int x = screenWidth - 10;
            int y = screenHeight - 12 * 4 - org.agmas.noellesroles.client.hud.CommonClientHudRenderer.BOTTOM_RIGHT_HUD_LIFT;
            Component toggleText = Component.translatable("hud.builder.toggle_mode",
                    NoellesrolesClient.nextAbilityBind.getTranslatedKeyMessage());
            context.drawString(textRenderer, toggleText, x - textRenderer.width(toggleText), y, 0xAAAAAA);
            Component modeText = builderComponent.isBuildMode()
                    ? Component.translatable("hud.noellesroles.builder.mode.build")
                    : Component.translatable("hud.noellesroles.builder.mode.demolish");
            int modeColor = builderComponent.isBuildMode() ? CommonColors.GREEN : 0xFFAA00;
            context.drawString(textRenderer, modeText, x - textRenderer.width(modeText), y + 12, modeColor);
            if (builderComponent.isBuildMode() && builderComponent.cooldown > 0) {
                float cdSeconds = builderComponent.getCooldownSeconds();
                Component cdText = Component.translatable("hud.noellesroles.builder.cooldown", String.format("%.0f", cdSeconds));
                context.drawString(textRenderer, cdText, x - textRenderer.width(cdText), y + 24, CommonColors.RED);
            } else if (builderComponent.isBuildMode()) {
                Component readyText = Component.translatable("hud.noellesroles.builder.ready");
                context.drawString(textRenderer, readyText, x - textRenderer.width(readyText), y + 24, CommonColors.GREEN);
            }
        });
    }
}
