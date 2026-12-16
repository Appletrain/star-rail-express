// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.client.hud.CommonClientHudRenderer;
import org.agmas.noellesroles.role.ModRoles;

import java.util.List;

/**
 * Train public-address broadcast banner &amp; Broadcaster role cost plaque.
 *
 * <p>Anchors top-center broadcast dispatches dynamically below {@link TrainHudChrome#resolveStatusBarStartY}
 * and lifts the bottom-right broadcaster prompt into a chamfered plaque above the hotbar baseline.</p>
 */
public class BroadcasterHud {
    public static void renderBroadcast(FakeGuiGraphics context, DeltaTracker tickCounter) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) {
            return;
        }
        long nowTime = client.level.getGameTime();
        if (NoellesrolesClient.currentBroadcastMessage == null
                || NoellesrolesClient.currentBroadcastMessage.isEmpty()) {
            return;
        }
        NoellesrolesClient.currentBroadcastMessage.removeIf(info -> nowTime >= info.destroyTime());
        int count = NoellesrolesClient.currentBroadcastMessage.size();
        if (count <= 0) {
            return;
        }

        int screenWidth = context.guiWidth();
        int screenHeight = context.guiHeight();
        int y = Math.max(24, TrainHudChrome.resolveStatusBarStartY(client) + 2);
        int maxWrapW = Math.max(120, (int) (screenWidth * 0.58));
        Font font = client.font;

        for (int i = 0; i < count; i++) {
            if (i >= 1 && (y >= (screenHeight / 2 - 36) || i >= 3) && i < count - 1) {
                Component moreMsg = Component.translatable("message.broadcast.more_message", count - i - 1);
                y = drawBroadcastPlaque(context, font, screenWidth, y, maxWrapW, moreMsg, true);
                i = count - 1;
            }
            var info = NoellesrolesClient.currentBroadcastMessage.get(i);
            y = drawBroadcastPlaque(context, font, screenWidth, y, maxWrapW, info.message(), false);
        }
    }

    private static int drawBroadcastPlaque(
            FakeGuiGraphics g,
            Font font,
            int screenWidth,
            int topY,
            int maxWrapW,
            Component message,
            boolean mutedSummary) {
        List<FormattedCharSequence> lines = font.split(message, maxWrapW);
        if (lines.isEmpty()) {
            return topY;
        }
        int textWidth = 0;
        for (FormattedCharSequence line : lines) {
            textWidth = Math.max(textWidth, font.width(line));
        }
        int padX = 8;
        int padY = 4;
        int lineGap = 2;
        int textBlockH = lines.size() * font.lineHeight + (lines.size() - 1) * lineGap;
        int plaqueW = Math.min(screenWidth - 16, Math.max(48, textWidth + padX * 2 + 10));
        int plaqueH = textBlockH + padY * 2;
        int plaqueX = (screenWidth - plaqueW) / 2;

        TrainHudChrome.drawChamferPlaque(
                g, plaqueX, topY, plaqueW, plaqueH,
                mutedSummary ? TrainHudChrome.activeSurfaceSubTop() : TrainHudChrome.activeSurfaceTop(),
                mutedSummary ? TrainHudChrome.activeSurfaceSubBottom() : TrainHudChrome.activeSurfaceBottom(),
                mutedSummary ? TrainHudChrome.activeBrassDark() : TrainHudChrome.activeBrassDim(),
                TrainHudChrome.activeBrassHi());

        if (!mutedSummary) {
            TrainHudChrome.drawMicroDiamond(g, plaqueX + 5, topY + plaqueH / 2, TrainHudChrome.activeBrassHi());
            TrainHudChrome.drawMicroDiamond(g, plaqueX + plaqueW - 6, topY + plaqueH / 2, TrainHudChrome.activeBrassHi());
        }

        int lineColor = mutedSummary ? TrainHudChrome.TEXT_MUTED : TrainHudChrome.TEXT_PRIMARY;
        int cy = topY + padY;
        for (FormattedCharSequence line : lines) {
            int lw = font.width(line);
            TrainHudChrome.drawSafeString(g, font, line, screenWidth / 2 - lw / 2, cy, lineColor, true);
            cy += font.lineHeight + lineGap;
        }
        return topY + plaqueH + 3;
    }

    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.BROADCASTER_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (client == null || client.player == null || client.screen != null) {
                return;
            }
            Font font = client.font;
            Component line = Component.translatable(
                    "tip.broadcaster.with_cost",
                    NoellesrolesClient.abilityBind.getTranslatedKeyMessage(),
                    50);
            int textW = font.width(line);
            int padX = 6;
            int plaqueH = font.lineHeight + 6;
            int plaqueW = textW + padX * 2;
            int plaqueX = context.guiWidth() - plaqueW - 6;
            int plaqueY = context.guiHeight() - plaqueH - 18 - CommonClientHudRenderer.BOTTOM_RIGHT_HUD_LIFT;
            int roleCol = NocturnalUiMotion.liftColorHsl(ModRoles.BROADCASTER.color(), 0.65f, 0.35f, 0.85f);

            TrainHudChrome.drawChamferPlaque(
                    context, plaqueX, plaqueY, plaqueW, plaqueH,
                    TrainHudChrome.activeSurfaceSubTop(),
                    TrainHudChrome.activeSurfaceSubBottom(),
                    TrainHudChrome.activeBrassDim(),
                    TrainHudChrome.activeBrass());
            TrainHudChrome.drawSafeString(context, font, line, plaqueX + padX, plaqueY + 3, roleCol, true);
        });
    }
}
