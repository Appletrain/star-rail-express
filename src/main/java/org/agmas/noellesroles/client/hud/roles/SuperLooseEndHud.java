// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.game.roles.special.super_loose_end.SuperLooseEndPlayerComponent;
import java.awt.*;
@Environment(EnvType.CLIENT)
public class SuperLooseEndHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(SpecialGameModeRoles.SUPER_LOOSE_END.identifier(), (guiGraphics, deltaTracker) -> {
            var client = Minecraft.getInstance();
            if (client == null || client.player == null) {
                return;
            }
            int screenHeight = guiGraphics.guiHeight();
            var font = client.font;
            int yOffset = screenHeight - 10 - font.lineHeight;
            var armorPlayerComponent = SREArmorPlayerComponent.KEY.getNullable(client.player);
            SuperLooseEndPlayerComponent superLooseEndPlayerComponent = SuperLooseEndPlayerComponent.KEY.getNullable(client.player);
            if (armorPlayerComponent == null || superLooseEndPlayerComponent == null) {
                return;
            }
            var armorText = Component.translatable("hud.bartender.has_armor", armorPlayerComponent.armor)
                    .withStyle(ChatFormatting.GOLD);
            guiGraphics.drawString(font, armorText, 10, yOffset - font.lineHeight - 4, Color.WHITE.getRGB());
            int x = guiGraphics.guiWidth() - guiGraphics.guiWidth() / 4;
            int y = guiGraphics.guiHeight() - font.lineHeight * 5 - 5 - org.agmas.noellesroles.client.hud.CommonClientHudRenderer.BOTTOM_RIGHT_HUD_LIFT;
            yOffset = 0;
            Component text = Component.translatable("hud.super_loose_end.switch_tip").withStyle(ChatFormatting.GRAY);
            Component consumeText = Component.empty();
            guiGraphics.drawString(font, text, x, y + yOffset, Color.WHITE.getRGB());
            if (superLooseEndPlayerComponent.getCurAbility() == null)
                return;
            if (superLooseEndPlayerComponent.getCurAbility().first.cooldown <= 0) {
                switch (superLooseEndPlayerComponent.curAbilityIdx) {
                    case 0 -> {
                        text = Component.translatable("hud.super_loose_end.explode",
                                        superLooseEndPlayerComponent.getExplodeLvl(), superLooseEndPlayerComponent.getExplosionRange())
                                .withStyle(ChatFormatting.RED);
                        consumeText = Component.translatable("hud.super_loose_end.comsume.armor",
                                Math.max(armorPlayerComponent.getArmor(), 1));
                    }
                    case 1 -> {
                        if (superLooseEndPlayerComponent.placed) {
                            text = Component.translatable("hud.super_loose_end.recall").withStyle(ChatFormatting.AQUA);
                        } else {
                            text = Component.translatable("hud.super_loose_end.recall.place").withStyle(ChatFormatting.AQUA);
                        }
                        int recallCost = superLooseEndPlayerComponent.placed ? SuperLooseEndPlayerComponent.RECALL_COST : 0;
                        consumeText = Component.translatable("hud.super_loose_end.comsume.armor", recallCost);
                    }
                    case 2 -> {
                        text = Component.translatable("hud.super_loose_end.swap",
                                        superLooseEndPlayerComponent.getExplodeLvl(), superLooseEndPlayerComponent.getExplosionRange())
                                .withStyle(ChatFormatting.LIGHT_PURPLE);
                        consumeText = Component.translatable("hud.super_loose_end.comsume.speed_swap");
                    }
                }
            } else {
                text = Component.translatable("hud.super_loose_end.cool_down",
                                superLooseEndPlayerComponent.getCurAbility().first.cooldown / 20).withStyle(ChatFormatting.GRAY);
            }
            yOffset += font.lineHeight + 1;
            guiGraphics.drawString(font, text, x, y + yOffset, Color.WHITE.getRGB());
            if (!consumeText.getString().isEmpty()) {
                text = Component.translatable("hud.super_loose_end.consume", consumeText.getString()).withStyle(ChatFormatting.RED);
                yOffset += font.lineHeight + 1;
                guiGraphics.drawString(font, text, x, y + yOffset, Color.WHITE.getRGB());
            }
        });
    }
}
