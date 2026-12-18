// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.game.roles.innocence.avenger.AvengerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
public class AvengerHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.AVENGER_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            final LocalPlayer player = client.player;
            AvengerPlayerComponent avengerComponent = AvengerPlayerComponent.KEY.getNullable(player);
            if (avengerComponent == null) return;
            var refugeeC = RefugeeComponent.KEY.get(player.level());
            boolean isRefugeeAlive = false;
            if (refugeeC.isAnyRevivals) { isRefugeeAlive = true; }
            if (isRefugeeAlive) {
                Component waitingText = Component.translatable("tip.noellesroles.avenger.refugee_mode")
                        .withStyle(ChatFormatting.GRAY);
                SKILLS.line(waitingText, CommonColors.GRAY);
            } else if (avengerComponent.activated) {
                Component statusText = Component.translatable("tip.noellesroles.avenger.activated",
                        avengerComponent.getKillerName().isEmpty() ? "???" : avengerComponent.getKillerName())
                        .withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
                SKILLS.line(statusText, CommonColors.RED);
                final var playerInfo = client.player.connection.getPlayerInfo(avengerComponent.killerUuid);
                if (avengerComponent.killerUuid != null && playerInfo != null) {
                    Component killerName = Component.literal(avengerComponent.getKillerName()).withStyle(ChatFormatting.RED);
                    SKILLS.above(killerName, CommonColors.RED, playerInfo.getSkin().texture());
                }
            } else if (avengerComponent.bound && avengerComponent.targetPlayer != null) {
                var target = client.player.connection.getPlayerInfo(avengerComponent.targetPlayer);
                if (target != null) {
                    Component targetText = Component.translatable("tip.noellesroles.avenger.target",
                            avengerComponent.targetName).withStyle(ChatFormatting.GOLD);
                    SKILLS.line(targetText, 0xFFAA00, target.getSkin().texture());
                }
            } else {
                Component waitingText = Component.translatable("tip.noellesroles.avenger.waiting")
                        .withStyle(ChatFormatting.GRAY);
                SKILLS.line(waitingText, CommonColors.GRAY);
            }
        });
    }
}
