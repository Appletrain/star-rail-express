// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud;

import io.wifi.starrailexpress.client.InputHandler;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.content.vote.client.ClientVoteCache;
import io.wifi.starrailexpress.content.vote.client.VoteScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
import org.agmas.noellesroles.client.screen.FoolTarotVoteScreen;
import org.jetbrains.annotations.Nullable;

/**
 * Active ballot / voting callout plaque anchored dynamically below {@link TrainHudChrome#resolveStatusBarStartY}.
 * Yields immediately whenever {@link VoteScreen} (or {@link FoolTarotVoteScreen}) is open so it never ghosts behind
 * the modal ballot header.
 */
public class VoteHud {

    public static boolean shouldSuppressForScreen(@Nullable Screen screen) {
        return screen instanceof VoteScreen || screen instanceof FoolTarotVoteScreen;
    }

    public static void register() {
        CommonHudRenderCallback.EVENT.register((guiGraphics, deltaTracker) -> {
            if (!ClientVoteCache.isActive()) {
                return;
            }
            final var client = Minecraft.getInstance();
            if (client == null || client.font == null || shouldSuppressForScreen(client.screen)) {
                return;
            }
            final var font = client.font;

            Component presetText = Component.translatable("gui.sre.vote.title", ClientVoteCache.getTitle());
            String keyBindName = InputHandler.getOpenVotingScreenKeybind().getTranslatedKeyMessage().getString();
            Component subtitle = Component.translatable("gui.sre.vote.subtitle", keyBindName);
            int remaining = ClientVoteCache.getRemainingSeconds();
            Component timerText = Component.translatable("gui.sre.vote.remaing_time", remaining);

            String row1 = TrainHudChrome.cleanPlainText(presetText);
            String row2 = TrainHudChrome.cleanPlainText(subtitle);
            String row3 = TrainHudChrome.cleanPlainText(timerText);

            int w1 = font.width(row1);
            int w2 = font.width(row2);
            int w3 = font.width(row3);
            int maxW = Math.max(w1, Math.max(w2, w3));

            int padX = 10;
            int padY = 4;
            int lineStep = font.lineHeight + 2;
            int plaqueW = Math.min(guiGraphics.guiWidth() - 16, Math.max(112, maxW + padX * 2));
            int plaqueH = padY * 2 + font.lineHeight * 3 + 4;
            int plaqueX = (guiGraphics.guiWidth() - plaqueW) / 2;
            int plaqueY = Math.max(30, TrainHudChrome.resolveStatusBarStartY(client) + 2);

            TrainHudChrome.drawChamferPlaque(
                    guiGraphics, plaqueX, plaqueY, plaqueW, plaqueH,
                    TrainHudChrome.activeSurfaceTop(),
                    TrainHudChrome.activeSurfaceBottom(),
                    TrainHudChrome.activeBrassDim(),
                    TrainHudChrome.activeBrassHi());

            int centerX = guiGraphics.guiWidth() / 2;
            int cy = plaqueY + padY;
            int timerCol = remaining <= 10 ? TrainHudChrome.STATE_DANGER_TEXT : TrainHudChrome.STATE_WARN;

            TrainHudChrome.drawSafeString(guiGraphics, font, row1, centerX - w1 / 2, cy, TrainHudChrome.activeBrassHi(), true);
            cy += lineStep;
            TrainHudChrome.drawSafeString(guiGraphics, font, row2, centerX - w2 / 2, cy, TrainHudChrome.TEXT_PRIMARY, true);
            cy += lineStep;
            TrainHudChrome.drawSafeString(guiGraphics, font, row3, centerX - w3 / 2, cy, timerCol, true);
        });
    }
}
