// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;

import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.StatusEffectRenderer;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.innocence.psychologist.PsychologistPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;

/**
 * Psychologist bottom-left therapy status plaque docked cleanly above {@link StatusEffectRenderer}.
 *
 * <p>Replaces hardcoded {@code "San: "} English string and raw {@code 0xFF00FF00} green bar with
 * localized {@code hud.noellesroles.psychologist.sanity} and {@link TrainHudChrome} tokens.</p>
 */
@Environment(EnvType.CLIENT)
public class PsychologistHud {
    private static final int BASE_X = 6;
    private static final int PAD_X = 6;
    private static final int PAD_Y = 5;
    private static final int LINE_STEP = 11;
    private static final int BAR_H = 4;

    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.PSYCHOLOGIST_ID, (context, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (client == null || client.player == null || client.screen != null || SREClient.isPlayerSpectator()) {
                return;
            }
            PsychologistPlayerComponent psychComp = ModComponents.PSYCHOLOGIST.getNullable(client.player);
            SREPlayerMoodComponent selfMood = SREPlayerMoodComponent.KEY.getNullable(client.player);
            if (psychComp == null || selfMood == null) {
                return;
            }

            Font font = client.font;
            int screenH = context.guiHeight();
            int screenW = context.guiWidth();

            float sanity = selfMood.getMood();
            int sanityPercent = Mth.clamp((int) (sanity * 100), 0, 100);
            int sanCol = sanity >= PsychologistPlayerComponent.SANITY_THRESHOLD
                    ? TrainHudChrome.STATE_SAFE
                    : (sanity >= 0.5f ? TrainHudChrome.STATE_WARN : TrainHudChrome.STATE_DANGER_TEXT);

            String titleStr = TrainHudChrome.cleanPlainText(
                    Component.translatable("announcement.star.role.psychologist"));
            String sanStr = TrainHudChrome.cleanPlainText(
                    Component.translatable("hud.noellesroles.psychologist.sanity", sanityPercent, 100));

            String statusStr;
            int statusCol;
            boolean showBar = psychComp.isHealing;
            if (psychComp.isHealing) {
                int healedSeconds = (int) psychComp.getHealingSeconds();
                int totalSeconds = PsychologistPlayerComponent.HEALING_DURATION / 20;
                statusStr = TrainHudChrome.cleanPlainText(Component.translatable(
                        "hud.noellesroles.psychologist.healing",
                        psychComp.healingTargetName, healedSeconds, totalSeconds));
                statusCol = TrainHudChrome.STATE_SAFE;
            } else if (psychComp.cooldown > 0) {
                statusStr = TrainHudChrome.cleanPlainText(Component.translatable(
                        "hud.noellesroles.psychologist.cooldown", psychComp.getCooldownSeconds()));
                statusCol = TrainHudChrome.TEXT_MUTED;
            } else if (sanity >= PsychologistPlayerComponent.SANITY_THRESHOLD) {
                statusStr = TrainHudChrome.cleanPlainText(
                        Component.translatable("hud.noellesroles.psychologist.ready"));
                statusCol = TrainHudChrome.STATE_SAFE;
            } else {
                statusStr = TrainHudChrome.cleanPlainText(
                        Component.translatable("hud.noellesroles.psychologist.not_ready"));
                statusCol = TrainHudChrome.STATE_WARN;
            }

            int maxLeftW = Math.max(100, screenW / 2 - 98);
            int maxTextW = Math.max(font.width(titleStr), Math.max(font.width(sanStr), font.width(statusStr)));
            int panelW = Math.min(maxLeftW, Math.max(100, maxTextW + PAD_X * 2));
            int panelH = PAD_Y * 2 + 3 * LINE_STEP + (showBar ? (BAR_H + 4) : 0);
            int bottomLimit = StatusEffectRenderer.resolveBottomLeftTopY(screenH);
            int topY = Math.max(44, bottomLimit - panelH);

            TrainHudChrome.drawChamferPlaque(
                    context, BASE_X, topY, panelW, panelH,
                    TrainHudChrome.activeSurfaceTop(),
                    TrainHudChrome.activeSurfaceBottom(),
                    TrainHudChrome.activeBrassDim(),
                    TrainHudChrome.activeBrass());

            int roleCol = NocturnalUiMotion.liftColorHsl(ModRoles.PSYCHOLOGIST.color(), 0.68f, 0.35f, 0.85f);
            int tx = BASE_X + PAD_X;
            int innerW = panelW - PAD_X * 2;
            int cy = topY + PAD_Y;

            TrainHudChrome.drawSafeString(context, font, titleStr, tx, cy, roleCol, true);
            cy += LINE_STEP;
            TrainHudChrome.drawSafeString(context, font, sanStr, tx, cy, sanCol, true);
            cy += LINE_STEP;

            if (font.width(statusStr) > innerW) {
                statusStr = font.plainSubstrByWidth(statusStr, Math.max(24, innerW));
            }
            TrainHudChrome.drawSafeString(context, font, statusStr, tx, cy, statusCol, true);

            if (showBar) {
                cy += LINE_STEP;
                float progress = PsychologistPlayerComponent.HEALING_DURATION > 0
                        ? Mth.clamp((float) psychComp.healingTicks / PsychologistPlayerComponent.HEALING_DURATION, 0.0f, 1.0f)
                        : 0.0f;
                int fillW = Math.round(innerW * progress);
                context.fill(tx - 1, cy - 1, tx + innerW + 1, cy + BAR_H + 1, TrainHudChrome.activeBrassDark());
                context.fill(tx, cy, tx + innerW, cy + BAR_H, TrainHudChrome.GROOVE_BG);
                if (fillW > 0) {
                    context.fill(tx, cy, tx + fillW, cy + BAR_H, TrainHudChrome.STATE_SAFE);
                }
            }
        });
    }
}
