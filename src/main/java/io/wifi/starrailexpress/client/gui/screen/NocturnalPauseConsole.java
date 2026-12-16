// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.ConfigCompact.ui.SettingMenuScreen;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.LobbyPlayersRenderer;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.Spring1D;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.gui.screen.ingame.DrawableGet;
import io.wifi.utils.client.betterrender.OptimizedTextRenderer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.screen.RoleIntroScreenRegistry;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * 「星夜列车 · 午夜车厢乘务暂停与中控台」— {@link PauseScreen} 原位无损视觉与弹簧动效总控。
 *
 * <p>严格保持 {@code Minecraft.getInstance().screen instanceof PauseScreen == true} 与原版 {@link Button}
 * 实例身份、焦点树及左键立即响应契约（100% 兼容 {@code DroneInputLatch}、选项按键绑定等全部下游钩子），
 * 零 1.21 高斯模糊、零图集像素增长，100% 即时 {@code POSITION_COLOR} 程序化几何绘制。</p>
 */
@Environment(EnvType.CLIENT)
public final class NocturnalPauseConsole {

    // ==================== 1. 材质色彩与动效常量 ====================

    public static final int CONSOLE_CHAMFER = 6;
    public static final float ROW_STAGGER_MS = 24.0f;
    public static final float ROW_STAGGER_DURATION_MS = 145.0f;
    public static final float CURSOR_SPRING_OMEGA = 28.0f;
    public static final float CURSOR_SPRING_ZETA = 0.90f;
    public static final float BUTTON_SPRING_OMEGA = 26.0f;
    public static final float BUTTON_SPRING_ZETA = 0.86f;
    public static final float ESC_EXIT_DURATION_SEC = 0.125f;

    /** Dedicated left rail gutter & inter-column cursor clearance constants. */
    public static final float CURSOR_TARGET_OFFSET_X = 4.3f;
    public static final float CURSOR_LOCAL_MIN_X = -1.9f;
    public static final float CURSOR_LOCAL_MAX_X = 2.6f;

    /** Velvet Garnet & Antique Copper Warning Trim (Anti-Misclick Disconnect Bay). */
    public static final int GARNET_FILL_TOP = 0xF22A1118;
    public static final int GARNET_FILL_BOT = 0xF817090E;
    public static final int GARNET_HOVER_TOP = 0xF63C1822;
    public static final int GARNET_HOVER_BOT = 0xFA230D14;
    public static final int GARNET_BORDER_HI = 0xFFE68383;
    public static final int GARNET_BORDER_MID = 0xFFD46A6A;
    public static final int GARNET_BORDER_SHADOW = 0xFF8F3E42;
    public static final int GARNET_TEXT = 0xFFF2C2C0;
    public static final int GARNET_TEXT_HOVER = 0xFFFFE2E0;

    /** Phase Jewel Colors. */
    public static final int JEWEL_LOBBY = 0xFFD0A658;
    public static final int JEWEL_ACTIVE = 0xFF63C795;
    public static final int JEWEL_SPECTATOR = 0xFF7CC6E8;
    public static final int JEWEL_LOUNGE = 0xFFAAB9DA;

    // ==================== 2. L2 配置中心桥接与视觉审计钩子 ====================

    private static volatile @Nullable Consumer<Screen> configCenterOpener = null;
    private static volatile @Nullable BooleanSupplier configCenterPredicate = null;

    private static volatile boolean pendingPauseAuditSeek = false;
    private static volatile float pendingPauseAuditPhase = 0.0f;
    private static volatile boolean pendingPauseAuditExiting = false;

    private static volatile boolean hasAuditContextOverride = false;
    private static volatile @Nullable String auditPhaseLabel = null;
    private static volatile @Nullable String auditRouteLabel = null;
    private static volatile @Nullable String auditModeLabel = null;
    private static volatile @Nullable String auditRoleLabel = null;
    private static volatile int auditRoleColorRgb = 0;

    private static final Map<PauseScreen, PauseSessionState> SESSIONS =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile @Nullable PauseSessionState activeSession = null;

    private NocturnalPauseConsole() {
    }

    public static void setConfigCenterOpener(@Nullable Consumer<Screen> opener) {
        configCenterOpener = opener;
    }

    public static void setConfigCenterPredicate(@Nullable BooleanSupplier visiblePredicate) {
        configCenterPredicate = visiblePredicate;
    }

