// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;
import dev.doctor4t.ratatouille.util.TextUtils;
import io.wifi.starrailexpress.cca.AutoStartComponent;
import io.wifi.starrailexpress.cca.ParticipationComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import java.util.List;
public class LobbyPlayersRenderer {
    static final String CREDITS_FALLBACK = "Original Author - RAT / doctor4t";
    static final int CREDITS_BODY_COLOR = 0xB8FFFFFF;
    private static boolean pauseScreenCreditsRegistered = false;

    public record CreditsLayout(
            int leftMargin,
            int bottomMargin,
            float headerScale,
            float bodyScale,
            int headerLineStep,
            int bodyLineStep,
            int sectionGap,
            int headerTopY,
            int bodyTopY,
            int bottomY) {
    }

    public static void registerPauseScreenCredits() {
        if (pauseScreenCreditsRegistered) {
            return;
        }
        pauseScreenCreditsRegistered = true;
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof PauseScreen pauseScreen && pauseScreen.showsPauseMenu()) {
                ScreenEvents.afterRender(screen).register((renderedScreen, guiGraphics, mouseX, mouseY, tickDelta) -> {
                    if (!(renderedScreen instanceof PauseScreen activePause) || !activePause.showsPauseMenu()) {
                        return;
                    }
                    Font font = client.font;
                    if (font == null) {
                        return;
                    }
                    renderPauseScreenCredits(guiGraphics, font, renderedScreen.width, renderedScreen.height);
                });
            }
        });
    }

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

    public static CreditsLayout computeCreditsLayout(int screenWidth, int screenHeight, int fontLineHeight, int bodyLineCount) {
        int safeLineHeight = Math.max(1, fontLineHeight);
        int safeBodyLines = Math.max(0, bodyLineCount);
        boolean compact = screenHeight < 320 || screenWidth < 520;
        int leftMargin = compact ? 8 : 10;
        int bottomMargin = compact ? 6 : 8;
        float headerScale = compact ? 0.75f : 1.0f;
        float bodyScale = safeBodyLines <= 2
                ? headerScale
                : (compact ? 0.55f : 0.75f);
        int headerLineStep = safeLineHeight + 2;
        int bodyLineStep = safeLineHeight + 1;
        int sectionGap = compact ? 3 : 4;

        int headerHeightPx = (int) Math.ceil((headerLineStep + safeLineHeight) * headerScale);
        int bodyHeightPx = safeBodyLines > 0
                ? (int) Math.ceil(((safeBodyLines - 1) * bodyLineStep + safeLineHeight) * bodyScale)
                : 0;
        int effectiveGap = safeBodyLines > 0 ? sectionGap : 0;
        int totalHeightPx = headerHeightPx + effectiveGap + bodyHeightPx;

        int headerTopY = Math.max(4, screenHeight - bottomMargin - totalHeightPx);
        int bodyTopY = headerTopY + headerHeightPx + effectiveGap;
        int bottomY = bodyTopY + bodyHeightPx;

        return new CreditsLayout(
                leftMargin,
                bottomMargin,
                headerScale,
                bodyScale,
                headerLineStep,
                bodyLineStep,
                sectionGap,
                headerTopY,
                bodyTopY,
                bottomY);
    }

    static MutableComponent resolveCreditsThankYouComponent() {
        MutableComponent thanksText = Component.translatable("credits.starrailexpress.thank_you");
        if (!thanksText.getString().contains(" - RAT / doctor4t")) {
            thanksText = Component.literal(CREDITS_FALLBACK);
        }
        return thanksText;
    }

    public static void renderPauseScreenCredits(@NotNull GuiGraphics guiGraphics, @NotNull Font font,
            int screenWidth, int screenHeight) {
        Component infoLine4 = Component.translatable("hud.lobby.hint.line4").withStyle(ChatFormatting.WHITE);
        Component infoLine3 = Component.translatable("hud.lobby.hint.line3").withStyle(ChatFormatting.GRAY);
        MutableComponent thanksText = resolveCreditsThankYouComponent();
        List<? extends Component> bodyLines = TextUtils.getWithLineBreaks(thanksText);

        CreditsLayout layout = computeCreditsLayout(screenWidth, screenHeight, font.lineHeight, bodyLines.size());

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(layout.leftMargin(), layout.headerTopY(), 0.0f);
        guiGraphics.pose().scale(layout.headerScale(), layout.headerScale(), 1.0f);
        guiGraphics.drawString(font, infoLine4, 0, 0, 0xFFFFFFFF, true);
        guiGraphics.drawString(font, infoLine3, 0, layout.headerLineStep(), 0xFFFFFFFF, true);
        guiGraphics.pose().popPose();

        if (!bodyLines.isEmpty()) {
            guiGraphics.pose().pushPose();
            guiGraphics.pose().translate(layout.leftMargin(), layout.bodyTopY(), 0.0f);
            guiGraphics.pose().scale(layout.bodyScale(), layout.bodyScale(), 1.0f);
            for (int i = 0; i < bodyLines.size(); i++) {
                guiGraphics.drawString(font, bodyLines.get(i), 0, i * layout.bodyLineStep(), CREDITS_BODY_COLOR, true);
            }
            guiGraphics.pose().popPose();
        }
    }
}
