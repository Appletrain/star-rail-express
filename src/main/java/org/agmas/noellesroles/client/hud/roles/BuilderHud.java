// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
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
            Component toggleText = Component.translatable("hud.builder.toggle_mode",
                    NoellesrolesClient.nextAbilityBind.getTranslatedKeyMessage());
            SKILLS.line(toggleText, 0xAAAAAA);
            Component modeText = builderComponent.isBuildMode()
                    ? Component.translatable("hud.noellesroles.builder.mode.build")
                    : Component.translatable("hud.noellesroles.builder.mode.demolish");
            int modeColor = builderComponent.isBuildMode() ? CommonColors.GREEN : 0xFFAA00;
            SKILLS.line(modeText, modeColor);
            if (builderComponent.isBuildMode() && builderComponent.cooldown > 0) {
                float cdSeconds = builderComponent.getCooldownSeconds();
                Component cdText = Component.translatable("hud.noellesroles.builder.cooldown", String.format("%.0f", cdSeconds));
                SKILLS.line(cdText, CommonColors.RED);
            } else if (builderComponent.isBuildMode()) {
                Component readyText = Component.translatable("hud.noellesroles.builder.ready");
                SKILLS.line(readyText, CommonColors.GREEN);
            }
        });
    }
}
