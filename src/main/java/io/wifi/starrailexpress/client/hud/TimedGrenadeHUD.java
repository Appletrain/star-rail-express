// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.hud;

import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.content.item.TimedGrenadeItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;

/**
 * Timed grenade live fuse indicator styled as a compact {@link TrainHudChrome} chamfered capsule
 * positioned cleanly below the crosshair and strictly above stamina/hotbar on {@code 480x270}.
 */
public class TimedGrenadeHUD {
    public static void render(GuiGraphics graphics, float partialTick) {
        Minecraft client = Minecraft.getInstance();
        Player player = client.player;
        if (player == null || client.level == null) {
            return;
        }
        if (!(player.getMainHandItem().getItem() instanceof TimedGrenadeItem)
                && !(player.getOffhandItem().getItem() instanceof TimedGrenadeItem)) {
            return;
        }
        int remainingTicks = TimedGrenadeItem.getRemainingFuse(client.level, player.getUUID());
        if (remainingTicks < 0) {
            return;
        }

        float seconds = remainingTicks / 20.0f;
        String text = String.format("%.1fs", seconds);
        int screenW = client.getWindow().getGuiScaledWidth();
        int screenH = client.getWindow().getGuiScaledHeight();
        Font font = client.font;

        boolean urgent = remainingTicks <= 25;
        boolean lowMotion = SleeperModalChrome.isLowMotion();
        boolean highlightUrgent = urgent && (lowMotion || (remainingTicks / 5) % 2 == 0);

        int dotSpan = 7;
        int textWidth = font.width(text);
        int padX = 6;
        int plaqueH = 15;
        int plaqueW = padX * 2 + dotSpan + textWidth;
        int plaqueX = (screenW - plaqueW) / 2;
        int plaqueY = Math.min(screenH / 2 + 38, Math.max(24, screenH - 56));

        int topBg = urgent ? TrainHudChrome.STATE_DANGER_BG : TrainHudChrome.activeSurfaceTop();
        int botBg = urgent ? 0xE61E090D : TrainHudChrome.activeSurfaceBottom();
        int border = urgent ? TrainHudChrome.STATE_DANGER : TrainHudChrome.activeBrassDim();
        int corner = urgent ? TrainHudChrome.STATE_DANGER_TEXT : TrainHudChrome.activeBrass();
        int textCol = highlightUrgent
                ? TrainHudChrome.STATE_DANGER_TEXT
                : (urgent ? TrainHudChrome.STATE_WARN : TrainHudChrome.TEXT_PRIMARY);
        int dotCol = urgent ? TrainHudChrome.STATE_DANGER : TrainHudChrome.STATE_WARN;

        TrainHudChrome.drawChamferPlaque(graphics, plaqueX, plaqueY, plaqueW, plaqueH, topBg, botBg, border, corner);
        TrainHudChrome.drawMicroDiamond(graphics, plaqueX + padX + 1, plaqueY + plaqueH / 2, dotCol);
        TrainHudChrome.drawSafeString(
                graphics, font, text,
                plaqueX + padX + dotSpan,
                plaqueY + (plaqueH - font.lineHeight) / 2 + 1,
                textCol, true);
    }
}
