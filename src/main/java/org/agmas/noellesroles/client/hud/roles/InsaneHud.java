// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class InsaneHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.INSANE_KILLER_ID, (context, tickCounter) -> {
                    Minecraft client = Minecraft.getInstance();
                    if (SREClient.isPlayerSpectator())
                        return;
                    final var insaneKillerPlayerComponent = InsaneKillerPlayerComponent.KEY.getNullable(client.player);
                    if (insaneKillerPlayerComponent == null) return;
                    if (insaneKillerPlayerComponent.inNearDeath()) {
                        var text1 = Component.translatable("insane.tip.neardeath.line1").withStyle(ChatFormatting.YELLOW);
                        var text2 = Component
                                .translatable("insane.tip.neardeath.line2", insaneKillerPlayerComponent.deathState / 20)
                                .withStyle(ChatFormatting.RED);
                        var text3 = Component.translatable("insane.tip.neardeath.line3").withStyle(ChatFormatting.GRAY);
                        SKILLS.line(text1, java.awt.Color.YELLOW.getRGB());
                        SKILLS.line(text2, java.awt.Color.YELLOW.getRGB());
                        SKILLS.line(text3, java.awt.Color.YELLOW.getRGB());
                    } else if (insaneKillerPlayerComponent.isActive) {
                        var text = Component.translatable("insane.tip.over",
                                NoellesrolesClient.abilityBind.getTranslatedKeyMessage().getString()).append(" ");
                        SKILLS.line(text, ModRoles.MORPHLING.color());
                    } else {
                        final var morphTicks = insaneKillerPlayerComponent.cooldown;
                        if (morphTicks > 0) {
                            var text = Component.translatable("insane.tip", ((int) (morphTicks * 0.05))).append(" ");
                            SKILLS.line(text, ModRoles.MORPHLING.color());
                        } else {
                            var text = Component.translatable("insane.tip.ready",
                                    NoellesrolesClient.abilityBind.getTranslatedKeyMessage().getString()).append(" ");
                            SKILLS.line(text, ModRoles.MORPHLING.color());
                        }
                    }
                });
    }
}
