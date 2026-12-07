// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;
import dev.doctor4t.ratatouille.util.TextUtils;
import io.wifi.starrailexpress.cca.AutoStartComponent;
import io.wifi.starrailexpress.cca.ParticipationComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.InputHandler;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
public class LobbyPlayersRenderer {
    public static void renderHud(Font font, @NotNull LocalPlayer player, @NotNull FakeGuiGraphics guiGraphics) {
        if (SREClient.isInLobby())return;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
        if (!game.isRunning()) {
            Level world = player.level();
            int count = GameUtils.getParticipatingPlayerCount(world);
            int readyPlayerCount = GameUtils.getReadyPlayerCount(world);
            int optedOutCount = GameUtils.getOptedOutPlayerCount(world);
            boolean participating = ParticipationComponent.KEY.get(world).isParticipating(player);
            drawPlayerCountInfo(guiGraphics, font, readyPlayerCount, count, optedOutCount);
            drawParticipationStatus(guiGraphics, font, participating);
            drawAutoStartInfo(guiGraphics, font, world, game);
            drawVotingInfo(guiGraphics, font, world);
            if (!SREClient.isInLobby()) { drawCreditsText(guiGraphics, font); }
        }
    }
    private static void drawPlayerCountInfo(FakeGuiGraphics guiGraphics, Font font, int readyPlayerCount,
            int totalCount, int optedOutCount) {
        int bgWidth = 200;
        int bgHeight = 20;
        int x = (guiGraphics.guiWidth() - bgWidth) / 2;
        int y = 5;
        MutableComponent playerCountText = optedOutCount > 0
                ? Component.translatable("lobby.sre.players.count_with_opted_out", readyPlayerCount, totalCount, optedOutCount)
                : Component.translatable("lobby.sre.players.count", readyPlayerCount, totalCount);
        int textWidth = font.width(playerCountText);
        int textX = x + (bgWidth - textWidth) / 2;
        int textY = y + (bgHeight - font.lineHeight) / 2;
        guiGraphics.drawString(font, playerCountText, textX, textY, 0xFFFFFFFF, false);
    }
    private static void drawParticipationStatus(FakeGuiGraphics guiGraphics, Font font, boolean participating) {
        int bgWidth = 200;
        int bgHeight = 15;
        int x = (guiGraphics.guiWidth() - bgWidth) / 2;
        int y = 22;
        MutableComponent statusText = Component.translatable(
                participating ? "lobby.sre.participation.joined" : "lobby.sre.participation.left");
        int textWidth = font.width(statusText);
        int textX = x + (bgWidth - textWidth) / 2;
        int textY = y + (bgHeight - font.lineHeight) / 2;
        int color = participating ? 0xFF00BC16 : 0xFFFFB000;
        guiGraphics.drawString(font, statusText, textX, textY, color, false);
    }
    private static void drawAutoStartInfo(FakeGuiGraphics guiGraphics, Font font, Level world, SREGameWorldComponent game) {
        AutoStartComponent autoStartComponent = AutoStartComponent.KEY.get(world);
        if (autoStartComponent.isAutoStartActive()) {
            int readyPlayerCount = GameUtils.getReadyPlayerCount(world);
            int bgWidth = 200;
            int bgHeight = 15;
            int x = (guiGraphics.guiWidth() - bgWidth) / 2;
            int y = 40;
            MutableComponent autoStartText;
            int color = 0xFFAAAAAA;
            if (readyPlayerCount >= game.getGameMode().minPlayerCount) {
                int seconds = autoStartComponent.getTime() / 20;
                autoStartText = Component
                        .translatable(seconds <= 0 ? "lobby.autostart.starting" : "lobby.autostart.time", seconds);
                color = 0xFF00BC16;
            } else { autoStartText = Component.translatable("lobby.autostart.active"); }
            int textWidth = font.width(autoStartText);
            int textX = x + (bgWidth - textWidth) / 2;
            int textY = y + (bgHeight - font.lineHeight) / 2;
            guiGraphics.drawString(font, autoStartText, textX, textY, color, false);
        }
    }
    private static void drawVotingInfo(FakeGuiGraphics guiGraphics, Font font, Level world) {}
    private static void drawCreditsText(FakeGuiGraphics context, Font font) {
        Component infoLine4 = Component.translatable("hud.lobby.hint.line4").withStyle(ChatFormatting.WHITE);
        Component infoLine3 = Component.translatable("hud.lobby.hint.line3").withStyle(ChatFormatting.GRAY);
        int screenWidth = context.guiWidth();
        int screenHeight = context.guiHeight();
        int color = 0xFFFFFFFF;
        int rightPadding = 10;
        int bottomPadding = 30;
        int lineHeight = (font.lineHeight + 4);
        int infoWidth3 = font.width(infoLine3);
        context.drawString(font, infoLine3, screenWidth - infoWidth3 - rightPadding,
                screenHeight - bottomPadding - lineHeight * 1, color);
        int infoWidth4 = font.width(infoLine4);
        context.drawString(font, infoLine4, screenWidth - infoWidth4 - rightPadding,
                screenHeight - bottomPadding - lineHeight * 2, color);
        float scale = 0.75f;
        context.pose().pushPose();
        context.pose().translate(0, context.guiHeight(), 0);
        context.pose().scale(scale, scale, 1f);
        int i = 0;
        MutableComponent thanksText = Component.translatable("credits.starrailexpress.thank_you");
        String fallback = "Thank you for playing The Last Voyage of the Harpy Express!\nMe and my team spent a lot of time working\non this mod and we hope you enjoy it.\nIf you do and wish to make a video or stream\nplease make sure to credit my channel,\nvideo and the mod page!\n - RAT / doctor4t";
        if (!thanksText.getString().contains(" - RAT / doctor4t")) { thanksText = Component.literal(fallback); }
        for (Component text : TextUtils.getWithLineBreaks(thanksText)) {
            i++;
            context.drawString(font, text, 10, -90 + 10 * i, 0x80FFFFFF);
        }
        context.pose().popPose();
    }
}
