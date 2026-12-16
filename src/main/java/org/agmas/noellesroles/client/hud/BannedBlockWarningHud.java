// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.SREClientWarningTickEvents;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;

/**
 * Restricted carriage zone countdown capsule rendered via untranslated {@link TrainHudChrome#drawChamferPlaque}.
 */
public class BannedBlockWarningHud {
    public static void register() {
        CommonHudRenderCallback.EVENT.register((ctx, delta) -> {
            final var role = SREClient.getCachedPlayerRole();
            final var client = Minecraft.getInstance();
            if (role == null || client.player == null || client.level == null) {
                return;
            }
            final var level = client.level;
            if (SREClientWarningTickEvents.bannedBlockPlayerInfo == null
                    || SREClientWarningTickEvents.bannedBlockInfo == null) {
                return;
            }
            long leftTime;
            if (SREGameWorldComponent.isKillerTeamRoleStatic(role)) {
                leftTime = SREClientWarningTickEvents.bannedBlockInfo.deathTimeForKillers()
                        - (level.getGameTime() - SREClientWarningTickEvents.bannedBlockPlayerInfo.standonTick);
            } else {
                leftTime = SREClientWarningTickEvents.bannedBlockInfo.deathTimeForInnocent()
                        - (level.getGameTime() - SREClientWarningTickEvents.bannedBlockPlayerInfo.standonTick);
            }
            if (leftTime <= -100) {
                return;
            }
            if (leftTime < 0) {
                leftTime = 0;
            }

            final var font = client.font;
            final var text = Component.translatable(
                    "message.starrailexpress.banned_blocks.warning",
                    Component.literal(String.valueOf((int) (leftTime / 20))).withStyle(ChatFormatting.GOLD));

            int dotSpan = 7;
            int textW = font.width(text);
            int padX = 7;
            int pillH = 15;
            int pillW = padX * 2 + dotSpan + textW;
            int pillX = (ctx.guiWidth() - pillW) / 2;
            int pillY = Math.max(24, ctx.guiHeight() - 82 - OtherRolesRegister.warningOffset);

            TrainHudChrome.drawChamferPlaque(
                    ctx, pillX, pillY, pillW, pillH,
                    TrainHudChrome.STATE_DANGER_BG,
                    0xE61E090D,
                    TrainHudChrome.STATE_DANGER,
                    TrainHudChrome.STATE_DANGER_TEXT);
            TrainHudChrome.drawMicroDiamond(ctx, pillX + padX + 1, pillY + pillH / 2, TrainHudChrome.STATE_DANGER);
            TrainHudChrome.drawSafeString(
                    ctx, font, text,
                    pillX + padX + dotSpan,
                    pillY + (pillH - font.lineHeight) / 2 + 1,
                    TrainHudChrome.STATE_DANGER_TEXT, true);

            OtherRolesRegister.warningOffset += pillH + 3;
        });
    }
}
