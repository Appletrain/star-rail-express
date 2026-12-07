// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.neutral.puppeteer.PuppeteerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
@Environment(EnvType.CLIENT)
public class PuppeteerHud {
    public static void register() {
        CommonHudRenderCallback.EVENT.register((context, deltaTracker) -> {
            final var client = Minecraft.getInstance();
            if (client == null || client.player == null || SREClient.isPlayerSpectator())
                return;
            PuppeteerPlayerComponent puppeteerComp = ModComponents.PUPPETEER.getNullable(client.player);
            if (puppeteerComp == null)
                return;
            final var role = SREClient.getCachedPlayerRole();
            if (role == null)
                return;
            if (!role.getIdentifier().equals(ModRoles.PUPPETEER_ID) && !puppeteerComp.isActivePuppeteer())
                return;
            if (!puppeteerComp.isActivePuppeteer())
                return;
            Font textRenderer = client.font;
            int screenHeight = context.guiHeight();
            int baseX = 10;
            int baseY = screenHeight - 80;
            Component titleText = Component.translatable("hud.noellesroles.puppeteer.title")
                    .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD);
            context.drawString(textRenderer, titleText, baseX, baseY - 25, 0x9400D3);
            Component phaseText;
            if (puppeteerComp.phase == 1) {
                phaseText = Component.translatable("hud.noellesroles.puppeteer.phase1").withStyle(ChatFormatting.LIGHT_PURPLE);
            } else {
                phaseText = Component.translatable("hud.noellesroles.puppeteer.phase2")
                        .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD);
            }
            context.drawString(textRenderer, phaseText, baseX, baseY - 12, 0xDA70D6);
            if (puppeteerComp.phase == 1) {
                var connection = client.getConnection();
                int totalPlayers = connection != null ? connection.getListedOnlinePlayers().size() : 1;
                int threshold = Math.max(1, totalPlayers / 6);
                Component bodiesText = Component.translatable("hud.noellesroles.puppeteer.bodies_collected",
                        puppeteerComp.collectedBodies, threshold)
                        .withStyle(puppeteerComp.collectedBodies >= threshold ? ChatFormatting.GREEN
                                : ChatFormatting.GRAY);
                context.drawString(textRenderer, bodiesText, baseX, baseY,
                        puppeteerComp.collectedBodies >= threshold ? 0x55FF55 : 0xAAAAAA);
                Component collectText;
                if (puppeteerComp.collectCooldown > 0) {
                    collectText = Component.translatable("hud.noellesroles.puppeteer.collect_cooldown",
                            String.format("%.1f", puppeteerComp.getCollectCooldownSeconds())).withStyle(ChatFormatting.RED);
                } else {
                    collectText = Component.translatable("hud.noellesroles.puppeteer.collect_ready")
                            .withStyle(ChatFormatting.GREEN);
                }
                context.drawString(textRenderer, collectText, baseX, baseY + 12,
                        puppeteerComp.collectCooldown > 0 ? 0xFF5555 : 0x55FF55);
            } else if (puppeteerComp.phase == 2) {
                if (puppeteerComp.isControllingPuppet) {
                    Component controlText = Component.translatable("hud.noellesroles.puppeteer.controlling",
                            String.format("%.0f", puppeteerComp.getPuppetControlSeconds()))
                            .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD);
                    context.drawString(textRenderer, controlText, baseX, baseY, 0xFFFF00);
                    Component returnHint = Component.translatable("message.noellesroles.puppeteer.returned_to_body_tip")
                            .withStyle(ChatFormatting.GOLD);
                    context.drawString(textRenderer, returnHint, baseX, baseY + 12, 0xFFA500);
                } else {
                    Component bodyModeText = Component.translatable("hud.noellesroles.puppeteer.body_mode")
                            .withStyle(ChatFormatting.GRAY);
                    context.drawString(textRenderer, bodyModeText, baseX, baseY, 0x888888);
                    Component abilityText;
                    int remainingPuppets = puppeteerComp.getRemainingPuppetUses();
                    if (puppeteerComp.abilityCooldown > 0) {
                        abilityText = Component.translatable("hud.noellesroles.puppeteer.puppet_cooldown",
                                String.format("%.0f", puppeteerComp.getAbilityCooldownSeconds())).withStyle(ChatFormatting.RED);
                    } else if (remainingPuppets > 0) {
                        abilityText = Component.translatable("hud.noellesroles.puppeteer.puppet_ready", remainingPuppets)
                                .withStyle(ChatFormatting.GREEN);
                    } else {
                        abilityText = Component.translatable("hud.noellesroles.puppeteer.no_puppets")
                                .withStyle(ChatFormatting.DARK_GRAY);
                    }
                    context.drawString(textRenderer, abilityText, baseX, baseY + 12, puppeteerComp.abilityCooldown > 0 ? 0xFF5555
                                    : (remainingPuppets > 0 ? 0x55FF55 : 0x555555));
                }
            }
        });
    }
}
