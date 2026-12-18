// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.contract.client.HudVisibilityGate;
import dev.doctor4t.ratatouille.util.TextUtils;
import io.wifi.ConfigCompact.ui.ClientUtilScreen;
import io.wifi.ConfigCompact.ui.SettingMenuScreen;
import io.wifi.starrailexpress.cca.AutoStartComponent;
import io.wifi.starrailexpress.cca.ParticipationComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.screen.BackpackScreen;
import io.wifi.starrailexpress.client.gui.screen.CommandMacroEditorScreen;
import io.wifi.starrailexpress.client.gui.screen.CommandMacroScreen;
import io.wifi.starrailexpress.client.gui.screen.CookingMinigameScreen;
import io.wifi.starrailexpress.client.gui.screen.KeyMakingMinigameScreen;
import io.wifi.starrailexpress.client.gui.screen.LockpickMinigameScreen;
import io.wifi.starrailexpress.client.gui.screen.MathMinigameScreen;
import io.wifi.starrailexpress.client.gui.screen.NewspaperScreen;
import io.wifi.starrailexpress.client.gui.screen.NocturnalPauseConsole;
import io.wifi.starrailexpress.client.gui.screen.PhysicalQuestMinigameScreen;
import io.wifi.starrailexpress.client.gui.screen.PlayerStatsScreen;
import io.wifi.starrailexpress.client.gui.screen.SimpleQuestMinigameScreen;
import io.wifi.starrailexpress.client.gui.screen.TicketOfficeShopScreen;
import io.wifi.starrailexpress.client.gui.screen.WaypointManageScreen;
import io.wifi.starrailexpress.client.gui.screen.gamemode.RoleDraftScreen;
import io.wifi.starrailexpress.client.gui.screen.roster.RoleRosterEditScreen;
import io.wifi.starrailexpress.client.gui.screen.roster.RoleRosterViewScreen;
import io.wifi.starrailexpress.content.vote.client.VoteScreen;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.exmo.sre.client.chat.ChatDialogueScreen;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.client.screen.AbstractPixelScreen;
import org.agmas.noellesroles.client.screen.AreaMapScreen;
import org.agmas.noellesroles.client.screen.BroadcasterScreen;
import org.agmas.noellesroles.client.screen.ChefStartGameScreen;
import org.agmas.noellesroles.client.screen.CourierMailReceiveScreen;
import org.agmas.noellesroles.client.screen.CourierScreen;
import org.agmas.noellesroles.client.screen.DeductionBookScreen;
import org.agmas.noellesroles.client.screen.DoomedSinnerFateScreen;
import org.agmas.noellesroles.client.screen.FilterSelectionScreen;
import org.agmas.noellesroles.client.screen.FoolTarotVoteScreen;
import org.agmas.noellesroles.client.screen.GamblerScreen;
import org.agmas.noellesroles.client.screen.GameManagementScreen;
import org.agmas.noellesroles.client.screen.KeyForgeGameScreen;
import org.agmas.noellesroles.client.screen.LockGameScreen;
import org.agmas.noellesroles.client.screen.MathSolverScreen;
import org.agmas.noellesroles.client.screen.ReasonerCompassScreen;
import org.agmas.noellesroles.client.screen.SupplyCrateGui;
import org.agmas.noellesroles.client.screen.TelegrapherScreen;
import org.agmas.noellesroles.client.screen.VendingMachinesGui;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class LobbyPlayersRenderer {
    static final String CREDITS_FALLBACK = "Original Author - RAT / doctor4t";
    static final int CREDITS_BODY_COLOR = 0xB8FFFFFF;
    public static final int WAITING_PLAQUE_TOP_Y = 4;
    public static final int WAITING_PLAQUE_HEIGHT = 28;

    private static boolean pauseScreenCreditsRegistered = false;
    private static boolean renderedInlinePendingAfterRender = false;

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

    public static void clearInlineCreditsLatch() {
        renderedInlinePendingAfterRender = false;
    }

    public static void markCreditsRenderedInline() {
        renderedInlinePendingAfterRender = true;
    }

    private static boolean consumeCreditsRenderedInline() {
        if (renderedInlinePendingAfterRender) {
            renderedInlinePendingAfterRender = false;
            return true;
        }
        return false;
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
                        clearInlineCreditsLatch();
                        return;
                    }
                    if (consumeCreditsRenderedInline()) {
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

    /**
     * Pure layout calculator for the Waiting-Lobby Platform Departure Plaque.
     * Guarantees {@code bottomY = 32 <= 34} across both {@code 640x360} and {@code 480x270},
     * clearing {@code MatchRecordsScreen} ({@code y >= 37}) and {@code MapIntroduceScreen} ({@code y >= 35}).
     */
    public static SleeperModalChrome.Rect computeWaitingLobbyPlaqueBounds(int screenWidth, int row1Width, int row2Width) {
        int maxContentW = Math.max(Math.max(0, row1Width), Math.max(0, row2Width));
        int maxAllowedW = Math.max(120, screenWidth - 16);
        int width = Math.min(maxAllowedW, Math.max(132, maxContentW + 24));
        int x = (screenWidth - width) / 2;
        return new SleeperModalChrome.Rect(x, WAITING_PLAQUE_TOP_Y, width, WAITING_PLAQUE_HEIGHT);
    }

    public static boolean shouldSuppressForScreen(@Nullable Screen screen) {
        if (screen == null) {
            return false;
        }
        if (screen instanceof PauseScreen
                || screen instanceof SettingMenuScreen
                || screen instanceof ClientUtilScreen
                || screen instanceof BackpackScreen
                || screen instanceof TicketOfficeShopScreen
                || screen instanceof VendingMachinesGui
                || screen instanceof SupplyCrateGui
                || screen instanceof FilterSelectionScreen
                || screen instanceof WaypointManageScreen
                || screen instanceof RoleDraftScreen
                || screen instanceof NewspaperScreen
                || screen instanceof PlayerStatsScreen
                || screen instanceof VoteScreen
                || screen instanceof FoolTarotVoteScreen
                || screen instanceof CourierScreen
                || screen instanceof CourierMailReceiveScreen
                || screen instanceof ChatDialogueScreen
                || screen instanceof RoleRosterViewScreen
                || screen instanceof RoleRosterEditScreen
                || screen instanceof DeductionBookScreen
                || screen instanceof AreaMapScreen
                || screen instanceof ReasonerCompassScreen
                || screen instanceof DoomedSinnerFateScreen
                || screen instanceof BroadcasterScreen
                || screen instanceof TelegrapherScreen
                || screen instanceof GamblerScreen
                || screen instanceof GameManagementScreen
                || screen instanceof CommandMacroScreen
                || screen instanceof CommandMacroEditorScreen
                || screen instanceof SimpleQuestMinigameScreen
                || screen instanceof PhysicalQuestMinigameScreen
                || screen instanceof CookingMinigameScreen
                || screen instanceof KeyMakingMinigameScreen
                || screen instanceof MathMinigameScreen
                || screen instanceof LockpickMinigameScreen
                || screen instanceof LockGameScreen
                || screen instanceof ChefStartGameScreen
                || screen instanceof KeyForgeGameScreen
                || screen instanceof MathSolverScreen
                || screen instanceof AbstractPixelScreen) {
            return true;
        }
        if ("io.wifi.starrailexpress.client.gui.screen.roster".equals(screen.getClass().getPackageName())) {
            return true;
        }
        String simpleName = screen.getClass().getSimpleName();
        return simpleName.contains("OptionVote")
                || simpleName.contains("VoteLaunch")
                || simpleName.contains("GameEnd")
                || simpleName.contains("RoleRoster")
                || simpleName.contains("Minigame")
                || simpleName.contains("DrawingBoard")
                || simpleName.contains("NoteScreen")
                || simpleName.contains("DetectiveInspect")
                || simpleName.contains("PostmanHandled");
    }

    public static void renderHud(Font font, @NotNull LocalPlayer player, @NotNull FakeGuiGraphics guiGraphics) {
        if (HudVisibilityGate.suppressed(HudVisibilityGate.Layer.LOBBY)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && shouldSuppressForScreen(mc.screen)) {
            return;
        }
        if (SREClient.isInLobby()) {
            return;
        }
        if (RoundTextRenderer.endTime > 0) {
            return;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
        if (!game.isRunning()) {
            Level world = player.level();
            int count = GameUtils.getParticipatingPlayerCount(world);
            int readyPlayerCount = GameUtils.getReadyPlayerCount(world);
            int optedOutCount = GameUtils.getOptedOutPlayerCount(world);
            boolean participating = ParticipationComponent.KEY.get(world).isParticipating(player);
            drawWaitingLobbyDeparturePlaque(
                    guiGraphics, font, world, game, readyPlayerCount, count, optedOutCount, participating);
            drawVotingInfo(guiGraphics, font, world);
        }
    }

    private static void drawWaitingLobbyDeparturePlaque(
            FakeGuiGraphics g,
            Font font,
            Level world,
            SREGameWorldComponent game,
            int readyPlayerCount,
            int totalCount,
            int optedOutCount,
            boolean participating) {
        MutableComponent playerCountComp = optedOutCount > 0
                ? Component.translatable("lobby.sre.players.count_with_opted_out", readyPlayerCount, totalCount, optedOutCount)
                : Component.translatable("lobby.sre.players.count", readyPlayerCount, totalCount);
        String row1Text = TrainHudChrome.cleanPlainText(playerCountComp);

        MutableComponent partComp = Component.translatable(
                participating ? "lobby.sre.participation.joined" : "lobby.sre.participation.left");
        String partText = TrainHudChrome.cleanPlainText(partComp);
        int partColor = participating ? TrainHudChrome.STATE_SAFE : TrainHudChrome.STATE_WARN;

        String autoText = "";
        int autoColor = TrainHudChrome.TEXT_SECONDARY;
        AutoStartComponent autoStartComponent = AutoStartComponent.KEY.get(world);
        if (autoStartComponent != null && autoStartComponent.isAutoStartActive()) {
            MutableComponent autoComp;
            if (readyPlayerCount >= game.getGameMode().minPlayerCount) {
                int seconds = Math.max(0, autoStartComponent.getTime() / 20);
                autoComp = Component.translatable(
                        seconds <= 0 ? "lobby.autostart.starting" : "lobby.autostart.time", seconds);
                autoColor = TrainHudChrome.STATE_SAFE;
            } else {
                autoComp = Component.translatable("lobby.autostart.active");
                autoColor = TrainHudChrome.TEXT_SECONDARY;
            }
            autoText = TrainHudChrome.cleanPlainText(autoComp);
        }

        int pipSpan = 7;
        int row1W = font.width(row1Text);
        String separator = " · ";
        int sepW = autoText.isEmpty() ? 0 : font.width(separator);
        int autoW = autoText.isEmpty() ? 0 : font.width(autoText);
        int partW = font.width(partText);
        int row2W = pipSpan + partW + sepW + autoW;

        SleeperModalChrome.Rect plaque = computeWaitingLobbyPlaqueBounds(g.guiWidth(), row1W, row2W);
        TrainHudChrome.drawChamferPlaque(
                g, plaque.x(), plaque.y(), plaque.w(), plaque.h(),
                TrainHudChrome.activeSurfaceTop(),
                TrainHudChrome.activeSurfaceBottom(),
                TrainHudChrome.activeBrassDim(),
                TrainHudChrome.activeBrass());

        // Top brass lugs anchoring the platform departure sign
        int lugLeft = plaque.x() + 10;
        int lugRight = plaque.x() + plaque.w() - 12;
        g.fill(lugLeft, 0, lugLeft + 2, plaque.y(), TrainHudChrome.activeBrassDim());
        g.fill(lugRight, 0, lugRight + 2, plaque.y(), TrainHudChrome.activeBrassDim());

        int centerX = plaque.x() + plaque.w() / 2;
        int row1Y = plaque.y() + 4;
        int row1X = centerX - row1W / 2;
        TrainHudChrome.drawMicroDiamond(g, plaque.x() + 6, row1Y + 4, TrainHudChrome.activeBrass());
        TrainHudChrome.drawMicroDiamond(g, plaque.x() + plaque.w() - 7, row1Y + 4, TrainHudChrome.activeBrass());
        TrainHudChrome.drawSafeString(g, font, row1Text, row1X, row1Y, TrainHudChrome.TEXT_PRIMARY, true);

        // 1px subtle bronze hairline separating player roster count from participation/autostart status
        int dividerY = plaque.y() + 14;
        g.fill(plaque.x() + 8, dividerY, plaque.x() + plaque.w() - 8, dividerY + 1, TrainHudChrome.STATUS_STRIP_DIVIDER);

        int row2Y = plaque.y() + 16;
        int row2StartX = centerX - row2W / 2;
        TrainHudChrome.drawMicroDiamond(g, row2StartX + 2, row2Y + 4, partColor);
        int cursorX = row2StartX + pipSpan;
        TrainHudChrome.drawSafeString(g, font, partText, cursorX, row2Y, partColor, true);
        cursorX += partW;
        if (!autoText.isEmpty()) {
            TrainHudChrome.drawSafeString(g, font, separator, cursorX, row2Y, TrainHudChrome.TEXT_MUTED, true);
            cursorX += sepW;
            TrainHudChrome.drawSafeString(g, font, autoText, cursorX, row2Y, autoColor, true);
        }
    }

    private static void drawVotingInfo(FakeGuiGraphics guiGraphics, Font font, Level world) {
    }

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

    public static SleeperModalChrome.Rect computeCreditsPlaqueBounds(CreditsLayout layout, int maxScaledTextWidth) {
        int px = Math.max(2, layout.leftMargin() - 5);
        int py = Math.max(2, layout.headerTopY() - 3);
        int pw = Math.max(48, maxScaledTextWidth + 11);
        int ph = Math.max(14, (layout.bottomY() - layout.headerTopY()) + 6);
        return new SleeperModalChrome.Rect(px, py, pw, ph);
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
        float fade = NocturnalPauseConsole.activePauseAlpha();
        if (fade <= 0.03f) {
            return;
        }
        String line4Plain = TrainHudChrome.cleanPlainText(Component.translatable("hud.lobby.hint.line4"));
        String line3Plain = TrainHudChrome.cleanPlainText(Component.translatable("hud.lobby.hint.line3"));
        MutableComponent thanksText = resolveCreditsThankYouComponent();
        List<? extends Component> bodyLines = TextUtils.getWithLineBreaks(thanksText);

        CreditsLayout layout = computeCreditsLayout(screenWidth, screenHeight, font.lineHeight, bodyLines.size());

        int maxScaledW = Math.max(
                (int) Math.ceil(font.width(line4Plain) * layout.headerScale()),
                (int) Math.ceil(font.width(line3Plain) * layout.headerScale())
        );
        for (Component line : bodyLines) {
            int lw = (int) Math.ceil(font.width(TrainHudChrome.cleanPlainText(line)) * layout.bodyScale());
            if (lw > maxScaledW) {
                maxScaledW = lw;
            }
        }
        SleeperModalChrome.Rect plaque = computeCreditsPlaqueBounds(layout, maxScaledW);

        NocturnalUiMotion.pushUiAlpha(fade);
        try {
            VectorBatch batch = VectorBatch.begin(guiGraphics);
            batch.fillChamferGradientOctagon(
                    plaque.x(), plaque.y(), plaque.w(), plaque.h(), 2.0f, 0xC609101E, 0xDC050912);
            float spineC = NocturnalUiMotion.innerChamfer(2.0f, 0.75f);
            batch.leftSpine(
                    plaque.x() + 0.75f, plaque.y() + 0.75f, 2.0f, plaque.h() - 1.5f,
                    spineC, 0xB8D0A658, 0x788A6A35);
            batch.strokeChamferOctagonRing(
                    plaque.x(), plaque.y(), plaque.w(), plaque.h(), 2.0f, 0.75f,
                    0x72A88344, 0x5E8A6A35, 0x4847371F);
            batch.end();

            int titleCol = NocturnalUiMotion.withSafeTextAlpha(0xFFF0E4C8, NocturnalUiMotion.currentUiAlpha());
            int teamCol = NocturnalUiMotion.withSafeTextAlpha(0xFFAAB6CE, NocturnalUiMotion.currentUiAlpha());
            int bodyCol = NocturnalUiMotion.withSafeTextAlpha(0xFF9C8E75, NocturnalUiMotion.currentUiAlpha());

            int textLeft = layout.leftMargin() + 2;
            if (NocturnalUiMotion.isRenderableTextAlpha(titleCol)) {
                guiGraphics.pose().pushPose();
                guiGraphics.pose().translate(textLeft, layout.headerTopY(), 0.0f);
                guiGraphics.pose().scale(layout.headerScale(), layout.headerScale(), 1.0f);
                guiGraphics.drawString(font, line4Plain, 0, 0, titleCol, true);
                if (NocturnalUiMotion.isRenderableTextAlpha(teamCol)) {
                    guiGraphics.drawString(font, line3Plain, 0, layout.headerLineStep(), teamCol, true);
                }
                guiGraphics.pose().popPose();
            }

            if (!bodyLines.isEmpty() && NocturnalUiMotion.isRenderableTextAlpha(bodyCol)) {
                guiGraphics.pose().pushPose();
                guiGraphics.pose().translate(textLeft, layout.bodyTopY(), 0.0f);
                guiGraphics.pose().scale(layout.bodyScale(), layout.bodyScale(), 1.0f);
                for (int i = 0; i < bodyLines.size(); i++) {
                    String cleanBody = TrainHudChrome.cleanPlainText(bodyLines.get(i));
                    guiGraphics.drawString(font, cleanBody, 0, i * layout.bodyLineStep(), bodyCol, true);
                }
                guiGraphics.pose().popPose();
            }
        } finally {
            guiGraphics.flush();
            NocturnalUiMotion.popUiAlpha();
        }
    }
}