    public static boolean isConfigCenterAvailable() {
        Consumer<Screen> opener = configCenterOpener;
        if (opener == null) {
            return false;
        }
        BooleanSupplier pred = configCenterPredicate;
        if (pred == null) {
            return true;
        }
        try {
            return pred.getAsBoolean();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void seekPauseTransitionForAudit(float normalizedPhase, boolean exiting) {
        pendingPauseAuditSeek = true;
        pendingPauseAuditPhase = Mth.clamp(normalizedPhase, 0.0f, 1.0f);
        pendingPauseAuditExiting = exiting;
        PauseSessionState session = activeSession;
        if (session != null) {
            session.transition.seekForAudit(pendingPauseAuditPhase, pendingPauseAuditExiting);
        }
    }

    public static void clearPauseAuditSeek() {
        pendingPauseAuditSeek = false;
        PauseSessionState session = activeSession;
        if (session != null) {
            session.transition.clearAuditFreeze();
        }
    }

    public static void setAuditContextOverride(
            @Nullable String phaseLabel,
            @Nullable String routeLabel,
            @Nullable String modeLabel,
            @Nullable String roleLabel,
            int roleColorRgb
    ) {
        if (phaseLabel == null && routeLabel == null && modeLabel == null && roleLabel == null && roleColorRgb == 0) {
            clearAuditContextOverride();
            return;
        }
        auditPhaseLabel = phaseLabel;
        auditRouteLabel = routeLabel;
        auditModeLabel = modeLabel;
        auditRoleLabel = roleLabel;
        auditRoleColorRgb = roleColorRgb;
        hasAuditContextOverride = true;
    }

    public static void clearAuditContextOverride() {
        hasAuditContextOverride = false;
        auditPhaseLabel = null;
        auditRouteLabel = null;
        auditModeLabel = null;
        auditRoleLabel = null;
        auditRoleColorRgb = 0;
    }

    /**
     * Returns current active {@link PauseScreen} transition alpha (or {@code 1.0f} when settled/inactive)
     * so companion overlays such as {@link LobbyPlayersRenderer#renderPauseScreenCredits} fade in harmony.
     */
    public static float activePauseAlpha() {
        PauseSessionState session = activeSession;
        if (session == null) {
            return 1.0f;
        }
        Minecraft mc = null;
        try {
            mc = Minecraft.getInstance();
        } catch (Throwable ignored) {
        }
        if (mc != null && !(mc.screen instanceof PauseScreen)) {
            return 1.0f;
        }
        return Mth.clamp(session.transition.alpha(), 0.0f, 1.0f);
    }

    public static float cursorAnchorX(int buttonX) {
        return buttonX - CURSOR_TARGET_OFFSET_X;
    }

    public static float cursorVisualLeft(float anchorX) {
        return anchorX + CURSOR_LOCAL_MIN_X;
    }

    public static float cursorVisualRight(float anchorX) {
        return anchorX + CURSOR_LOCAL_MAX_X;
    }

    // ==================== 3. 纯函数自适应布局求解器 & 班次态势快照 ====================

    public record ConsoleLayout(
            Rect console,
            Rect header,
            Rect telemetryBar,
            Rect buttonBay,
            Rect resumeSlot,
            List<Rect> quickSlots,
            List<Rect> gridRowBounds,
            int safetyRuleY,
            @Nullable Rect disconnectSlot,
            int rowHeight,
            int rowGap,
            int colGap,
            boolean compact
    ) {
        public Rect gridCell(int rowIndex, int colIndex, int colsInRow) {
            Rect row = gridRowBounds.get(Mth.clamp(rowIndex, 0, Math.max(0, gridRowBounds.size() - 1)));
            if (colsInRow <= 1) {
                return row;
            }
            int cellW = (row.w() - colGap * (colsInRow - 1)) / colsInRow;
            int cx = row.x() + colIndex * (cellW + colGap);
            int cw = (colIndex == colsInRow - 1) ? (row.right() - cx) : cellW;
            return new Rect(cx, row.y(), cw, row.h());
        }
    }

    /**
     * Solves zero-collision pause console geometry across {@code 960x540}, {@code 854x480}, {@code 640x360},
     * {@code 480x270} ({@code y in [10, 236]}), and {@code 427x240}, providing a dedicated left rail gutter
     * ({@code bayInsetLeft = 9..10px}) and {@code 8px} inter-column gap for the sliding brass rail cursor
     * while guaranteeing strict clearance above {@link LobbyPlayersRenderer#computeCreditsLayout}.
     */
    public static ConsoleLayout solveConsoleLayout(
            int screenW,
            int screenH,
            int gridRowCount,
            boolean hasQuickRow,
            boolean hasDisconnect
    ) {
        int safeGridRows = Math.max(0, gridRowCount);
        boolean compact = screenH < 310 || screenW < 520;
        boolean ultraCompact = screenH < 252;

        LobbyPlayersRenderer.CreditsLayout conciseCredits =
                LobbyPlayersRenderer.computeCreditsLayout(screenW, screenH, 9, 1);
        int creditsCeiling = Math.max(150, conciseCredits.headerTopY() - (ultraCompact ? 4 : 6));

        int topMin = ultraCompact ? 8 : (compact ? 10 : 14);
        int maxBottom = compact
                ? Math.min(screenH - 34, Math.min(235, creditsCeiling))
                : Math.min(screenH - 42, creditsCeiling);
        if (screenH >= 340 && screenH <= 375) {
            // Keep 640x360 console cleanly above even 8-line resource-pack credits (y = 266) when possible
            maxBottom = Math.min(maxBottom, 260);
        }
        maxBottom = Math.max(topMin + 132, maxBottom);

        int padX = compact ? 11 : 13;
        int bayInsetLeft = compact ? 9 : 10;
        int bayInsetRight = compact ? 5 : 6;
        int targetConsoleW = compact ? 262 : 280;
        int consoleW = Math.min(Math.max(204, screenW - 20), targetConsoleW);

        int headerH = ultraCompact ? 18 : (compact ? 20 : 24);
        int telemetryH = ultraCompact ? 15 : (compact ? 16 : 19);
        int sectionGap = ultraCompact ? 2 : (compact ? 3 : 4);
        int bayPadV = ultraCompact ? 3 : (compact ? 4 : 5);
        int rowH = ultraCompact ? 16 : (compact ? 18 : 20);
        int rowGap = ultraCompact ? 2 : (compact ? 3 : 4);
        int safetyGap = hasDisconnect ? (ultraCompact ? 5 : (compact ? 6 : 8)) : 0;
        int bottomPad = ultraCompact ? 4 : (compact ? 5 : 6);
        int colGap = 8;

        int availH = maxBottom - topMin;
        int consoleH = computeTotalConsoleHeight(
                headerH, telemetryH, sectionGap, bayPadV, rowH, rowGap,
                safeGridRows, hasQuickRow, hasDisconnect, safetyGap, bottomPad);

        // Adaptive compression if third-party mods inject extra rows on compact viewports
        while (consoleH > availH && (rowGap > 2 || sectionGap > 2 || bayPadV > 3 || safetyGap > 4)) {
            if (rowGap > 2) rowGap--;
            if (sectionGap > 2) sectionGap--;
            if (bayPadV > 3) bayPadV--;
            if (hasDisconnect && safetyGap > 4) safetyGap--;
            consoleH = computeTotalConsoleHeight(
                    headerH, telemetryH, sectionGap, bayPadV, rowH, rowGap,
                    safeGridRows, hasQuickRow, hasDisconnect, safetyGap, bottomPad);
        }
        while (consoleH > availH && rowH > 14) {
            rowH--;
            if (headerH > 17) headerH--;
            if (telemetryH > 14) telemetryH--;
            if (bottomPad > 3) bottomPad--;
            consoleH = computeTotalConsoleHeight(
                    headerH, telemetryH, sectionGap, bayPadV, rowH, rowGap,
                    safeGridRows, hasQuickRow, hasDisconnect, safetyGap, bottomPad);
        }

        int consoleX = (screenW - consoleW) / 2;
        int usableSpan = Math.max(0, maxBottom - topMin - consoleH);
        // Slightly upper-weighted optical balance (~38% top / 62% bottom) keeps lower credits spacious
        int consoleY = topMin + Math.round(usableSpan * 0.38f);

        Rect console = new Rect(consoleX, consoleY, consoleW, consoleH);
        Rect header = new Rect(consoleX, consoleY, consoleW, headerH);

        int cursorY = consoleY + headerH + sectionGap;
        Rect telemetry = new Rect(consoleX + padX, cursorY, consoleW - padX * 2, telemetryH);
        cursorY += telemetryH + sectionGap;

        int bayX = consoleX + padX;
        int bayW = consoleW - padX * 2;
        int innerX = bayX + bayInsetLeft;
        int innerW = bayW - bayInsetLeft - bayInsetRight;
        int bayTop = cursorY;

        cursorY += bayPadV;
        Rect resumeSlot = new Rect(innerX, cursorY, innerW, rowH);
        cursorY += rowH;

        List<Rect> quickSlots = new ArrayList<>(hasQuickRow ? 3 : 0);
        if (hasQuickRow) {
            cursorY += rowGap;
            int qW = (innerW - colGap * 2) / 3;
            for (int i = 0; i < 3; i++) {
                int qx = innerX + i * (qW + colGap);
                int w = (i == 2) ? (innerX + innerW - qx) : qW;
                quickSlots.add(new Rect(qx, cursorY, w, rowH));
            }
            cursorY += rowH;
        }

        List<Rect> gridRows = new ArrayList<>(safeGridRows);
        for (int r = 0; r < safeGridRows; r++) {
            cursorY += rowGap;
            gridRows.add(new Rect(innerX, cursorY, innerW, rowH));
            cursorY += rowH;
        }

        int safetyRuleY = cursorY + safetyGap / 2;
        Rect disconnectSlot = null;
        if (hasDisconnect) {
            cursorY += safetyGap;
            disconnectSlot = new Rect(innerX, cursorY, innerW, rowH);
            cursorY += rowH;
        }

        cursorY += bayPadV;
        Rect buttonBay = new Rect(bayX, bayTop, bayW, cursorY - bayTop);

        return new ConsoleLayout(
                console, header, telemetry, buttonBay, resumeSlot,
                Collections.unmodifiableList(quickSlots),
                Collections.unmodifiableList(gridRows),
                safetyRuleY, disconnectSlot, rowH, rowGap, colGap, compact
        );
    }

    private static int computeTotalConsoleHeight(
            int headerH,
            int telemetryH,
            int sectionGap,
            int bayPadV,
            int rowH,
            int rowGap,
            int gridRows,
            boolean hasQuickRow,
            boolean hasDisconnect,
            int safetyGap,
            int bottomPad
    ) {
        int mainRows = 1 + (hasQuickRow ? 1 : 0) + gridRows;
        int bayH = bayPadV * 2
                + mainRows * rowH
                + Math.max(0, mainRows - 1) * rowGap
                + (hasDisconnect ? (safetyGap + rowH) : 0);
        return headerH + sectionGap + telemetryH + sectionGap + bayH + bottomPad;
    }

    public record ShiftTelemetry(
            String phaseLabel,
            int phaseJewelRgb,
            String routeLabel,
            String modeLabel,
            String roleLabel,
            int liftedRoleRgb
    ) {
        public String combinedRouteAndMode() {
            if (modeLabel == null || modeLabel.isBlank()) {
                return routeLabel != null ? routeLabel : "";
            }
            if (routeLabel == null || routeLabel.isBlank()) {
                return modeLabel;
            }
            if (routeLabel.equals(modeLabel)) {
                return routeLabel;
            }
            return modeLabel + " · " + routeLabel;
        }
    }

    /**
     * Resolves current shift phase, route short name, game mode, and strictly local-player-only role wax badge.
     */
    public static ShiftTelemetry resolveShiftTelemetry(@Nullable Minecraft mc) {
        String phase = tr("screen.starrailexpress.pause.phase.lobby", "Waiting Lobby");
        int phaseJewel = JEWEL_LOBBY;
        String route = tr("screen.starrailexpress.pause.route.standby", "Starlight Line");
        String mode = tr("screen.starrailexpress.pause.mode.standard", "Standard Shift");
        String roleText = tr("screen.starrailexpress.pause.role.lobby_passenger", "Boarding Guest");
        int roleWax = SleeperModalChrome.BRASS;

        try {
            if (mc != null && mc.level != null) {
                boolean lobby = SREClient.isInLobby();
                boolean running = SREClient.gameComponent != null && SREClient.gameComponent.isRunning();

                if (lobby || SREClient.gameComponent == null) {
                    phase = tr("screen.starrailexpress.pause.phase.lobby", "Waiting Lobby");
                    phaseJewel = JEWEL_LOBBY;
                } else if (running) {
                    boolean spectating = mc.player != null
                            && (mc.player.isSpectator() || !SREClient.isPlayerAliveAndInSurvival());
                    if (spectating) {
                        phase = tr("screen.starrailexpress.pause.phase.spectating", "Spectating");
                        phaseJewel = JEWEL_SPECTATOR;
                    } else {
                        phase = tr("screen.starrailexpress.pause.phase.active", "Active Voyage");
                        phaseJewel = JEWEL_ACTIVE;
                    }
                } else {
                    phase = tr("screen.starrailexpress.pause.phase.lounge", "Lounge Car");
                    phaseJewel = JEWEL_LOUNGE;
                }

                if (SREClient.areaComponent != null
                        && SREClient.areaComponent.mapDisplayName != null
                        && !SREClient.areaComponent.mapDisplayName.isBlank()) {
                    Component mapComp = Component.translatable(
                            "message.tip.map_name",
                            Component.translatable(SREClient.areaComponent.mapDisplayName));
                    String extracted = TrainHudChrome.extractMapShortName(mapComp);
                    if (!extracted.isBlank()) {
                        route = extracted;
                    }
                }

                if (SREClient.gameComponent != null && SREClient.gameComponent.gameMode != null) {
                    String modeClean = TrainHudChrome.cleanPlainText(SREClient.gameComponent.gameMode.getName());
                    if (!modeClean.isBlank()) {
                        mode = modeClean;
                    }
                }

                // Strictly anti-leak: ONLY inspect the local player's own role during an active match
                if (!lobby && running && mc.player != null) {
                    SRERole selfRole = SREClient.getCachedPlayerRole();
                    if (selfRole == null && SREClient.gameComponent != null) {
                        selfRole = SREClient.gameComponent.getRole(mc.player);
                    }
                    if (selfRole != null) {
                        String rn = TrainHudChrome.cleanPlainText(RoleUtils.getRoleName(selfRole));
                        if (!rn.isBlank()) {
                            roleText = rn;
                        }
                        roleWax = NocturnalUiMotion.liftColorHsl(selfRole.color(), 0.56f, 0.68f, 0.88f);
                    } else if (mc.player.isSpectator() || !SREClient.isPlayerAliveAndInSurvival()) {
                        roleText = tr("screen.starrailexpress.pause.role.spectator", "Carriage Observer");
                        roleWax = JEWEL_SPECTATOR;
                    }
                }
            }
        } catch (Throwable ignored) {
        }

        if (hasAuditContextOverride) {
            if (auditPhaseLabel != null && !auditPhaseLabel.isBlank()) {
                phase = auditPhaseLabel.trim();
                phaseJewel = inferJewelFromPhaseLabel(phase, auditRoleColorRgb);
            }
            if (auditRouteLabel != null && !auditRouteLabel.isBlank()) {
                route = auditRouteLabel.trim();
            }
            if (auditModeLabel != null && !auditModeLabel.isBlank()) {
                mode = auditModeLabel.trim();
            }
            if (auditRoleLabel != null && !auditRoleLabel.isBlank()) {
                roleText = auditRoleLabel.trim();
            }
            if (auditRoleColorRgb != 0) {
                roleWax = NocturnalUiMotion.liftColorHsl(auditRoleColorRgb, 0.56f, 0.68f, 0.88f);
            }
        }

        return new ShiftTelemetry(phase, phaseJewel, route, mode, roleText, roleWax);
    }

    private static int inferJewelFromPhaseLabel(String label, int roleRgb) {
        String lower = label.toLowerCase();
        if (label.contains("大厅") || lower.contains("lobby")) {
            return JEWEL_LOBBY;
        }
        if (label.contains("旁观") || lower.contains("spectat") || lower.contains("observ")) {
            return JEWEL_SPECTATOR;
        }
        if (label.contains("休息") || lower.contains("lounge")) {
            return JEWEL_LOUNGE;
        }
        if (roleRgb != 0) {
            return NocturnalUiMotion.liftColorHsl(roleRgb, 0.56f, 0.68f, 0.88f);
        }
        return JEWEL_ACTIVE;
    }

    private static String tr(String key, String fallback) {
        try {
            String resolved = TrainHudChrome.cleanPlainText(Component.translatable(key));
            if (!resolved.isBlank() && !resolved.equals(key)) {
                return resolved;
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    // ==================== 4. 会话状态与快捷指令微钮 ====================

    private enum ButtonRole {
        PRIMARY_RESUME,
        QUICK_ROLES,
        QUICK_ROUTES,
        QUICK_SETTINGS,
        UTILITY_GRID,
        SATELLITE_ICON,
        DANGER_DISCONNECT
    }

    private static final class ButtonSpringState {
        final Spring1D hover = new Spring1D(0.0f);
        final Spring1D press = new Spring1D(0.0f);
        int originalWidth = 200;
        int rowOrder = 0;
        ButtonRole role = ButtonRole.UTILITY_GRID;
    }

    private static final class QuickConsoleButton extends Button {
        final ButtonRole quickRole;

        QuickConsoleButton(Component message, ButtonRole quickRole, OnPress onPress) {
            super(0, 0, 72, 18, message, onPress, DEFAULT_NARRATION);
            this.quickRole = quickRole;
        }
    }

    private static final class PauseSessionState {
        final ModalTransition transition = new ModalTransition();
        final Spring1D cursorX = new Spring1D(0.0f);
        final Spring1D cursorY = new Spring1D(0.0f);
        final Map<AbstractWidget, ButtonSpringState> widgetStates = new IdentityHashMap<>();
        boolean initializedOnce = false;
        boolean cursorSnapped = false;
        long lastSpringFrameMs = -1L;

        @Nullable QuickConsoleButton quickRolesBtn;
        @Nullable QuickConsoleButton quickRoutesBtn;
        @Nullable QuickConsoleButton quickSettingsBtn;
        @Nullable ConsoleLayout cachedLayout;
        @Nullable AbstractWidget activeCursorTarget;
        final List<AbstractWidget> orderedConsoleButtons = new ArrayList<>();
        final List<AbstractWidget> satelliteButtons = new ArrayList<>();
    }

    private static PauseSessionState getOrCreateSession(PauseScreen screen) {
        PauseSessionState state = SESSIONS.get(screen);
        if (state == null) {
            state = new PauseSessionState();
            SESSIONS.put(screen, state);
        }
        activeSession = state;
        return state;
    }

    // ==================== 5. PauseScreen 生命周期与输入挂钩 ====================

    public static void onPauseScreenInit(PauseScreen pauseScreen) {
        OptimizedTextRenderer.INSTANCE.markTickDirty();
        LobbyPlayersRenderer.clearInlineCreditsLatch();
        PauseSessionState state = getOrCreateSession(pauseScreen);
        if (!state.initializedOnce) {
            state.initializedOnce = true;
            state.cursorSnapped = false;
            state.lastSpringFrameMs = -1L;
            if (pendingPauseAuditSeek) {
                state.transition.seekForAudit(pendingPauseAuditPhase, pendingPauseAuditExiting);
            } else {
                state.transition.open(SleeperModalChrome.isLowMotion());
            }
        } else if (pendingPauseAuditSeek) {
            state.transition.seekForAudit(pendingPauseAuditPhase, pendingPauseAuditExiting);
        }
        SleeperModalChrome.registerActiveTransition(state.transition);

        if (!pauseScreen.showsPauseMenu()) {
            hideVanillaTitleWidgets(pauseScreen);
            return;
        }

        // Build and attach the 3 HabiTrain quick-access buttons directly as PauseScreen children
        state.quickRolesBtn = new QuickConsoleButton(
                Component.translatable("screen.starrailexpress.pause.quick.roles"),
                ButtonRole.QUICK_ROLES,
                btn -> openRoleDossier(pauseScreen)
        );
        state.quickRoutesBtn = new QuickConsoleButton(
                Component.translatable("screen.starrailexpress.pause.quick.routes"),
                ButtonRole.QUICK_ROUTES,
                btn -> {
                    Minecraft mc = Minecraft.getInstance();
                    if (mc != null) {
                        mc.setScreen(new MapIntroduceScreen(pauseScreen));
                    }
                }
        );
        state.quickSettingsBtn = new QuickConsoleButton(
                resolveQuickSettingsLabel(),
                ButtonRole.QUICK_SETTINGS,
                btn -> openTrainSettingsOrConfigCenter(pauseScreen)
        );

        pauseScreen.addRenderableWidget(state.quickRolesBtn);
        pauseScreen.addRenderableWidget(state.quickRoutesBtn);
        pauseScreen.addRenderableWidget(state.quickSettingsBtn);

        reorderFocusSequence(pauseScreen, state);
        syncAndLayoutWidgets(pauseScreen, state);

        // Register screen-scoped keyboard & mouse hooks (zero non-inject methods needed in PauseScreenMixin!)
        ScreenKeyboardEvents.allowKeyPress(pauseScreen).register((scr, keyCode, scanCode, modifiers) ->
                handleAllowKeyPress(pauseScreen, state, keyCode));
        ScreenMouseEvents.allowMouseClick(pauseScreen).register((scr, mx, my, button) ->
                !state.transition.isClosing());
    }

    private static boolean handleAllowKeyPress(PauseScreen pauseScreen, PauseSessionState state, int keyCode) {
        if (SleeperModalChrome.handleGlobalHotkeys(keyCode)) {
            return false;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && pauseScreen.showsPauseMenu()) {
            if (SleeperModalChrome.isLowMotion()) {
                return true; // Immediate 0ms close in F6 low-motion mode
            }
            if (state.transition.isClosing()) {
                state.transition.forceFinishClose();
                return false;
            }
            pauseScreen.clearFocus();
            state.transition.beginClose(pauseScreen::onClose, false);
            return false;
        }
        return !state.transition.isClosing();
    }

    private static Component resolveQuickSettingsLabel() {
        return Component.translatable(isConfigCenterAvailable()
                ? "screen.starrailexpress.pause.quick.config_center"
                : "screen.starrailexpress.pause.quick.settings");
    }

    private static void openRoleDossier(PauseScreen pauseScreen) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        SRERole role = null;
        if (!SREClient.isInLobby() && SREClient.isGameRunning()) {
            role = SREClient.getCachedPlayerRole();
            if (role == null && mc.player != null && SREClient.gameComponent != null) {
                role = SREClient.gameComponent.getRole(mc.player);
            }
        }
        if (role != null && RoleIntroScreenRegistry.openRoleInCurrentMode(mc, pauseScreen, role)) {
            return;
        }
        if (RoleIntroScreenRegistry.open(mc, pauseScreen)) {
            return;
        }
        mc.setScreen(new SettingMenuScreen(pauseScreen, true));
    }

    private static void openTrainSettingsOrConfigCenter(PauseScreen pauseScreen) {
        Consumer<Screen> opener = configCenterOpener;
        if (opener != null && isConfigCenterAvailable()) {
            opener.accept(pauseScreen);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc != null) {
            mc.setScreen(new SettingMenuScreen(pauseScreen, true));
        }
    }

    private static void hideVanillaTitleWidgets(PauseScreen pauseScreen) {
        List<Renderable> drawables = ((DrawableGet) pauseScreen).getDrawable();
        for (Renderable r : drawables) {
            if (r instanceof StringWidget sw) {
                sw.visible = false;
                sw.active = false;
            }
        }
    }

    /**
     * Orders {@link Screen#children()} once at the end of {@code init()} so Tab focus traverses
     * {@code Back to Game -> 3 Quick Actions -> Vanilla Grid -> Disconnect} in natural top-to-bottom order.
     */
    private static void reorderFocusSequence(PauseScreen pauseScreen, PauseSessionState state) {
        List<GuiEventListener> snapshot = new ArrayList<>(pauseScreen.children());
        AbstractWidget resume = null;
        AbstractWidget disconnect = pauseScreen.disconnectButton;
        List<GuiEventListener> middle = new ArrayList<>();

        for (GuiEventListener listener : snapshot) {
            if (listener instanceof StringWidget sw) {
                sw.visible = false;
                sw.active = false;
                continue;
            }
            if (listener == state.quickRolesBtn
                    || listener == state.quickRoutesBtn
                    || listener == state.quickSettingsBtn) {
                continue;
            }
            if (listener instanceof AbstractWidget aw) {
                if (resume == null && isReturnToGameWidget(aw)) {
                    resume = aw;
                    continue;
                }
                if (disconnect == null && isDisconnectWidget(pauseScreen, aw)) {
                    disconnect = aw;
                    continue;
                }
                if (aw == disconnect) {
                    continue;
                }
            }
            middle.add(listener);
        }

        if (resume == null) {
            return;
        }
        for (GuiEventListener listener : snapshot) {
            pauseScreen.removeWidget(listener);
        }
        pauseScreen.addRenderableWidget(resume);
        if (state.quickRolesBtn != null) pauseScreen.addRenderableWidget(state.quickRolesBtn);
        if (state.quickRoutesBtn != null) pauseScreen.addRenderableWidget(state.quickRoutesBtn);
        if (state.quickSettingsBtn != null) pauseScreen.addRenderableWidget(state.quickSettingsBtn);
        for (GuiEventListener m : middle) {
            if (m instanceof Renderable && m instanceof NarratableEntry) {
                addRenderableWidgetUnchecked(pauseScreen, m);
            } else if (m instanceof NarratableEntry) {
                addWidgetUnchecked(pauseScreen, m);
            }
        }
        if (disconnect != null) {
            pauseScreen.addRenderableWidget(disconnect);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends GuiEventListener & Renderable & NarratableEntry> void addRenderableWidgetUnchecked(
            Screen screen, GuiEventListener listener) {
        screen.addRenderableWidget((T) listener);
    }

    @SuppressWarnings("unchecked")
    private static <T extends GuiEventListener & NarratableEntry> void addWidgetUnchecked(
            Screen screen, GuiEventListener listener) {
        screen.addWidget((T) listener);
    }

    private static void syncAndLayoutWidgets(PauseScreen pauseScreen, PauseSessionState state) {
        if (state.quickSettingsBtn != null) {
            state.quickSettingsBtn.setMessage(resolveQuickSettingsLabel());
        }

        List<Renderable> drawables = ((DrawableGet) pauseScreen).getDrawable();
        AbstractWidget resume = null;
        AbstractWidget disconnect = pauseScreen.disconnectButton;
        List<AbstractWidget> gridWidgets = new ArrayList<>();
        state.satelliteButtons.clear();
        state.orderedConsoleButtons.clear();

        for (Renderable r : drawables) {
            if (r instanceof StringWidget sw) {
                sw.visible = false;
                sw.active = false;
                continue;
            }
            if (!(r instanceof AbstractWidget aw) || !aw.visible) {
                continue;
            }
            ButtonSpringState bState = state.widgetStates.computeIfAbsent(aw, w -> {
                ButtonSpringState s = new ButtonSpringState();
                s.originalWidth = Math.max(16, w.getWidth());
                return s;
            });

            if (aw instanceof QuickConsoleButton qcb) {
                bState.role = qcb.quickRole;
                continue;
            }
            if (resume == null && isReturnToGameWidget(aw)) {
                resume = aw;
                bState.role = ButtonRole.PRIMARY_RESUME;
                continue;
            }
            if (aw == disconnect || (disconnect == null && isDisconnectWidget(pauseScreen, aw))) {
                disconnect = aw;
                bState.role = ButtonRole.DANGER_DISCONNECT;
                continue;
            }
            if (bState.originalWidth <= 26) {
                bState.role = ButtonRole.SATELLITE_ICON;
                state.satelliteButtons.add(aw);
            } else {
                bState.role = ButtonRole.UTILITY_GRID;
                gridWidgets.add(aw);
            }
        }

        boolean hasQuickRow = state.quickRolesBtn != null
                && state.quickRoutesBtn != null
                && state.quickSettingsBtn != null;
        int gridRowCount = (gridWidgets.size() + 1) / 2;
        ConsoleLayout layout = solveConsoleLayout(
                pauseScreen.width, pauseScreen.height, gridRowCount, hasQuickRow, disconnect != null);
        state.cachedLayout = layout;

        int rowOrder = 0;
        if (resume != null) {
            applyBounds(resume, layout.resumeSlot());
            state.widgetStates.get(resume).rowOrder = rowOrder;
            state.orderedConsoleButtons.add(resume);
        }
        rowOrder++;

        if (hasQuickRow && layout.quickSlots().size() == 3) {
            QuickConsoleButton[] quicks = {state.quickRolesBtn, state.quickRoutesBtn, state.quickSettingsBtn};
            for (int i = 0; i < 3; i++) {
                QuickConsoleButton qb = quicks[i];
                if (qb != null) {
                    applyBounds(qb, layout.quickSlots().get(i));
                    ButtonSpringState qs = state.widgetStates.computeIfAbsent(qb, k -> new ButtonSpringState());
                    qs.role = qb.quickRole;
                    qs.rowOrder = rowOrder;
                    state.orderedConsoleButtons.add(qb);
                }
            }
            rowOrder++;
        }

        int gIdx = 0;
        for (int r = 0; r < gridRowCount; r++) {
            int remaining = gridWidgets.size() - gIdx;
            int colsInRow = remaining >= 2 ? 2 : 1;
            for (int c = 0; c < colsInRow; c++) {
                AbstractWidget gw = gridWidgets.get(gIdx++);
                applyBounds(gw, layout.gridCell(r, c, colsInRow));
                state.widgetStates.get(gw).rowOrder = rowOrder;
                state.orderedConsoleButtons.add(gw);
            }
            rowOrder++;
        }

        if (disconnect != null && layout.disconnectSlot() != null) {
            applyBounds(disconnect, layout.disconnectSlot());
            state.widgetStates.get(disconnect).rowOrder = rowOrder;
            state.orderedConsoleButtons.add(disconnect);
            rowOrder++;
        }

        // Dock any small <=26px third-party icon buttons neatly beside the right brass flank
        int satSize = layout.rowHeight();
        int satX = Math.min(pauseScreen.width - satSize - 4, layout.console().right() + 5);
        int satStartY = layout.buttonBay().y() + 4;
        for (int i = 0; i < state.satelliteButtons.size(); i++) {
            AbstractWidget sat = state.satelliteButtons.get(i);
            sat.setX(satX);
            sat.setY(satStartY + i * (satSize + layout.rowGap()));
            sat.setWidth(satSize);
            sat.setHeight(satSize);
            state.widgetStates.get(sat).rowOrder = Math.min(rowOrder, i + 1);
        }
    }

    private static void applyBounds(AbstractWidget widget, Rect rect) {
        widget.setX(rect.x());
        widget.setY(rect.y());
        widget.setWidth(rect.w());
        widget.setHeight(rect.h());
    }

    private static boolean isReturnToGameWidget(AbstractWidget widget) {
        Component msg = widget.getMessage();
        if (PauseScreen.RETURN_TO_GAME.equals(msg)) {
            return true;
        }
        if (msg.getContents() instanceof TranslatableContents tc) {
            return "menu.returnToGame".equals(tc.getKey());
        }
        return false;
    }

    private static boolean isDisconnectWidget(PauseScreen pauseScreen, AbstractWidget widget) {
        if (widget == pauseScreen.disconnectButton) {
            return true;
        }
        Component msg = widget.getMessage();
        if (PauseScreen.RETURN_TO_MENU.equals(msg) || PauseScreen.SAVING_LEVEL.equals(msg)) {
            return true;
        }
        if (msg.getContents() instanceof TranslatableContents tc) {
            String key = tc.getKey();
            return "menu.returnToMenu".equals(key) || "menu.disconnect".equals(key);
        }
        return false;
    }

    // ==================== 6. 背景底幕与主中控台渲染 ====================

    public static void renderPauseBackground(
            PauseScreen pauseScreen, GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!pauseScreen.showsPauseMenu()) {
            // F3 + Esc minimal pause keeps world crystal-clear without Gaussian blur or dim veil
            return;
        }
        PauseSessionState state = getOrCreateSession(pauseScreen);
        float fade = Mth.clamp(state.transition.alpha(), 0.0f, 1.0f);
        if (fade <= 0.003f) {
            return;
        }
        // Atmospheric anti-banding dithered dark sleeper-carriage backdrop (zero 1.21 blur!)
        NocturnalUiMotion.drawDitheredBackdrop(
                g, pauseScreen.width, pauseScreen.height, 0.37f * fade, 0.20f * fade);
    }

    public static void renderPauseScreen(
            PauseScreen pauseScreen,
            GuiGraphics g,
            int mouseX,
            int mouseY,
            float partialTick,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original
    ) {
        LobbyPlayersRenderer.clearInlineCreditsLatch();
        PauseSessionState state = getOrCreateSession(pauseScreen);
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        boolean lowMotion = SleeperModalChrome.isLowMotion();
        long nowMs = Util.getMillis();

        // Advance entrance spring or 125ms crisp ESC exit
        updateTransitionClock(state, nowMs, lowMotion);
        if (state.transition.isCloseCompleted()) {
            return;
        }

        if (!pauseScreen.showsPauseMenu()) {
            renderMinimalPausedCapsule(g, font, pauseScreen.width, state.transition);
            return;
        }

        syncAndLayoutWidgets(pauseScreen, state);
        ConsoleLayout layout = state.cachedLayout;
        if (layout == null) {
            return;
        }

        renderPauseBackground(pauseScreen, g, mouseX, mouseY, partialTick);

        float dtSec = computeSpringDt(state, nowMs);
        boolean closing = state.transition.isClosing();
        boolean mouseDown = !closing && mc.mouseHandler != null && mc.mouseHandler.isLeftPressed();

        // Warm tungsten ambient halo behind upper console crown
        float fade = state.transition.alpha();
        if (!lowMotion && fade > 0.05f) {
            NocturnalUiMotion.drawWarmTungstenGlow(
                    g,
                    layout.console().x() + layout.console().w() * 0.5f,
                    layout.console().y() + layout.header().h() + 14.0f,
                    layout.console().w() * 0.58f,
                    58.0f,
                    0.75f * fade
            );
        }

        ShiftTelemetry telemetry = resolveShiftTelemetry(mc);

        SleeperModalChrome.beginModalContent(g, state.transition);
        try {
            drawConsoleShell(g, font, layout);
            drawShiftTelemetryPlaque(g, font, layout.telemetryBar(), telemetry);
            drawButtonBayChrome(g, layout);

            // Identify hovered/focused button & step per-button springs
            AbstractWidget hoveredOrFocused = null;
            AbstractWidget fallbackResume = null;

            for (AbstractWidget w : state.orderedConsoleButtons) {
                ButtonSpringState bs = state.widgetStates.get(w);
                if (bs != null && bs.role == ButtonRole.PRIMARY_RESUME && fallbackResume == null) {
                    fallbackResume = w;
                }
                boolean hov = !closing && w.active && w.visible
                        && mouseX >= w.getX() && mouseY >= w.getY()
                        && mouseX < w.getX() + w.getWidth() && mouseY < w.getY() + w.getHeight();
                boolean foc = !closing && w.active && w.isFocused();
                if (hov) {
                    hoveredOrFocused = w;
                } else if (foc && hoveredOrFocused == null) {
                    hoveredOrFocused = w;
                }
                if (bs != null) {
                    float hTarget = (hov || foc) ? 1.0f : 0.0f;
                    float pTarget = (hov && mouseDown) ? 1.0f : 0.0f;
                    bs.hover.step(hTarget, dtSec, BUTTON_SPRING_OMEGA, BUTTON_SPRING_ZETA, lowMotion);
                    bs.press.step(pTarget, dtSec, 34.0f, 0.88f, lowMotion);
                }
            }

            if (hoveredOrFocused != null) {
                state.activeCursorTarget = hoveredOrFocused;
            } else if (state.activeCursorTarget == null || !state.activeCursorTarget.visible) {
                state.activeCursorTarget = fallbackResume != null
                        ? fallbackResume
                        : (state.orderedConsoleButtons.isEmpty() ? null : state.orderedConsoleButtons.get(0));
            }

            // Render console buttons with 24ms row-by-row entrance stagger
            for (AbstractWidget w : state.orderedConsoleButtons) {
                ButtonSpringState bs = state.widgetStates.get(w);
                int rowOrd = bs != null ? bs.rowOrder : 0;
                renderStaggeredRowItem(g, state.transition, rowOrd, () ->
                        renderCustomConsoleButton(pauseScreen, mc, g, font, w, bs, mouseX, mouseY, closing));
            }

            // Render any third-party satellite icon buttons & custom Renderables
            for (AbstractWidget sat : state.satelliteButtons) {
                ButtonSpringState bs = state.widgetStates.get(sat);
                boolean hov = !closing && sat.active && sat.visible
                        && mouseX >= sat.getX() && mouseY >= sat.getY()
                        && mouseX < sat.getX() + sat.getWidth() && mouseY < sat.getY() + sat.getHeight();
                if (bs != null) {
                    bs.hover.step((hov || sat.isFocused()) ? 1.0f : 0.0f,
                            dtSec, BUTTON_SPRING_OMEGA, BUTTON_SPRING_ZETA, lowMotion);
                }
                int rowOrd = bs != null ? bs.rowOrder : 1;
                renderStaggeredRowItem(g, state.transition, rowOrd, () ->
                        renderSatelliteWidget(pauseScreen, mc, g, font, sat, bs, mouseX, mouseY, partialTick, closing));
            }

            for (Renderable r : ((DrawableGet) pauseScreen).getDrawable()) {
                if (r instanceof StringWidget || r instanceof AbstractWidget) {
                    continue;
                }
                r.render(g, mouseX, mouseY, partialTick);
            }

            // Hover state is already carried cleanly by each button's brushed-brass glow & micro-ornament;
            // omitting the cramped external rail cursor keeps gutter clearance airy across compact scales.
        } finally {
            SleeperModalChrome.endModalContent(g);
        }

        // Render bottom-left DLC attribution plaque deterministically before any afterRender screenshot capture,
        // and arm the one-shot latch so ScreenEvents.afterRender does not double-draw on the same frame.
        if (font != null) {
            LobbyPlayersRenderer.renderPauseScreenCredits(g, font, pauseScreen.width, pauseScreen.height);
            LobbyPlayersRenderer.markCreditsRenderedInline();
        }
    }

    private static void updateTransitionClock(PauseSessionState state, long nowMs, boolean lowMotion) {
        if (state.transition.isAuditFrozen()) {
            return;
        }
        if (!state.transition.isClosing()) {
            state.transition.update(nowMs, lowMotion);
            return;
        }
        // Step exit so 135ms internal curve completes in crisp 125ms
        long prev = state.lastSpringFrameMs;
        float dt = prev < 0L ? 0.016f : Mth.clamp((nowMs - prev) / 1000.0f, 0.0f, 0.1f);
        float scaledExitDt = dt * (ModalTransition.EXIT_DURATION_SEC / ESC_EXIT_DURATION_SEC);
        state.transition.step(scaledExitDt, lowMotion);
    }

    private static float computeSpringDt(PauseSessionState state, long nowMs) {
        if (state.lastSpringFrameMs < 0L) {
            state.lastSpringFrameMs = nowMs;
            return 0.016f;
        }
        float dt = Mth.clamp((nowMs - state.lastSpringFrameMs) / 1000.0f, 0.0f, 0.1f);
        state.lastSpringFrameMs = nowMs;
        return dt;
    }

    private static void renderStaggeredRowItem(
            GuiGraphics g, ModalTransition transition, int rowIndex, Runnable drawCall) {
        if (SleeperModalChrome.isLowMotion() || transition.isClosing()) {
            drawCall.run();
            return;
        }
        float s = transition.stagger(rowIndex, ROW_STAGGER_MS, ROW_STAGGER_DURATION_MS);
        int dy = Math.round((1.0f - s) * 5.0f);
        float ca = 0.20f + 0.80f * s;
        if (dy == 0 && ca >= 0.999f) {
            drawCall.run();
            return;
        }
        g.pose().pushPose();
        if (dy != 0) {
            g.pose().translate(0.0f, (float) dy, 0.0f);
        }
        NocturnalUiMotion.pushUiAlpha(ca);
        try {
            drawCall.run();
        } finally {
            g.flush();
            NocturnalUiMotion.popUiAlpha();
            g.pose().popPose();
        }
    }

    // ==================== 7. 几何图元：外壳、态势铭牌、按钮与滑轨游标 ====================

    private static void renderMinimalPausedCapsule(
            GuiGraphics g, Font font, int screenW, ModalTransition transition) {
        String pausedText = tr("screen.starrailexpress.pause.minimal_paused", "Game Paused");
        String hintText = tr("screen.starrailexpress.pause.minimal_hint", "Press ESC to resume");
        int pw = font.width(pausedText);
        int hw = font.width(hintText);
        int capW = Math.min(screenW - 24, 28 + pw + 12 + hw);
        int capH = 22;
        int capX = (screenW - capW) / 2;
        int capY = 12;

        SleeperModalChrome.beginModalContent(g, transition);
        try {
            NocturnalUiMotion.drawMoroccoLeatherBox(g, capX, capY, capW, capH, 3.5f, 0.0f, false);
            int cy = capY + capH / 2;
            TrainHudChrome.drawMicroDiamond(g, capX + 11, cy, NocturnalUiMotion.modulateArgb(JEWEL_LOBBY));
            int ty = capY + (capH - 8) / 2;
            NocturnalUiMotion.drawSafeString(g, font, pausedText, capX + 18, ty,
                    SleeperModalChrome.TEXT_CHAMPAGNE, true);
            if (capX + 24 + pw + hw <= capX + capW - 8) {
                NocturnalUiMotion.drawSafeString(g, font, "· " + hintText, capX + 22 + pw, ty,
                        SleeperModalChrome.TEXT_SECONDARY, false);
            }
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }

    private static void drawConsoleShell(GuiGraphics g, Font font, ConsoleLayout layout) {
        Rect c = layout.console();
        Rect h = layout.header();
        float x = c.x();
        float y = c.y();
        float w = c.w();
        float ch = c.h();
        float chamfer = CONSOLE_CHAMFER;

        VectorBatch geo = VectorBatch.begin(g);
        int shadowSteps = SleeperModalChrome.isLowMotion() ? 1 : 4;
        for (int i = shadowSteps; i >= 1; i--) {
            float sp = i * 2.1f;
            int sa = Math.round(36.0f * (shadowSteps + 1 - i) / (float) shadowSteps);
            geo.fillChamferOctagon(
                    x - sp * 0.45f, y + sp * 0.65f + 1.0f, w + sp * 0.9f, ch + sp * 0.6f,
                    NocturnalUiMotion.outerChamfer(chamfer, sp * 0.45f), sa << 24);
        }

        // Level 0 Midnight Morocco Leather main casket
        geo.fillChamferGradientOctagon(x, y, w, ch, chamfer,
                NocturnalUiMotion.LEATHER_TOP, NocturnalUiMotion.LEATHER_BOT);

        // Dark #070B16 nameplate header beam
        float crownC = NocturnalUiMotion.innerChamfer(chamfer, 1.0f);
        geo.topCrownOctagonV(x + 1.0f, y + 1.0f, w - 2.0f, h.h() - 1.0f, crownC,
                NocturnalUiMotion.NAMEPLATE_BG, 0xFF0B1222);
        geo.rectV(x + 2.0f, y + h.h(), x + w - 2.0f, Math.min(y + ch - 2.0f, y + h.h() + 13.0f),
                NocturnalUiMotion.LEATHER_SHEEN, 0x00121C32);

        float hy = y + h.h();
        geo.rect(x + 3.0f, hy - 0.5f, x + w - 3.0f, hy + 0.45f, 0xC2D0A658);
        geo.rect(x + 3.0f, hy + 0.45f, x + w - 3.0f, hy + 1.35f, 0x66000000);
        geo.rect(x + 7.0f, hy + 1.35f, x + w - 7.0f, hy + 1.95f, 0x528A6A35);
        float cx = x + w * 0.5f;
        geo.diamond(cx, hy + 0.35f, 2.5f, 2.5f, NocturnalUiMotion.BRASS_HI);

        // Exact CHAMFER_INSET_K dual-layer antique brushed brass border
        geo.strokeChamferOctagonRing(x, y, w, ch, chamfer, 1.15f,
                NocturnalUiMotion.BRASS_HI, NocturnalUiMotion.BRASS, NocturnalUiMotion.BRASS_SHADOW);
        float innerInset = 2.5f;
        geo.strokeChamferOctagonRing(
                x + innerInset, y + innerInset, w - innerInset * 2.0f, ch - innerInset * 2.0f,
                NocturnalUiMotion.innerChamfer(chamfer, innerInset), 0.72f,
                NocturnalUiMotion.BRASS_INNER_HAIRLINE, NocturnalUiMotion.BRASS_INNER_HAIRLINE, 0x4C47371F);

        // Restrained 4-corner brass rivets + stepped Art Deco corner ticks
        float ro = 5.4f;
        appendCornerFlourishAndRivet(geo, x + ro, y + ro, 1.0f, 1.0f);
        appendCornerFlourishAndRivet(geo, x + w - ro, y + ro, -1.0f, 1.0f);
        appendCornerFlourishAndRivet(geo, x + ro, y + ch - ro, 1.0f, -1.0f);
        appendCornerFlourishAndRivet(geo, x + w - ro, y + ch - ro, -1.0f, -1.0f);

        String titleText = tr("screen.starrailexpress.pause.console_title", "Star-Night Express · Crew Console");
        String fitTitle = SleeperModalChrome.truncatePlain(font, titleText, c.w() - 32);
        int titleW = font.width(fitTitle);
        float wingGap = titleW * 0.5f + 8.0f;
        float wingLen = Math.min(34.0f, Math.max(0.0f, (w * 0.5f - 18.0f) - wingGap));
        if (wingLen >= 7.0f) {
            drawHeaderWings(geo, cx, y + h.h() * 0.5f, wingGap, wingLen);
        }
        geo.end();

        NocturnalUiMotion.drawSafeString(
                g, font, fitTitle,
                Math.round(cx - titleW * 0.5f),
                h.y() + (h.h() - 8) / 2,
                SleeperModalChrome.TEXT_CHAMPAGNE, true);
    }

    private static void appendCornerFlourishAndRivet(VectorBatch geo, float ox, float oy, float dx, float dy) {
        int mid = 0x82A88344;
        geo.line(ox, oy + dy * 2.6f, ox, oy + dy * 8.8f, 0.72f, mid);
        geo.line(ox + dx * 2.6f, oy, ox + dx * 8.8f, oy, 0.72f, mid);
        NocturnalUiMotion.appendCornerBrassRivet(geo, ox + dx * 1.9f, oy + dy * 1.9f, dy > 0.0f);
    }

    private static void drawHeaderWings(VectorBatch geo, float cx, float cy, float gap, float len) {
        for (int side = -1; side <= 1; side += 2) {
            float s = cx + side * gap;
            float e = s + side * len;
            geo.quad(s, cy - 0.45f, 0xB8D0A658, e, cy - 0.45f, 0x00D0A658,
                    e, cy + 0.45f, 0x00D0A658, s, cy + 0.45f, 0xB8D0A658);
            geo.diamond(s, cy, 1.6f, 1.6f, NocturnalUiMotion.BRASS_HI);
        }
    }

    private static void drawShiftTelemetryPlaque(
            GuiGraphics g, Font font, Rect bar, ShiftTelemetry telemetry) {
        float c = 2.5f;
        int phaseAccent = telemetry.phaseJewelRgb() | 0xFF000000;
        int waxAccent = telemetry.liftedRoleRgb() | 0xFF000000;

        String phaseStr = telemetry.phaseLabel();
        String roleStr = telemetry.roleLabel();

        int maxPillBudget = Math.max(44, (bar.w() - 48) / 2);
        String fitPhase = SleeperModalChrome.truncatePlain(font, phaseStr, maxPillBudget - 14);
        String fitRole = SleeperModalChrome.truncatePlain(font, roleStr, maxPillBudget - 14);

        int phasePillW = Math.min(maxPillBudget, 13 + font.width(fitPhase) + 5);
        int rolePillW = Math.min(maxPillBudget, 13 + font.width(fitRole) + 5);
        int pillPad = 2;
        int pillH = Math.max(11, bar.h() - pillPad * 2);
        int pillY = bar.y() + (bar.h() - pillH) / 2;

        int phaseX = bar.x() + 2;
        int roleX = bar.right() - 2 - rolePillW;

        VectorBatch geo = VectorBatch.begin(g);
        // Outer recessed telemetry ribbon
        geo.fillChamferGradientOctagon(bar.x(), bar.y(), bar.w(), bar.h(), c, 0xDA060A15, 0xE8080E1D);
        geo.strokeChamferOctagonRing(bar.x(), bar.y(), bar.w(), bar.h(), c, 0.78f,
                0x508A6A35, 0x5A8A6A35, 0x6A47371F);

        // Left: Shift Phase Jewel Pill
        int phaseFill = TrainHudChrome.withFixedAlpha(phaseAccent, 0x2A);
        int phaseBdr = TrainHudChrome.withFixedAlpha(phaseAccent, 0xB0);
        geo.fillChamferOctagon(phaseX, pillY, phasePillW, pillH, 2.0f, phaseFill);
        geo.strokeChamferOctagonRing(phaseX, pillY, phasePillW, pillH, 2.0f, 0.72f, phaseBdr, phaseBdr, phaseBdr);

        // Right: Local Identity Wax Badge
        int waxFill = TrainHudChrome.withFixedAlpha(waxAccent, 0x30);
        int waxBdrTop = TrainHudChrome.lerpColor(waxAccent, NocturnalUiMotion.BRASS_HI, 0.25f);
        int waxBdrBot = TrainHudChrome.lerpColor(waxAccent, 0xFF1A1014, 0.35f);
        geo.fillChamferGradientOctagon(roleX, pillY, rolePillW, pillH, 2.0f,
                waxFill, TrainHudChrome.withFixedAlpha(waxAccent, 0x1E));
        geo.strokeChamferOctagonRing(roleX, pillY, rolePillW, pillH, 2.0f, 0.80f, waxBdrTop, waxAccent, waxBdrBot);
        geo.end();

        int midCy = bar.y() + bar.h() / 2;
        int textY = bar.y() + (bar.h() - 8) / 2;

        TrainHudChrome.drawMicroDiamond(g, phaseX + 6, midCy, NocturnalUiMotion.modulateArgb(phaseAccent));
        NocturnalUiMotion.drawSafeString(g, font, fitPhase, phaseX + 11, textY,
                SleeperModalChrome.TEXT_CHAMPAGNE, false);

        TrainHudChrome.drawMicroDiamond(g, roleX + 6, midCy, NocturnalUiMotion.modulateArgb(waxAccent));
        int roleTxtCol = TrainHudChrome.lerpColor(waxAccent, SleeperModalChrome.TEXT_CHAMPAGNE, 0.45f);
        NocturnalUiMotion.drawSafeString(g, font, fitRole, roleX + 11, textY, roleTxtCol, false);

        // Center: Active Route & Mode
        int centerLeft = phaseX + phasePillW + 5;
        int centerRight = roleX - 5;
        int availCenterW = centerRight - centerLeft;
        if (availCenterW >= 24) {
            String fullRouteMode = telemetry.combinedRouteAndMode();
            String shownCenter = font.width(fullRouteMode) <= availCenterW
                    ? fullRouteMode
                    : SleeperModalChrome.truncatePlain(font, telemetry.routeLabel(), availCenterW);
            NocturnalUiMotion.drawSafeString(
                    g, font, shownCenter,
                    centerLeft + (availCenterW - font.width(shownCenter)) / 2,
                    textY,
                    SleeperModalChrome.TEXT_SECONDARY, false);
        }
    }

    private static void drawButtonBayChrome(GuiGraphics g, ConsoleLayout layout) {
        Rect bay = layout.buttonBay();
        NocturnalUiMotion.drawRecessedVelvetWell(
                g, bay.x(), bay.y(), bay.w(), bay.h(), 3.2f,
                NocturnalUiMotion.GROOVE_TOP, NocturnalUiMotion.GROOVE_BOT, 0x4A8A6A35);

        if (layout.disconnectSlot() != null) {
            float ry = layout.safetyRuleY();
            float cx = layout.resumeSlot().x() + layout.resumeSlot().w() * 0.5f;
            float lx0 = layout.resumeSlot().x() + 2.0f;
            float rx1 = layout.resumeSlot().right() - 2.0f;
            VectorBatch geo = VectorBatch.begin(g);
            geo.quad(lx0, ry - 0.4f, 0x188A6A35, cx - 7.0f, ry - 0.4f, 0x78A8665E,
                    cx - 7.0f, ry + 0.4f, 0x78A8665E, lx0, ry + 0.4f, 0x188A6A35);
            geo.quad(cx + 7.0f, ry - 0.4f, 0x78A8665E, rx1, ry - 0.4f, 0x188A6A35,
                    rx1, ry + 0.4f, 0x188A6A35, cx + 7.0f, ry + 0.4f, 0x78A8665E);
            geo.diamond(cx, ry, 2.0f, 2.0f, 0xB8D46A6A);
            geo.end();
        }
    }

    private static void renderCustomConsoleButton(
            PauseScreen pauseScreen,
            Minecraft mc,
            GuiGraphics g,
            Font font,
            AbstractWidget widget,
            @Nullable ButtonSpringState bState,
            int mouseX,
            int mouseY,
            boolean closing
    ) {
        ButtonRole role = bState != null ? bState.role : ButtonRole.UTILITY_GRID;
        float hoverT = bState != null ? Mth.clamp(bState.hover.pos(), 0.0f, 1.0f) : 0.0f;
        float pressT = bState != null ? Mth.clamp(bState.press.pos(), 0.0f, 1.0f) : 0.0f;
        boolean hovered = !closing && widget.visible
                && mouseX >= widget.getX() && mouseY >= widget.getY()
                && mouseX < widget.getX() + widget.getWidth()
                && mouseY < widget.getY() + widget.getHeight();

        if (!closing && (hovered || widget.isFocused())) {
            Tooltip tip = widget.getTooltip();
            if (tip != null) {
                pauseScreen.setTooltipForNextRenderPass(tip.toCharSequence(mc));
            }
        }

        int x = widget.getX();
        int pressOffsetY = (!SleeperModalChrome.isLowMotion() && pressT > 0.35f) ? 1 : 0;
        int y = widget.getY() + pressOffsetY;
        int w = widget.getWidth();
        int h = widget.getHeight();
        boolean active = widget.active;

        int topBg;
        int botBg;
        int bdrTop;
        int bdrMid;
        int bdrBot;
        int textColor;

        if (!active) {
            topBg = 0x8C0C1220;
            botBg = 0x98080C16;
            bdrTop = bdrMid = bdrBot = 0x486E6452;
            textColor = 0xFF646B7A;
        } else if (role == ButtonRole.DANGER_DISCONNECT) {
            topBg = TrainHudChrome.lerpColor(GARNET_FILL_TOP, GARNET_HOVER_TOP, hoverT);
            botBg = TrainHudChrome.lerpColor(GARNET_FILL_BOT, GARNET_HOVER_BOT, hoverT);
            bdrTop = TrainHudChrome.lerpColor(0xCCBA5A5E, GARNET_BORDER_HI, hoverT);
            bdrMid = TrainHudChrome.lerpColor(0xB89E484C, GARNET_BORDER_MID, hoverT);
            bdrBot = GARNET_BORDER_SHADOW;
            textColor = TrainHudChrome.lerpColor(GARNET_TEXT, GARNET_TEXT_HOVER, hoverT);
        } else if (role == ButtonRole.PRIMARY_RESUME) {
            topBg = TrainHudChrome.lerpColor(0xEE1F3158, 0xF52D467A, hoverT);
            botBg = TrainHudChrome.lerpColor(0xF4131F3B, 0xF81B2C52, hoverT);
            bdrTop = NocturnalUiMotion.BRASS_HI;
            bdrMid = TrainHudChrome.lerpColor(NocturnalUiMotion.BRASS, NocturnalUiMotion.BRASS_HI, hoverT);
            bdrBot = TrainHudChrome.lerpColor(NocturnalUiMotion.BRASS_SHADOW, NocturnalUiMotion.BRASS_DIM, hoverT);
            textColor = TrainHudChrome.lerpColor(SleeperModalChrome.TEXT_CHAMPAGNE, NocturnalUiMotion.BRASS_HI, hoverT);
        } else if (role == ButtonRole.QUICK_ROLES || role == ButtonRole.QUICK_ROUTES || role == ButtonRole.QUICK_SETTINGS) {
            topBg = TrainHudChrome.lerpColor(0xEA182849, 0xF2263D6E, hoverT);
            botBg = TrainHudChrome.lerpColor(0xF20F1A31, 0xF6172648, hoverT);
            bdrTop = TrainHudChrome.lerpColor(0xB8B8924C, NocturnalUiMotion.BRASS_HI, hoverT);
            bdrMid = TrainHudChrome.lerpColor(0x9E8A6A35, NocturnalUiMotion.BRASS, hoverT);
            bdrBot = TrainHudChrome.lerpColor(0x7847371F, NocturnalUiMotion.BRASS_DIM, hoverT);
            textColor = TrainHudChrome.lerpColor(0xFFEAE0C8, NocturnalUiMotion.BRASS_HI, hoverT);
        } else {
            topBg = TrainHudChrome.lerpColor(0xE614203B, 0xF020325B, hoverT);
            botBg = TrainHudChrome.lerpColor(0xEE0B1324, 0xF4131F3A, hoverT);
            bdrTop = TrainHudChrome.lerpColor(0x9E8A6A35, NocturnalUiMotion.BRASS_HI, hoverT);
            bdrMid = TrainHudChrome.lerpColor(0x888A6A35, NocturnalUiMotion.BRASS, hoverT);
            bdrBot = TrainHudChrome.lerpColor(0x6E47371F, NocturnalUiMotion.BRASS_DIM, hoverT);
            textColor = TrainHudChrome.lerpColor(SleeperModalChrome.TEXT_SECONDARY, SleeperModalChrome.TEXT_CHAMPAGNE, hoverT);
        }

        float c = (role == ButtonRole.QUICK_ROLES || role == ButtonRole.QUICK_ROUTES || role == ButtonRole.QUICK_SETTINGS)
                ? 2.4f : 2.8f;
        float bdrT = 0.85f + 0.22f * hoverT;

        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(x, y, w, h, c, topBg, botBg);

        if (active) {
            float ic = NocturnalUiMotion.innerChamfer(c, bdrT);
            int specular = role == ButtonRole.DANGER_DISCONNECT
                    ? TrainHudChrome.withFixedAlpha(GARNET_BORDER_HI, Math.round(28 + 40 * hoverT))
                    : TrainHudChrome.withFixedAlpha(NocturnalUiMotion.BRASS_HI, Math.round(26 + 44 * hoverT));
            geo.rect(x + bdrT + ic, y + bdrT, x + w - bdrT - ic, y + bdrT + 0.8f, specular);
        }

        geo.strokeChamferOctagonRing(x, y, w, h, c, bdrT, bdrTop, bdrMid, bdrBot);

        // Inner recessed hairline on primary resume & danger disconnect buttons
        if (active && (role == ButtonRole.PRIMARY_RESUME || role == ButtonRole.DANGER_DISCONNECT) && h >= 16) {
            float inset = 2.0f;
            int hair = role == ButtonRole.DANGER_DISCONNECT ? 0x528F3E42 : NocturnalUiMotion.BRASS_INNER_HAIRLINE;
            geo.strokeChamferOctagonRing(
                    x + inset, y + inset, w - inset * 2.0f, h - inset * 2.0f,
                    NocturnalUiMotion.innerChamfer(c, inset), 0.55f, hair, hair, hair);
        }

        // Role-specific micro brass/garnet geometric emblems
        float midY = y + h * 0.5f;
        if (role == ButtonRole.PRIMARY_RESUME && active) {
            geo.diamond(x + 8.0f, midY, 1.9f, 1.9f, bdrTop);
            geo.diamond(x + w - 8.0f, midY, 1.9f, 1.9f, bdrTop);
        } else if (role == ButtonRole.DANGER_DISCONNECT && active) {
            // Warning diamond seal on left + subtle right mirror diamond
            geo.diamond(x + 9.0f, midY, 2.3f, 2.3f, GARNET_BORDER_HI);
            geo.diamond(x + 9.0f, midY, 1.0f, 1.0f, 0xFF2A1118);
            geo.diamond(x + w - 9.0f, midY, 1.6f, 1.6f, GARNET_BORDER_MID);
        } else if (role == ButtonRole.QUICK_ROLES || role == ButtonRole.QUICK_ROUTES || role == ButtonRole.QUICK_SETTINGS) {
            drawQuickActionMicroEmblem(geo, role, x + 6.5f, midY, active ? bdrTop : textColor);
        }
        geo.end();

        // Crisp 1.0f integer-pixel label with +1.5px spring hover shift (integer-rounded to prevent glyph blur)
        String rawLabel = TrainHudChrome.cleanPlainText(widget.getMessage());
        boolean hasLeftIcon = (role == ButtonRole.QUICK_ROLES
                || role == ButtonRole.QUICK_ROUTES
                || role == ButtonRole.QUICK_SETTINGS);
        int sidePad = (role == ButtonRole.PRIMARY_RESUME || role == ButtonRole.DANGER_DISCONNECT)
                ? 22
                : (hasLeftIcon ? 14 : 8);
        String shown = SleeperModalChrome.truncatePlain(font, rawLabel, Math.max(18, w - sidePad));
        int labelShiftPx = SleeperModalChrome.isLowMotion() ? 0 : Math.round(hoverT * 1.5f);
        int baseTextX = hasLeftIcon
                ? (x + 10 + Math.max(0, (w - 13 - font.width(shown)) / 2))
                : (x + (w - font.width(shown)) / 2);
        int textX = Math.min(x + w - 4 - font.width(shown), baseTextX + labelShiftPx);
        int textY = y + (h - 8) / 2;
        NocturnalUiMotion.drawSafeString(g, font, shown, textX, textY, textColor, active);

        // Preserve vanilla 1.21 draft-report indicator sprite on disconnectButton if present
        if (role == ButtonRole.DANGER_DISCONNECT
                && mc.getReportingContext() != null
                && mc.getReportingContext().hasDraftReport()) {
            g.blitSprite(PauseScreen.DRAFT_REPORT_SPRITE, x + w - 18, y + (h - 15) / 2, 15, 15);
        }
    }

    private static void drawQuickActionMicroEmblem(
            VectorBatch geo, ButtonRole role, float cx, float cy, int color) {
        if (role == ButtonRole.QUICK_ROLES) {
            // Dossier double-diamond crest
            geo.diamond(cx, cy, 2.0f, 2.4f, color);
            geo.diamond(cx, cy, 0.9f, 1.1f, 0xFF101A31);
        } else if (role == ButtonRole.QUICK_ROUTES) {
            // Compass 4-point star
            geo.diamond(cx, cy, 2.3f, 1.2f, color);
            geo.diamond(cx, cy, 1.2f, 2.3f, color);
        } else {
            // Precision brass ring gear jewel
            geo.ring(cx, cy, 1.1f, 2.2f, 8, color);
        }
    }

    private static void renderSatelliteWidget(
            PauseScreen pauseScreen,
            Minecraft mc,
            GuiGraphics g,
            Font font,
            AbstractWidget sat,
            @Nullable ButtonSpringState bs,
            int mouseX,
            int mouseY,
            float partialTick,
            boolean closing
    ) {
        if (sat.getClass() == Button.class) {
            renderCustomConsoleButton(pauseScreen, mc, g, font, sat, bs, mouseX, mouseY, closing);
            return;
        }
        // Custom third-party icon button (e.g. SpriteIconButton / ImageButton): wrap with dark brass socket
        float hoverT = bs != null ? Mth.clamp(bs.hover.pos(), 0.0f, 1.0f) : 0.0f;
        int bdr = TrainHudChrome.lerpColor(0x888A6A35, NocturnalUiMotion.BRASS_HI, hoverT);
        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(sat.getX(), sat.getY(), sat.getWidth(), sat.getHeight(),
                2.5f, 0xE614203B, 0xEE0B1324);
        geo.strokeChamferOctagonRing(sat.getX(), sat.getY(), sat.getWidth(), sat.getHeight(),
                2.5f, 0.85f, bdr, bdr, 0x7047371F);
        geo.end();
        sat.render(g, mouseX, mouseY, partialTick);
    }

    /**
     * Draws the articulated brass/garnet rail pointer strictly inside the dedicated left velvet gutter
     * ({@code cx = target.getX() - 4.3f}, horizontal span {@code [cx - 1.9f, cx + 2.6f]}), preserving
     * {@code >= 1.7px} dark velvet clearance from both {@code target.getX()} and any left neighbor border.
     */
    private static void drawSlidingBrassRailCursor(
            GuiGraphics g,
            PauseSessionState state,
            AbstractWidget target,
            float dtSec,
            boolean lowMotion
    ) {
        float targetX = cursorAnchorX(target.getX());
        float targetY = target.getY() + target.getHeight() * 0.5f;

        if (!state.cursorSnapped || lowMotion) {
            state.cursorX.snap(targetX);
            state.cursorY.snap(targetY);
            state.cursorSnapped = true;
        } else {
            state.cursorX.step(targetX, dtSec, CURSOR_SPRING_OMEGA, CURSOR_SPRING_ZETA, false);
            state.cursorY.step(targetY, dtSec, CURSOR_SPRING_OMEGA, CURSOR_SPRING_ZETA, false);
        }

        ButtonSpringState bs = state.widgetStates.get(target);
        boolean danger = bs != null && bs.role == ButtonRole.DANGER_DISCONNECT;
        int primaryCol = danger ? GARNET_BORDER_HI : NocturnalUiMotion.BRASS_HI;
        int shadowCol = danger ? GARNET_BORDER_SHADOW : NocturnalUiMotion.BRASS_SHADOW;
        int glowCol = danger ? 0x2EE68383 : 0x30F4D894;

        float cx = state.cursorX.pos();
        float cy = state.cursorY.pos();

        VectorBatch geo = VectorBatch.begin(g);
        // Bounded tungsten/garnet pointer halo: [cx - 1.9f, cx + 2.3f]
        geo.diamond(cx + 0.2f, cy, 2.1f, 2.2f, glowCol);
        // Shadow anchor: [cx - 1.9f, cx + 1.9f]
        geo.diamond(cx, cy + 0.4f, 1.9f, 1.9f, shadowCol);
        // Articulated brass rail diamond + crisp inward needle tick: [cx - 1.75f, cx + 2.6f]
        geo.diamond(cx, cy, 1.75f, 1.8f, primaryCol);
        geo.line(cx + 1.3f, cy, cx + 2.6f, cy, 1.0f, primaryCol);
        geo.end();
    }
}
