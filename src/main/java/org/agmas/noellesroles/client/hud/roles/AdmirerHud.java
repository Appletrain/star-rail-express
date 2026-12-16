// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;

import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.StatusEffectRenderer;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.game.roles.neutral.admirer.AdmirerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;

/**
 * Admirer bottom-left status &amp; gaze-energy plaque docked cleanly above {@link StatusEffectRenderer}.
 */
public class AdmirerHud {
    private static final int BASE_X = 6;
    private static final int PAD_X = 6;
    private static final int PAD_Y = 5;
    private static final int LINE_STEP = 11;
    private static final int BAR_H = 4;

    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.ADMIRER_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (client == null || client.player == null || client.screen != null || SREClient.isPlayerSpectator()) {
                return;
            }
            AdmirerPlayerComponent admirerComp = AdmirerPlayerComponent.KEY.getNullable(client.player);
            if (admirerComp == null || !admirerComp.isActiveAdmirer() || !SREClient.isPlayerAliveAndInSurvival()) {
                return;
            }

            Font font = client.font;
            int screenH = context.guiHeight();
            int screenW = context.guiWidth();

            String titleStr = TrainHudChrome.cleanPlainText(Component.translatable("hud.noellesroles.admirer.title"));
            boolean hasTarget = admirerComp.boundTargetName != null && !admirerComp.boundTargetName.isEmpty();
            String targetStr = hasTarget
                    ? TrainHudChrome.cleanPlainText(
                            Component.translatable("hud.noellesroles.admirer.target", admirerComp.boundTargetName))
                    : "";
            String energyStr = TrainHudChrome.cleanPlainText(Component.translatable(
                    "hud.noellesroles.admirer.energy", admirerComp.energy, AdmirerPlayerComponent.MAX_ENERGY));

            String statusStr;
            int statusCol;
            if (admirerComp.isGazing) {
                if (admirerComp.gazingTargetCount > 0) {
                    statusStr = TrainHudChrome.cleanPlainText(
                            Component.translatable("hud.noellesroles.admirer.gazing_target"));
                    statusCol = TrainHudChrome.STATE_SAFE;
                } else {
                    statusStr = TrainHudChrome.cleanPlainText(
                            Component.translatable("hud.noellesroles.admirer.gazing_no_target"));
                    statusCol = TrainHudChrome.STATE_WARN;
                }
            } else {
                statusStr = TrainHudChrome.cleanPlainText(Component.translatable("hud.noellesroles.admirer.hint"));
                statusCol = TrainHudChrome.TEXT_MUTED;
            }

            int maxLeftW = Math.max(96, screenW / 2 - 98);
            int maxTextW = Math.max(
                    Math.max(font.width(titleStr), font.width(energyStr)),
                    Math.max(font.width(targetStr), font.width(statusStr)));
            int panelW = Math.min(maxLeftW, Math.max(96, maxTextW + PAD_X * 2));
            int textRows = 3 + (hasTarget ? 1 : 0);
            int panelH = PAD_Y * 2 + textRows * LINE_STEP + BAR_H + 3;
            int bottomLimit = StatusEffectRenderer.resolveBottomLeftTopY(screenH);
            int topY = Math.max(44, bottomLimit - panelH);

            TrainHudChrome.drawChamferPlaque(
                    context, BASE_X, topY, panelW, panelH,
                    TrainHudChrome.activeSurfaceTop(),
                    TrainHudChrome.activeSurfaceBottom(),
                    TrainHudChrome.activeBrassDim(),
                    TrainHudChrome.activeBrass());

            int roleAccent = NocturnalUiMotion.liftColorHsl(ModRoles.ADMIRER.color(), 0.68f, 0.38f, 0.86f);
            float pct = Mth.clamp(admirerComp.getEnergyPercent(), 0.0f, 1.0f);
            int energyColor = resolveEnergyColor(pct, roleAccent);

            int tx = BASE_X + PAD_X;
            int cy = topY + PAD_Y;
            TrainHudChrome.drawSafeString(context, font, titleStr, tx, cy, roleAccent, true);
            cy += LINE_STEP;

            if (hasTarget) {
                TrainHudChrome.drawSafeString(context, font, targetStr, tx, cy, TrainHudChrome.activeBrassHi(), true);
                cy += LINE_STEP;
            }

            TrainHudChrome.drawSafeString(context, font, energyStr, tx, cy, energyColor, true);
            cy += LINE_STEP;

            int barW = panelW - PAD_X * 2;
            context.fill(tx - 1, cy - 1, tx + barW + 1, cy + BAR_H + 1, TrainHudChrome.activeBrassDark());
            context.fill(tx, cy, tx + barW, cy + BAR_H, TrainHudChrome.GROOVE_BG);
            int fillW = Math.round(barW * pct);
            if (fillW > 0) {
                context.fill(tx, cy, tx + fillW, cy + BAR_H, energyColor);
            }
            cy += BAR_H + 4;

            if (font.width(statusStr) > barW) {
                statusStr = font.plainSubstrByWidth(statusStr, Math.max(24, barW));
            }
            TrainHudChrome.drawSafeString(context, font, statusStr, tx, cy, statusCol, true);
        });
    }

    private static int resolveEnergyColor(float percent, int roleAccent) {
        if (percent >= 0.90f) {
            return TrainHudChrome.STATE_DANGER_TEXT;
        } else if (percent >= 0.60f) {
            return TrainHudChrome.STATE_WARN;
        } else if (percent >= 0.30f) {
            return TrainHudChrome.activeBrassHi();
        }
        return roleAccent;
    }
}
