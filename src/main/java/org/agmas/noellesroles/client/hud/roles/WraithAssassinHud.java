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
import org.agmas.noellesroles.game.roles.killer.wraith_assassin.WraithAssassinPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;

/**
 * Wraith Assassin bottom-left essence &amp; manifestation plaque docked cleanly above {@link StatusEffectRenderer}.
 */
public class WraithAssassinHud {
    private static final int BASE_X = 6;
    private static final int PAD_X = 6;
    private static final int PAD_Y = 5;
    private static final int LINE_STEP = 11;
    private static final int BAR_H = 4;

    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.WRAITH_ASSASSIN_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || client.screen != null
                    || SREClient.isPlayerSpectator() || !SREClient.isPlayerAliveAndInSurvival()) {
                return;
            }
            WraithAssassinPlayerComponent comp = WraithAssassinPlayerComponent.KEY.getNullable(client.player);
            if (comp == null) {
                return;
            }

            Font font = client.font;
            int screenH = context.guiHeight();
            int screenW = context.guiWidth();

            String titleStr = TrainHudChrome.cleanPlainText(
                    Component.translatable("announcement.star.role.wraith_assassin"));
            String energyStr = TrainHudChrome.cleanPlainText(Component.translatable(
                    "hud.noellesroles.wraith_assassin.energy",
                    comp.energy, WraithAssassinPlayerComponent.MAX_ENERGY));
            String costsStr = TrainHudChrome.cleanPlainText(Component.translatable(
                    "hud.noellesroles.wraith_assassin.costs",
                    WraithAssassinPlayerComponent.ASSAULT_COST,
                    WraithAssassinPlayerComponent.WAIL_COST,
                    WraithAssassinPlayerComponent.MANIFEST_COST));
            String cdStr = comp.drainCooldownTicks > 0
                    ? TrainHudChrome.cleanPlainText(Component.translatable(
                            "hud.noellesroles.wraith_assassin.drain_cooldown",
                            Mth.ceil(comp.drainCooldownTicks / 20.0f)))
                    : "";
            String manifestStr = comp.isManifested()
                    ? TrainHudChrome.cleanPlainText(Component.translatable(
                            "hud.noellesroles.wraith_assassin.manifesting",
                            Mth.ceil(comp.manifestTicks / 20.0f)))
                    : "";

            int maxLeftW = Math.max(100, screenW / 2 - 98);
            int maxTextW = Math.max(
                    Math.max(font.width(titleStr), font.width(energyStr)),
                    Math.max(font.width(costsStr), Math.max(font.width(cdStr), font.width(manifestStr))));
            int panelW = Math.min(maxLeftW, Math.max(100, maxTextW + PAD_X * 2));
            int rows = 3 + (!cdStr.isEmpty() ? 1 : 0) + (!manifestStr.isEmpty() ? 1 : 0);
            int panelH = PAD_Y * 2 + rows * LINE_STEP + BAR_H + 3;
            int bottomLimit = StatusEffectRenderer.resolveBottomLeftTopY(screenH);
            int topY = Math.max(44, bottomLimit - panelH);

            TrainHudChrome.drawChamferPlaque(
                    context, BASE_X, topY, panelW, panelH,
                    TrainHudChrome.activeSurfaceTop(),
                    TrainHudChrome.activeSurfaceBottom(),
                    TrainHudChrome.activeBrassDim(),
                    TrainHudChrome.activeBrass());

            int roleAccent = NocturnalUiMotion.liftColorHsl(ModRoles.WRAITH_ASSASSIN.color(), 0.68f, 0.36f, 0.86f);
            float pct = Mth.clamp(comp.getEnergyPercent(), 0.0f, 1.0f);
            int energyCol = resolveEnergyColor(pct);

            int tx = BASE_X + PAD_X;
            int innerW = panelW - PAD_X * 2;
            int cy = topY + PAD_Y;

            TrainHudChrome.drawSafeString(context, font, titleStr, tx, cy, roleAccent, true);
            cy += LINE_STEP;
            TrainHudChrome.drawSafeString(context, font, energyStr, tx, cy, energyCol, true);
            cy += LINE_STEP;

            context.fill(tx - 1, cy - 1, tx + innerW + 1, cy + BAR_H + 1, TrainHudChrome.activeBrassDark());
            context.fill(tx, cy, tx + innerW, cy + BAR_H, TrainHudChrome.GROOVE_BG);
            int fillW = Math.round(innerW * pct);
            if (fillW > 0) {
                context.fill(tx, cy, tx + fillW, cy + BAR_H, energyCol);
            }
            cy += BAR_H + 4;

            if (font.width(costsStr) > innerW) {
                costsStr = font.plainSubstrByWidth(costsStr, Math.max(24, innerW));
            }
            TrainHudChrome.drawSafeString(context, font, costsStr, tx, cy, TrainHudChrome.TEXT_SECONDARY, true);
            cy += LINE_STEP;

            if (!cdStr.isEmpty()) {
                TrainHudChrome.drawSafeString(context, font, cdStr, tx, cy, TrainHudChrome.STATE_DANGER_TEXT, true);
                cy += LINE_STEP;
            }
            if (!manifestStr.isEmpty()) {
                TrainHudChrome.drawSafeString(context, font, manifestStr, tx, cy, TrainHudChrome.activeBrassHi(), true);
            }
        });
    }

    private static int resolveEnergyColor(float percent) {
        if (percent >= 0.80f) {
            return 0xFFC88EFF;
        }
        if (percent >= 0.45f) {
            return 0xFF9A8EFF;
        }
        return TrainHudChrome.STATE_FROZEN;
    }
}
