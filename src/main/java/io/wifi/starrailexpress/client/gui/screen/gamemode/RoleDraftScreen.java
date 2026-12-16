// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen.gamemode;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.Spring1D;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.ScrollController;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.SleeperButton;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.util.PinYinUtils;
import io.wifi.starrailexpress.network.gamemode.RoleDraftSelectC2SPayload;
import io.wifi.starrailexpress.network.gamemode.RoleDraftSyncS2CPayload;
import io.wifi.utils.client.betterrender.OptimizedTextRenderer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 「星夜快车 · 午夜丝绒黄铜选角台 (Midnight Velvet &amp; Brass Role Draft Console)」
 *
 * <p>零图集像素增长、零 1.21 高斯双重模糊崩溃、100% {@code 1.0f} 整数像素排版：
 * 采用 {@link SleeperModalChrome} 双层 {@link NocturnalUiMotion#CHAMFER_INSET_K} 摩洛哥深蓝皮革与古铜主匣体、
 * 顶部选角倒计时怀表胶囊（渐变铜金至绯红警示轨 + 等宽秒表数字）、吉洛施内凹拼音搜索槽、
 * 五大阵营火漆筛选胶囊（配 {@link Spring1D} 滑动亮铜框）、双边检票半圆打孔角色车票存根网格及轮选序位轨。</p>
 */
@Environment(EnvType.CLIENT)
public class RoleDraftScreen extends Screen {

    public static final float FACTION_TAB_OMEGA = 28.0f;
    public static final float FACTION_TAB_ZETA = 0.86f;
    public static final float HOVER_SPRING_OMEGA = 26.0f;
    public static final float HOVER_SPRING_ZETA = 0.86f;
    public static final float CARD_STAGGER_STEP_MS = 18.0f;
    public static final float CARD_STAGGER_MAX_DELAY_MS = 140.0f;
    public static final float CARD_STAGGER_ITEM_MS = 145.0f;
    public static final int SCROLLBAR_VELVET_CHANNEL_MIN_PX = 4;
    public static final int CHRONOMETER_TRACK_TO_DIGITS_MIN_GAP_PX = 6;
    public static final int SELECTED_TITLE_IVORY = 0xFFFFF8E8;
    public static final int VELVET_FEATHER_HEIGHT_PX = 6;
    public static final int VELVET_FEATHER_CLEAR = 0x00070C16;
    public static final int VELVET_FEATHER_EDGE = 0xE8070C16;

    public record ChronometerLayout(
            int trackX,
            int trackRight,
            int trackW,
            int digitsX,
            int digitsW
    ) {
        public int barToDigitsGap() {
            return digitsX - trackRight;
        }
    }

    /**
     * Pure chronometer pill internal layout solver guaranteeing {@code digitsX - trackRight >= 6}
     * across both {@code 640x360} and {@code 480x270} ({@code [R08-D3a]}).
     */
    public static ChronometerLayout solveChronometerLayout(Rect chronometerPill, int digitsMonospaceWidth) {
        int safeMonoW = Math.max(24, digitsMonospaceWidth);
        int digitsX = chronometerPill.right() - 6 - safeMonoW;
        int trackX = chronometerPill.x() + 18;
        int trackRight = Math.max(trackX + 16, digitsX - (CHRONOMETER_TRACK_TO_DIGITS_MIN_GAP_PX + 1));
        return new ChronometerLayout(trackX, trackRight, trackRight - trackX, digitsX, safeMonoW);
    }

    public enum DraftFaction {
        ALL("screen.sre.role_draft.faction.all", 0xFFD0A658),
        CIVILIAN("screen.sre.role_draft.faction.civilian", 0xFF47B384),
        VIGILANTE("screen.sre.role_draft.faction.vigilante", 0xFF5CA8E6),
        KILLER("screen.sre.role_draft.faction.killer", 0xFFD45560),
        NEUTRAL("screen.sre.role_draft.faction.neutral", 0xFFE0A445);

        public final String translationKey;
        public final int waxColor;

        DraftFaction(String translationKey, int waxColor) {
            this.translationKey = translationKey;
            this.waxColor = waxColor;
        }

        public static DraftFaction byIndex(int index) {
            DraftFaction[] vals = values();
            return vals[Mth.clamp(index, 0, vals.length - 1)];
        }
    }

    public record DraftLayout(
            Rect panel,
            Rect header,
            Rect closeBtn,
            Rect statusPlaque,
            Rect chronometerPill,
            @Nullable Rect turnRail,
            @Nullable Rect turnViewport,
            @Nullable Rect turnScrollbar,
            Rect searchWell,
            Rect searchEditBox,
            Rect searchClearHit,
            Rect candidateCountBadge,
            List<Rect> factionCapsules,
            Rect tray,
            Rect viewport,
            Rect scrollbarRail,
            Rect footerBar,
            Rect actionBtn,
            int columns,
            int cardW,
            int cardH,
            int cardGapX,
            int cardGapY,
            int stubWidth,
            int turnRowH,
            int turnRowGap,
            boolean compact
    ) {
        public int rowPitch() {
            return cardH + cardGapY;
        }

        public int totalRows(int cardCount) {
            if (cardCount <= 0) {
                return 0;
            }
            int cols = Math.max(1, columns);
            return (cardCount + cols - 1) / cols;
        }

        public int contentHeight(int cardCount) {
            int rows = totalRows(cardCount);
            return rows <= 0 ? 0 : (rows * rowPitch() - cardGapY);
        }

        public int maxRoleScrollY(int cardCount) {
            return Math.max(0, contentHeight(cardCount) - viewport.h());
        }

        public int cardX(int index) {
            int col = index % Math.max(1, columns);
            return viewport.x() + col * (cardW + cardGapX);
        }

        public int cardY(int index, float scrollOffsetPx) {
            int row = index / Math.max(1, columns);
            return Math.round(viewport.y() + row * rowPitch() - scrollOffsetPx);
        }

        public int turnRowPitch() {
            return turnRowH + turnRowGap;
        }

        public int turnContentHeight(int playerCount) {
            return playerCount <= 0 ? 0 : (playerCount * turnRowPitch() - turnRowGap);
        }

        public int maxTurnScrollY(int playerCount) {
            if (turnViewport == null) {
                return 0;
            }
            return Math.max(0, turnContentHeight(playerCount) - turnViewport.h());
        }
    }

    public record CardEntry(
            String roleId,
            @Nullable SRERole role,
            Component label,
            DraftFaction faction,
            int liftedAccentColor,
            boolean isRandom,
            @Nullable String takenByPlayerName,
            int takenByOrderNumber
    ) {
        public boolean isTakenByOther() {
            return takenByPlayerName != null && !takenByPlayerName.isEmpty();
        }
    }

    private RoleDraftSyncS2CPayload state;
    private int maxObservedSeconds = 30;
    private @Nullable String auditSelectedRoleOverride = null;

    private final List<CardEntry> allCandidateCards = new ArrayList<>();
    private final List<CardEntry> filteredCards = new ArrayList<>();
    private final int[] factionCounts = new int[DraftFaction.values().length];
    private final Map<String, Spring1D> hoverSprings = new HashMap<>();

    private final ModalTransition modalTransition = new ModalTransition();
    private final ScrollController roleScrollController = new ScrollController();
    private final ScrollController turnScrollController = new ScrollController();
    private final ScrollController inspectScrollController = new ScrollController();
    private final Spring1D factionIndicatorX = new Spring1D(0.0f);
    private final Spring1D factionIndicatorW = new Spring1D(0.0f);

    private boolean transitionInitialized = false;
    private boolean factionSpringSnapPending = true;
    private long lastFrameMs = -1L;

    private @Nullable DraftLayout layout;
    private @Nullable EditBox searchBox;
    private @Nullable SleeperButton closeActionButton;

    private String searchQuery = "";
    private int activeFactionIndex = 0;
    private int focusedCardIndex = -1;
    private @Nullable CardEntry hoveredCard = null;

    private boolean showIntroOverlay = false;
    private @Nullable CardEntry inspectedCard = null;

    public RoleDraftScreen() {
        this(buildSampleAuditPayload());
    }

    public RoleDraftScreen(RoleDraftSyncS2CPayload initialState) {
        super(resolveTitle(initialState));
        this.state = initialState;
        if (initialState != null) {
            this.maxObservedSeconds = Math.max(10, initialState.remainingSeconds());
        }
        rebuildCards();
    }

    public static RoleDraftScreen createAuditSampleScreen() {
        return new RoleDraftScreen(buildSampleAuditPayload());
    }

    public static RoleDraftSyncS2CPayload buildSampleAuditPayload() {
        List<String> candidateIds = new ArrayList<>();
        try {
            if (Minecraft.getInstance() != null && !TMMRoles.ROLES.isEmpty()) {
                for (Map.Entry<ResourceLocation, SRERole> entry : TMMRoles.ROLES.entrySet()) {
                    if (entry.getKey() != null && entry.getValue() != null) {
                        candidateIds.add(entry.getKey().toString());
                        if (candidateIds.size() >= 16) {
                            break;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (candidateIds.isEmpty()) {
            candidateIds.addAll(List.of(
                    "starrailexpress:civilian",
                    "noellesroles:conductor",
                    "noellesroles:bartender",
                    "noellesroles:doctor",
                    "starrailexpress:vigilante",
                    "noellesroles:sheriff",
                    "noellesroles:detective",
                    "starrailexpress:killer",
                    "noellesroles:morphling",
                    "noellesroles:phantom",
                    "noellesroles:poisoner",
                    "noellesroles:jester",
                    "noellesroles:vulture",
                    "noellesroles:executioner"
            ));
        }
        String firstTaken = candidateIds.get(0);
        String selfPicked = candidateIds.size() > 4 ? candidateIds.get(4) : "";
        List<RoleDraftSyncS2CPayload.PlayerSlot> slots = List.of(
                new RoleDraftSyncS2CPayload.PlayerSlot(
                        UUID.nameUUIDFromBytes("audit_p0".getBytes(StandardCharsets.UTF_8)),
                        "AppleTrain", true, firstTaken),
                new RoleDraftSyncS2CPayload.PlayerSlot(
                        UUID.nameUUIDFromBytes("audit_p1".getBytes(StandardCharsets.UTF_8)),
                        "Mike", !selfPicked.isEmpty(), selfPicked),
                new RoleDraftSyncS2CPayload.PlayerSlot(
                        UUID.nameUUIDFromBytes("audit_p2".getBytes(StandardCharsets.UTF_8)),
                        "StarSleeper", false, ""),
                new RoleDraftSyncS2CPayload.PlayerSlot(
                        UUID.nameUUIDFromBytes("audit_p3".getBytes(StandardCharsets.UTF_8)),
                        "NightWatch", false, ""),
                new RoleDraftSyncS2CPayload.PlayerSlot(
                        UUID.nameUUIDFromBytes("audit_p4".getBytes(StandardCharsets.UTF_8)),
                        "VelvetRaven", false, ""),
                new RoleDraftSyncS2CPayload.PlayerSlot(
                        UUID.nameUUIDFromBytes("audit_p5".getBytes(StandardCharsets.UTF_8)),
                        "BrassLamp", false, "")
        );
        return new RoleDraftSyncS2CPayload(
                "role_rotation",
                false,
                18,
                1,
                1,
                false,
                true,
                slots,
                candidateIds
        );
    }

    private static Component resolveTitle(@Nullable RoleDraftSyncS2CPayload s) {
        if (s != null && "role_pick".equals(s.modePath())) {
            return Component.translatable("screen.sre.role_draft.title_custom");
        }
        return Component.translatable("screen.sre.role_draft.title");
    }

    // ==================== 1. 审计与网络同步接口 ====================

    public void applySync(RoleDraftSyncS2CPayload updated) {
        this.state = updated;
        if (updated != null && updated.remainingSeconds() > this.maxObservedSeconds) {
            this.maxObservedSeconds = updated.remainingSeconds();
        }
        DraftLayout prevLayout = this.layout;
        if (this.width > 0 && this.height > 0) {
            this.layout = solveDraftLayout(this.width, this.height, isRotationMode());
            if (prevLayout == null || prevLayout.turnRail() == null != (this.layout.turnRail() == null)) {
                this.factionSpringSnapPending = true;
                syncWidgetBounds();
            }
        }
        rebuildCards();
    }

    public ModalTransition modalTransition() {
        return modalTransition;
    }

    public void seekModalTransitionForAudit(float normalizedPhase, boolean exiting) {
        SleeperModalChrome.registerActiveTransition(modalTransition);
        modalTransition.seekForAudit(normalizedPhase, exiting);
    }

    public void setAuditSearchQuery(@Nullable String query) {
        this.searchQuery = query == null ? "" : query.trim();
        if (this.searchBox != null) {
            this.searchBox.setValue(this.searchQuery);
        }
        this.roleScrollController.reset();
        rebuildCards();
    }

    public void setAuditFactionFilter(int filterIndex) {
        this.activeFactionIndex = Mth.clamp(filterIndex, 0, DraftFaction.values().length - 1);
        this.factionSpringSnapPending = true;
        this.roleScrollController.reset();
        rebuildCards();
    }

    public void setAuditSelectedRoleId(@Nullable String roleId) {
        this.auditSelectedRoleOverride = (roleId == null || roleId.isBlank()) ? null : roleId.trim();
        rebuildCards();
    }

    public void setAuditRemainingSeconds(int seconds) {
        if (this.state == null) {
            return;
        }
        int clamped = Math.max(0, seconds);
        this.maxObservedSeconds = Math.max(this.maxObservedSeconds, Math.max(10, clamped));
        this.state = new RoleDraftSyncS2CPayload(
                state.modePath(),
                state.forceOpen(),
                clamped,
                state.currentTurnIndex(),
                state.localPlayerIndex(),
                state.adjustPhase(),
                state.allowRandom(),
                state.players(),
                state.candidateRoleIds()
        );
    }

    public void setAuditInspectedRoleId(@Nullable String roleId) {
        if (roleId == null || roleId.isBlank()) {
            this.showIntroOverlay = false;
            this.inspectedCard = null;
            return;
        }
        for (CardEntry entry : allCandidateCards) {
            if (!entry.isRandom() && entry.roleId().equals(roleId)) {
                this.inspectedCard = entry;
                this.showIntroOverlay = true;
                this.inspectScrollController.reset();
                return;
            }
        }
    }

    public List<CardEntry> filteredCardsView() {
        return List.copyOf(filteredCards);
    }

    public int factionCount(DraftFaction faction) {
        return factionCounts[faction.ordinal()];
    }

    public int activeFactionIndex() {
        return activeFactionIndex;
    }

    // ==================== 2. 纯函数阵营分类、拼音匹配与双分辨率几何求解器 ====================

    public static DraftFaction classifyDraftFaction(@Nullable SRERole role, @Nullable String fallbackRoleId) {
        if (role != null) {
            int rt = PlayerRoleWeightManager.getRoleType(role);
            if (rt == 4 || role.isKiller()) {
                return DraftFaction.KILLER;
            }
            if (rt == 5 || role.isVigilanteTeam()) {
                return DraftFaction.VIGILANTE;
            }
            if (rt == 1 || role.isInnocent()) {
                return DraftFaction.CIVILIAN;
            }
            return DraftFaction.NEUTRAL;
        }
        if (fallbackRoleId == null || fallbackRoleId.isEmpty() || "random".equalsIgnoreCase(fallbackRoleId)) {
            return DraftFaction.ALL;
        }
        String id = fallbackRoleId.toLowerCase(Locale.ROOT);
        if (id.contains("killer") || id.contains("murder") || id.contains("sniper")
                || id.contains("morphling") || id.contains("phantom") || id.contains("poisoner")
                || id.contains("stalker") || id.contains("assassin")) {
            return DraftFaction.KILLER;
        }
        if (id.contains("vigilante") || id.contains("sheriff") || id.contains("detective")
                || id.contains("officer") || id.contains("guard") || id.contains("inspector")) {
            return DraftFaction.VIGILANTE;
        }
        if (id.contains("jester") || id.contains("neutral") || id.contains("vulture")
                || id.contains("executioner") || id.contains("arsonist") || id.contains("amnesiac")
                || id.contains("fool")) {
            return DraftFaction.NEUTRAL;
        }
        return DraftFaction.CIVILIAN;
    }

    public static boolean matchesSearchQuery(@Nullable String rawQuery, @Nullable String displayName, @Nullable String roleId) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return true;
        }
        String q = rawQuery.trim().toLowerCase(Locale.ROOT);
        String name = displayName == null ? "" : displayName;
        if (!name.isEmpty()) {
            if (name.toLowerCase(Locale.ROOT).contains(q)
                    || PinYinUtils.matches(q, name)
                    || PinYinUtils.contains(q, name)) {
                return true;
            }
        }
        if (roleId != null && !roleId.isEmpty()) {
            String lowerId = roleId.toLowerCase(Locale.ROOT);
            if (lowerId.contains(q)) {
                return true;
            }
            int colon = lowerId.indexOf(':');
            if (colon >= 0 && colon + 1 < lowerId.length()) {
                String path = lowerId.substring(colon + 1).replace('_', ' ');
                if (path.contains(q)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Computes zero-overlap responsive cabinet geometry across {@code 960x540}, {@code 640x360},
     * and {@code 480x270}, keeping {@code panel.bottom() <= screenH - 28} (clearing the 22px bottom brass hotbar),
     * {@code searchEditBox.x() - searchWell.x() == 23}, and {@code scrollbarRail.x() - viewport.right() >= 4}.
     */
    public static DraftLayout solveDraftLayout(int screenW, int screenH, boolean rotationMode) {
        boolean compact = screenH <= 295 || screenW <= 510;
        int safeTop = compact ? 6 : 12;
        int safeBottom = Math.max(safeTop + 180, screenH - 28);

        int maxPanelW = compact ? 460 : 560;
        int sideMargin = compact ? 8 : 12;
        int panelW = Math.max(320, Math.min(maxPanelW, screenW - sideMargin * 2));
        int targetPanelH = compact ? 234 : 314;
        int panelH = Math.max(204, Math.min(targetPanelH, safeBottom - safeTop));

        int panelX = (screenW - panelW) / 2;
        int panelY = safeTop + Math.max(0, (safeBottom - safeTop - panelH) / 2);
        if (panelY + panelH > safeBottom) {
            panelY = Math.max(4, safeBottom - panelH);
        }

        int padX = compact ? 8 : 12;
        int innerX = panelX + padX;
        int innerW = panelW - padX * 2;
        int headerH = SleeperModalChrome.HEADER_HEIGHT;

        Rect panel = new Rect(panelX, panelY, panelW, panelH);
        Rect header = new Rect(panelX, panelY, panelW, headerH);
        Rect closeBtn = new Rect(panelX + panelW - 22, panelY + 5, 16, 16);

        int topGap = compact ? 3 : 4;
        int statusH = compact ? 16 : 18;
        int statusY = panelY + headerH + topGap;
        int chronoW = compact ? 120 : 142;
        int statusGap = compact ? 5 : 6;
        Rect statusPlaque = new Rect(innerX, statusY, Math.max(120, innerW - chronoW - statusGap), statusH);
        Rect chronometerPill = new Rect(innerX + innerW - chronoW, statusY, chronoW, statusH);

        int bodyTopY = statusY + statusH + (compact ? 3 : 4);
        int footerH = compact ? 16 : 18;
        int bottomPad = compact ? 5 : 6;
        int footerY = panelY + panelH - bottomPad - footerH;
        int bodyBottomY = footerY - (compact ? 3 : 4);
        int bodyH = Math.max(96, bodyBottomY - bodyTopY);

        Rect turnRail = null;
        Rect turnViewport = null;
        Rect turnScrollbar = null;
        int arenaX = innerX;
        int arenaW = innerW;

        if (rotationMode) {
            int railW = compact ? 96 : 118;
            int railGap = compact ? 6 : 8;
            turnRail = new Rect(innerX, bodyTopY, railW, bodyH);
            int headerBand = compact ? 16 : 18;
            turnViewport = new Rect(
                    turnRail.x() + 4,
                    turnRail.y() + headerBand,
                    turnRail.w() - 12,
                    Math.max(40, turnRail.h() - headerBand - 4)
            );
            turnScrollbar = new Rect(
                    turnRail.right() - 4,
                    turnViewport.y() + 1,
                    2,
                    Math.max(16, turnViewport.h() - 2)
            );
            arenaX = turnRail.right() + railGap;
            arenaW = Math.max(180, innerX + innerW - arenaX);
        }

        int searchH = compact ? 16 : 18;
        int countBadgeW = compact ? 62 : 74;
        int searchW = Math.max(110, arenaW - countBadgeW - 5);
        Rect searchWell = new Rect(arenaX, bodyTopY, searchW, searchH);
        int editInset = SleeperModalChrome.SEARCH_TEXT_LEFT_INSET;
        Rect searchEditBox = new Rect(
                searchWell.x() + editInset,
                searchWell.y() + (searchH - 8) / 2,
                Math.max(36, searchWell.w() - editInset - 18),
                10
        );
        Rect searchClearHit = new Rect(searchWell.right() - 16, searchWell.y() + (searchH - 14) / 2, 14, 14);
        Rect candidateCountBadge = new Rect(arenaX + arenaW - countBadgeW, bodyTopY, countBadgeW, searchH);

        int capY = searchWell.bottom() + (compact ? 3 : 4);
        int capH = compact ? 15 : 17;
        int factionCount = DraftFaction.values().length;
        int capGap = compact ? 3 : 4;
        int eachCapW = (arenaW - capGap * (factionCount - 1)) / factionCount;
        List<Rect> factionCapsules = new ArrayList<>(factionCount);
        for (int i = 0; i < factionCount; i++) {
            int cx = arenaX + i * (eachCapW + capGap);
            int cw = (i == factionCount - 1) ? (arenaX + arenaW - cx) : eachCapW;
            factionCapsules.add(new Rect(cx, capY, cw, capH));
        }

        int trayY = capY + capH + (compact ? 3 : 4);
        int trayH = Math.max(64, bodyBottomY - trayY);
        Rect tray = new Rect(arenaX, trayY, arenaW, trayH);

        // Leave >= 5px clear dark velvet channel between rightmost ticket edge and 2.5px brass scrollbar
        Rect scrollbarRail = new Rect(tray.right() - 6, tray.y() + 5, 3, Math.max(18, tray.h() - 10));
        int viewportPadLeft = compact ? 4 : 5;
        int viewportRightEdge = scrollbarRail.x() - (SCROLLBAR_VELVET_CHANNEL_MIN_PX + 1);
        int viewportW = Math.max(150, viewportRightEdge - (tray.x() + viewportPadLeft));
        int viewportPadV = compact ? 4 : 5;
        Rect viewport = new Rect(
                tray.x() + viewportPadLeft,
                tray.y() + viewportPadV,
                viewportW,
                Math.max(48, tray.h() - viewportPadV * 2)
        );

        int columns;
        if (!compact && !rotationMode && viewportW >= 480) {
            columns = 4;
        } else if (viewportW >= 300) {
            columns = 3;
        } else {
            columns = Math.max(1, viewportW / 104);
        }

        int cardGapX = compact ? 4 : 6;
        int cardGapY = compact ? 4 : 5;
        int cardW = Math.max(84, (viewportW - cardGapX * (columns - 1)) / columns);
        int cardH = compact ? 28 : 32;
        int stubWidth = compact ? 18 : 22;

        int actionBtnW = compact ? 76 : 92;
        Rect footerBar = new Rect(innerX, footerY, Math.max(120, innerW - actionBtnW - 6), footerH);
        Rect actionBtn = new Rect(innerX + innerW - actionBtnW, footerY, actionBtnW, footerH);

        int turnRowH = compact ? 16 : 18;
        int turnRowGap = 2;

        return new DraftLayout(
                panel,
                header,
                closeBtn,
                statusPlaque,
                chronometerPill,
                turnRail,
                turnViewport,
                turnScrollbar,
                searchWell,
                searchEditBox,
                searchClearHit,
                candidateCountBadge,
                List.copyOf(factionCapsules),
                tray,
                viewport,
                scrollbarRail,
                footerBar,
                actionBtn,
                columns,
                cardW,
                cardH,
                cardGapX,
                cardGapY,
                stubWidth,
                turnRowH,
                turnRowGap,
                compact
        );
    }

    // ==================== 3. 状态查询与候选池构建 ====================

    public boolean isRotationMode() {
        return state != null && "role_rotation".equals(state.modePath());
    }

    public boolean canLocalPlayerSelectNow() {
        if (state == null || state.adjustPhase()) {
            return false;
        }
        if (isRotationMode()) {
            return state.localPlayerIndex() >= 0 && state.localPlayerIndex() == state.currentTurnIndex();
        }
        return true;
    }

    public String resolveOwnSelectedRoleId() {
        if (auditSelectedRoleOverride != null) {
            return auditSelectedRoleOverride;
        }
        if (state == null) {
            return "";
        }
        int idx = state.localPlayerIndex();
        if (idx >= 0 && idx < state.players().size()) {
            String vis = state.players().get(idx).visibleRoleId();
            return vis != null ? vis : "";
        }
        return "";
    }

    private void rebuildCards() {
        allCandidateCards.clear();
        filteredCards.clear();
        for (int i = 0; i < factionCounts.length; i++) {
            factionCounts[i] = 0;
        }
        if (state == null) {
            return;
        }

        // Map roles already claimed by OTHER players in rotation mode
        Map<String, String> takenByName = new HashMap<>();
        Map<String, Integer> takenByOrder = new HashMap<>();
        if (isRotationMode()) {
            List<RoleDraftSyncS2CPayload.PlayerSlot> players = state.players();
            for (int i = 0; i < players.size(); i++) {
                if (i == state.localPlayerIndex()) {
                    continue;
                }
                RoleDraftSyncS2CPayload.PlayerSlot slot = players.get(i);
                String picked = slot.visibleRoleId();
                if (slot.hasSelected() && picked != null && !picked.isEmpty() && !"random".equalsIgnoreCase(picked)) {
                    takenByName.putIfAbsent(picked, slot.name());
                    takenByOrder.putIfAbsent(picked, i + 1);
                }
            }
        }

        if (state.allowRandom()) {
            CardEntry randomEntry = new CardEntry(
                    "random",
                    null,
                    Component.translatable("screen.sre.role_draft.random_ticket"),
                    DraftFaction.ALL,
                    SleeperModalChrome.BRASS_HI,
                    true,
                    null,
                    0
            );
            allCandidateCards.add(randomEntry);
        }

        for (String idStr : state.candidateRoleIds()) {
            if (idStr == null || idStr.isBlank()) {
                continue;
            }
            ResourceLocation id = ResourceLocation.tryParse(idStr);
            if (id == null) {
                continue;
            }
            SRERole role = lookupRoleSafe(id);
            Component label = resolveRoleDisplayName(role, id);
            DraftFaction faction = classifyDraftFaction(role, idStr);
            int baseRgb = role != null ? role.color() : faction.waxColor;
            int liftedColor = NocturnalUiMotion.liftRoleColorHsl(baseRgb);
            CardEntry entry = new CardEntry(
                    idStr,
                    role,
                    label,
                    faction,
                    liftedColor,
                    false,
                    takenByName.get(idStr),
                    takenByOrder.getOrDefault(idStr, 0)
            );
            allCandidateCards.add(entry);
        }

        // Compute per-faction counts matching current search query so capsule counts reflect live search!
        String q = this.searchQuery;
        DraftFaction selectedFaction = DraftFaction.byIndex(this.activeFactionIndex);
        for (CardEntry card : allCandidateCards) {
            String plain = card.isRandom()
                    ? (safePlainText(card.label()) + " random 随机")
                    : safePlainText(card.label());
            if (!matchesSearchQuery(q, plain, card.roleId())) {
                continue;
            }
            factionCounts[DraftFaction.ALL.ordinal()]++;
            if (!card.isRandom() && card.faction() != DraftFaction.ALL) {
                factionCounts[card.faction().ordinal()]++;
            }
            if (selectedFaction == DraftFaction.ALL || (!card.isRandom() && card.faction() == selectedFaction)) {
                filteredCards.add(card);
            }
        }

        if (focusedCardIndex >= filteredCards.size()) {
            focusedCardIndex = filteredCards.isEmpty() ? -1 : (filteredCards.size() - 1);
        }
    }

    private static @Nullable SRERole lookupRoleSafe(ResourceLocation id) {
        try {
            if (Minecraft.getInstance() == null) {
                return null;
            }
            return TMMRoles.ROLES.get(id);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Component resolveRoleDisplayName(@Nullable SRERole role, ResourceLocation id) {
        if (role != null) {
            try {
                return RoleUtils.getRoleName(role);
            } catch (Throwable ignored) {
            }
        }
        String key = "announcement.star.role." + id.getPath();
        try {
            if (Language.getInstance().has(key)) {
                return Component.translatable(key);
            }
        } catch (Throwable ignored) {
        }
        String pretty = id.getPath().replace('_', ' ');
        if (!pretty.isEmpty()) {
            pretty = Character.toUpperCase(pretty.charAt(0)) + pretty.substring(1);
        }
        return Component.literal(pretty);
    }

    private static String safePlainText(Component comp) {
        try {
            return TrainHudChrome.cleanPlainText(comp);
        } catch (Throwable ignored) {
            return comp != null ? comp.getString() : "";
        }
    }

    // ==================== 4. 生命周期与控件绑定 ====================

    @Override
    protected void init() {
        super.init();
        try {
            OptimizedTextRenderer.INSTANCE.markTickDirty();
        } catch (Throwable ignored) {
        }

        this.layout = solveDraftLayout(this.width, this.height, isRotationMode());
        this.factionSpringSnapPending = true;

        if (!transitionInitialized) {
            modalTransition.open(SleeperModalChrome.isLowMotion());
            SleeperModalChrome.registerActiveTransition(modalTransition);
            transitionInitialized = true;
        }

        DraftLayout dl = this.layout;
        this.searchBox = SleeperModalChrome.createSearchEditBox(
                this.font,
                dl.searchEditBox(),
                Component.translatable("screen.sre.role_draft.search_hint")
        );
        this.searchBox.setValue(this.searchQuery);
        this.searchBox.setResponder(text -> {
            String trimmed = text == null ? "" : text.trim();
            if (!trimmed.equals(this.searchQuery)) {
                this.searchQuery = trimmed;
                this.roleScrollController.reset();
                rebuildCards();
            }
        });
        this.addWidget(this.searchBox);

        this.closeActionButton = new SleeperButton(
                dl.actionBtn().x(),
                dl.actionBtn().y(),
                dl.actionBtn().w(),
                dl.actionBtn().h(),
                Component.translatable("screen.sre.role_draft.hide_console"),
                true,
                btn -> requestGracefulClose()
        );
        this.addWidget(this.closeActionButton);

        rebuildCards();
    }

    private void syncWidgetBounds() {
        DraftLayout dl = this.layout;
        if (dl == null) {
            return;
        }
        if (this.searchBox != null) {
            this.searchBox.setX(dl.searchEditBox().x());
            this.searchBox.setY(dl.searchEditBox().y());
            this.searchBox.setWidth(dl.searchEditBox().w());
            this.searchBox.setHeight(dl.searchEditBox().h());
        }
        if (this.closeActionButton != null) {
            this.closeActionButton.setX(dl.actionBtn().x());
            this.closeActionButton.setY(dl.actionBtn().y());
            this.closeActionButton.setWidth(dl.actionBtn().w());
            this.closeActionButton.setHeight(dl.actionBtn().h());
        }
    }

    private void requestGracefulClose() {
        if (this.showIntroOverlay) {
            this.showIntroOverlay = false;
            this.inspectedCard = null;
            return;
        }
        boolean lowMotion = SleeperModalChrome.isLowMotion();
        if (!modalTransition.isClosing()) {
            if (!lowMotion) {
                playUiClick(0.92f, 0.20f);
            }
            modalTransition.beginClose(this::performCloseImmediate, lowMotion);
        }
    }

    private void performCloseImmediate() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(null);
        }
    }

    @Override
    public void onClose() {
        requestGracefulClose();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Intentionally empty: suppresses vanilla 1.21 Gaussian blur to prevent "Can only blur once per frame"
    }

    // ==================== 5. 主绘制管线 ====================

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long nowMs = Util.getMillis();
        float dtSec = lastFrameMs < 0L ? (1.0f / 60.0f) : Mth.clamp((nowMs - lastFrameMs) / 1000.0f, 0.0f, 0.05f);
        lastFrameMs = nowMs;

        boolean lowMotion = SleeperModalChrome.isLowMotion();
        modalTransition.update(nowMs, lowMotion);
        if (modalTransition.isCloseCompleted()) {
            return;
        }

        if (this.layout == null) {
            this.layout = solveDraftLayout(this.width, this.height, isRotationMode());
            syncWidgetBounds();
        }
        DraftLayout dl = this.layout;

        int maxRoleScroll = dl.maxRoleScrollY(filteredCards.size());
        roleScrollController.update(nowMs, maxRoleScroll, lowMotion, 0.0f);
        if (dl.turnViewport() != null && state != null) {
            int maxTurnScroll = dl.maxTurnScrollY(state.players().size());
            turnScrollController.update(nowMs, maxTurnScroll, lowMotion, 0.0f);
        }

        // Update Spring1D sliding faction capsule indicator (snaps on frame 0 so it never flies from (0,0))
        List<Rect> caps = dl.factionCapsules();
        if (!caps.isEmpty()) {
            Rect targetCap = caps.get(Mth.clamp(activeFactionIndex, 0, caps.size() - 1));
            if (factionSpringSnapPending || lowMotion || modalTransition.isAuditFrozen()) {
                factionIndicatorX.snap(targetCap.x());
                factionIndicatorW.snap(targetCap.w());
                factionSpringSnapPending = false;
            } else {
                factionIndicatorX.step(targetCap.x(), dtSec, FACTION_TAB_OMEGA, FACTION_TAB_ZETA, false);
                factionIndicatorW.step(targetCap.w(), dtSec, FACTION_TAB_OMEGA, FACTION_TAB_ZETA, false);
            }
        }

        SleeperModalChrome.drawBackdrop(g, this.width, this.height, modalTransition);
        if (modalTransition.alpha() <= 0.004f) {
            return;
        }

        int effMouseX = showIntroOverlay ? -9999 : mouseX;
        int effMouseY = showIntroOverlay ? -9999 : mouseY;

        SleeperModalChrome.beginModalContent(g, modalTransition);
        try {
            Component headerTitle = resolveTitle(state);
            SleeperModalChrome.drawModalFrame(
                    g, this.font, dl.panel(), dl.closeBtn(), headerTitle, false, effMouseX, effMouseY
            );

            if (state != null) {
                drawStatusAndChronometerBar(g, dl, nowMs, lowMotion);
                if (isRotationMode() && dl.turnRail() != null && dl.turnViewport() != null && dl.turnScrollbar() != null) {
                    drawTurnOrderRail(g, dl, effMouseX, effMouseY);
                }
                drawSearchAndCountRow(g, dl, effMouseX, effMouseY, partialTick);
                drawFactionCapsuleBar(g, dl, effMouseX, effMouseY);
                drawRoleTicketGrid(g, dl, dtSec, lowMotion, maxRoleScroll, effMouseX, effMouseY);
                drawFooterAndActionRow(g, dl, effMouseX, effMouseY, partialTick);

                if (showIntroOverlay && inspectedCard != null && !inspectedCard.isRandom()) {
                    drawRoleInspectionModal(g, dl, inspectedCard, nowMs, lowMotion, mouseX, mouseY);
                }
            }
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }

    private void drawStatusAndChronometerBar(GuiGraphics g, DraftLayout dl, long nowMs, boolean lowMotion) {
        Rect sp = dl.statusPlaque();
        Rect cp = dl.chronometerPill();

        String ownSelectionId = resolveOwnSelectedRoleId();
        boolean canPick = canLocalPlayerSelectNow();
        boolean adjust = state.adjustPhase();

        int statusAccent;
        Component statusComp;
        if (adjust) {
            statusAccent = SleeperModalChrome.BRASS;
            statusComp = Component.translatable("gui.sre.role_rotation.adjust_phase");
        } else if (!ownSelectionId.isEmpty()) {
            statusAccent = 0xFF63C795;
            Component pickedName = resolvePickedRoleName(ownSelectionId);
            statusComp = Component.translatable("screen.sre.role_draft.status_locked", pickedName);
        } else if (canPick) {
            statusAccent = SleeperModalChrome.BRASS_HI;
            statusComp = isRotationMode()
                    ? Component.translatable("screen.sre.role_draft.status_your_turn",
                            state.localPlayerIndex() + 1, Math.max(1, state.players().size()))
                    : Component.translatable("screen.sre.role_draft.status_free_pick");
        } else {
            statusAccent = SleeperModalChrome.TEXT_SECONDARY;
            int activeIdx = state.currentTurnIndex();
            if (isRotationMode() && activeIdx >= 0 && activeIdx < state.players().size()) {
                String activeName = state.players().get(activeIdx).name();
                statusComp = Component.translatable("screen.sre.role_draft.status_waiting_turn",
                        activeIdx + 1, activeName);
            } else {
                statusComp = Component.translatable("gui.sre.role_rotation.waiting");
            }
        }

        // 1) Status Plaque
        int remSec = Math.max(0, state.remainingSeconds());
        float progress = Mth.clamp(remSec / (float) Math.max(1, maxObservedSeconds), 0.0f, 1.0f);
        boolean urgent = remSec <= 5 && !adjust;
        float urgentPulse = (urgent && !lowMotion && !modalTransition.isAuditFrozen())
                ? (0.5f + 0.5f * Mth.sin((nowMs % 1000L) / 1000.0f * Mth.TWO_PI * 2.0f))
                : (urgent ? 1.0f : 0.0f);
        int chronoColor = urgent
                ? TrainHudChrome.lerpColor(0xFFE6A945, 0xFFE86A64, 0.65f + 0.35f * urgentPulse)
                : TrainHudChrome.signalProgressColor(1.0f - progress);

        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(sp.x(), sp.y(), sp.w(), sp.h(), 2.4f, 0xCC0D162A, 0xDC080E1C);
        geo.strokeChamferOctagonRing(sp.x(), sp.y(), sp.w(), sp.h(), 2.4f, 0.80f,
                TrainHudChrome.withFixedAlpha(statusAccent, 0x88),
                0x558A6A35,
                0x4047371F);
        geo.diamond(sp.x() + 8.0f, sp.y() + sp.h() * 0.5f, 2.2f, 2.2f, statusAccent);

        int mins = remSec / 60;
        int secs = remSec % 60;
        String timeStr = String.format(Locale.ROOT, "%02d:%02d", mins, secs);
        int monoW = NocturnalUiMotion.monospaceWidth(this.font, timeStr);
        ChronometerLayout chronoLayout = solveChronometerLayout(cp, monoW);

        // 2) Draft Countdown Chronometer Pill (Level -1 recessed horological bezel + graduated track)
        geo.fillChamferGradientOctagon(cp.x(), cp.y(), cp.w(), cp.h(), 2.4f, 0xDC070C17, 0xEA050811);
        float trackX = chronoLayout.trackX();
        float trackW = chronoLayout.trackW();
        float trackY = cp.y() + cp.h() * 0.5f - 2.0f;
        float trackH = 4.0f;
        geo.rect(trackX, trackY, trackX + trackW, trackY + trackH, 0xAA03050B);
        geo.rect(trackX, trackY - 0.5f, trackX + trackW, trackY, 0x388A6A35);
        geo.rect(trackX, trackY + trackH, trackX + trackW, trackY + trackH + 0.5f, 0x388A6A35);

        float fillW = trackW * progress;
        if (fillW > 0.5f) {
            int barLeft = TrainHudChrome.lerpColor(chronoColor, SleeperModalChrome.BRASS_HI, 0.25f);
            geo.rectH(trackX, trackY + 0.35f, trackX + fillW, trackY + trackH - 0.35f, barLeft, chronoColor);
        }
        // Graduated 25% / 50% / 75% brass tick notches along chronometer track
        for (int t = 1; t <= 3; t++) {
            float tx = trackX + trackW * (t * 0.25f);
            geo.rect(tx - 0.35f, trackY - 0.4f, tx + 0.35f, trackY + trackH + 0.4f, 0x77050811);
        }

        // Procedural pocket-watch dial emblem at left of Chronometer Pill
        float wx = cp.x() + 9.5f;
        float wy = cp.y() + cp.h() * 0.5f + 0.4f;
        geo.rect(wx - 1.2f, wy - 5.1f, wx + 1.2f, wy - 4.0f, chronoColor);
        geo.ring(wx, wy, 2.7f, 3.8f, 12, chronoColor);
        geo.line(wx, wy, wx, wy - 2.1f, 0.85f, SleeperModalChrome.TEXT_CHAMPAGNE);
        geo.line(wx, wy, wx + 1.6f, wy + 0.8f, 0.80f, chronoColor);

        int pillBdrTop = urgent ? chronoColor : SleeperModalChrome.BRASS;
        int pillBdrBot = urgent ? TrainHudChrome.withFixedAlpha(chronoColor, 0xAA) : SleeperModalChrome.BRASS_DARK;
        geo.strokeChamferOctagonRing(cp.x(), cp.y(), cp.w(), cp.h(), 2.4f, urgent ? 1.0f : 0.82f,
                pillBdrTop, pillBdrTop, pillBdrBot);
        geo.end();

        // Status text
        String cleanStatus = SleeperModalChrome.truncatePlain(
                this.font, safePlainText(statusComp), Math.max(40, sp.w() - 20)
        );
        NocturnalUiMotion.drawSafeString(
                g, this.font, cleanStatus,
                sp.x() + 15, sp.y() + (sp.h() - 8) / 2,
                canPick && ownSelectionId.isEmpty() ? SleeperModalChrome.TEXT_CHAMPAGNE : statusAccent,
                false
        );

        // Monospace countdown seconds ("00:24" or "01:05") with strict >= 6px gap after trackRight
        int timeY = cp.y() + (cp.h() - 8) / 2;
        NocturnalUiMotion.drawMonospaceString(
                g, this.font, timeStr, chronoLayout.digitsX(), timeY,
                urgent ? 0xFFFFB4AE : SleeperModalChrome.TEXT_CHAMPAGNE,
                true
        );
    }

    private Component resolvePickedRoleName(String roleId) {
        if ("random".equalsIgnoreCase(roleId)) {
            return Component.translatable("screen.sre.role_draft.random_ticket");
        }
        ResourceLocation parsed = ResourceLocation.tryParse(roleId);
        if (parsed != null) {
            SRERole r = lookupRoleSafe(parsed);
            return resolveRoleDisplayName(r, parsed);
        }
        return Component.literal(roleId);
    }

    private void drawTurnOrderRail(GuiGraphics g, DraftLayout dl, int mouseX, int mouseY) {
        Rect rail = dl.turnRail();
        Rect vp = dl.turnViewport();
        Rect sb = dl.turnScrollbar();
        if (rail == null || vp == null || sb == null || state == null) {
            return;
        }

        SleeperModalChrome.drawRecessedTray(g, rail);
        int headerH = vp.y() - rail.y();

        VectorBatch headGeo = VectorBatch.begin(g);
        headGeo.rect(rail.x() + 4.0f, vp.y() - 1.2f, rail.right() - 4.0f, vp.y() - 0.5f, 0x558A6A35);
        headGeo.end();

        String railTitle = SleeperModalChrome.truncatePlain(
                this.font,
                safePlainText(Component.translatable("screen.sre.role_draft.turn_rail_header", state.players().size())),
                rail.w() - 10
        );
        NocturnalUiMotion.drawSafeString(
                g, this.font, railTitle,
                rail.x() + (rail.w() - this.font.width(railTitle)) / 2,
                rail.y() + (headerH - 8) / 2,
                SleeperModalChrome.BRASS_HI,
                false
        );

        List<RoleDraftSyncS2CPayload.PlayerSlot> players = state.players();
        float scrollY = turnScrollController.offset();
        int pitch = dl.turnRowPitch();

        SleeperModalChrome.enableModalScissor(g, vp.x(), vp.y(), vp.right(), vp.bottom());
        try {
            for (int i = 0; i < players.size(); i++) {
                int ry = Math.round(vp.y() + i * pitch - scrollY);
                if (ry + dl.turnRowH() < vp.y() || ry > vp.bottom()) {
                    continue;
                }
                RoleDraftSyncS2CPayload.PlayerSlot slot = players.get(i);
                boolean isCurrent = !state.adjustPhase() && i == state.currentTurnIndex();
                boolean isMe = i == state.localPlayerIndex();
                boolean picked = slot.hasSelected() || (isMe && !resolveOwnSelectedRoleId().isEmpty());

                int topBg = isCurrent ? 0xE6263B68 : (isMe ? 0xCC1A2A4C : 0x990D1426);
                int botBg = isCurrent ? 0xF0172546 : (isMe ? 0xD8111C35 : 0xAA080D19);
                int bdr = isCurrent ? SleeperModalChrome.BRASS_HI : (picked ? 0x8863C795 : (isMe ? SleeperModalChrome.BRASS : 0x3E8A6A35));

                VectorBatch rowGeo = VectorBatch.begin(g);
                rowGeo.fillChamferGradientOctagon(vp.x(), ry, vp.w(), dl.turnRowH(), 2.0f, topBg, botBg);
                rowGeo.strokeChamferOctagonRing(vp.x(), ry, vp.w(), dl.turnRowH(), 2.0f, isCurrent ? 0.95f : 0.72f,
                        bdr, bdr, 0x4447371F);
                if (isCurrent) {
                    rowGeo.leftSpine(vp.x() + 0.9f, ry + 0.9f, 2.5f, dl.turnRowH() - 1.8f, 1.4f,
                            SleeperModalChrome.BRASS_HI, SleeperModalChrome.BRASS);
                }
                rowGeo.end();

                String orderStr = "#" + (i + 1);
                int textY = ry + (dl.turnRowH() - 8) / 2;
                NocturnalUiMotion.drawSafeString(
                        g, this.font, orderStr,
                        vp.x() + 4, textY,
                        isCurrent ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_MUTED,
                        false
                );

                String mark = picked ? "\u2713" : (isCurrent ? "\u25B8" : "");
                int markW = mark.isEmpty() ? 0 : (this.font.width(mark) + 3);
                int orderW = this.font.width(orderStr) + 4;
                int availNameW = Math.max(20, vp.w() - 8 - orderW - markW);
                String fitName;
                if (isMe) {
                    String youSuffix = "·" + safePlainText(Component.translatable("screen.sre.role_draft.you_short"));
                    int suffixW = this.font.width(youSuffix);
                    if (availNameW > suffixW + 8) {
                        fitName = SleeperModalChrome.truncatePlain(this.font, slot.name(), availNameW - suffixW) + youSuffix;
                    } else {
                        fitName = SleeperModalChrome.truncatePlain(this.font, slot.name() + youSuffix, availNameW);
                    }
                } else {
                    fitName = SleeperModalChrome.truncatePlain(this.font, slot.name(), availNameW);
                }
                int nameCol = isCurrent
                        ? SleeperModalChrome.TEXT_CHAMPAGNE
                        : (picked ? 0xFF8CD9B3 : (isMe ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_SECONDARY));
                NocturnalUiMotion.drawSafeString(g, this.font, fitName, vp.x() + 4 + orderW, textY, nameCol, false);

                if (!mark.isEmpty()) {
                    int markCol = picked ? 0xFF63C795 : SleeperModalChrome.BRASS_HI;
                    NocturnalUiMotion.drawSafeString(
                            g, this.font, mark,
                            vp.right() - 4 - this.font.width(mark), textY,
                            markCol, false
                    );
                }
            }
        } finally {
            g.disableScissor();
        }

        int maxTurnScroll = dl.maxTurnScrollY(players.size());
        if (maxTurnScroll > 0) {
            drawViewportVelvetFeather(g, vp, scrollY, maxTurnScroll);
            SleeperModalChrome.drawVerticalScrollChrome(
                    g, vp, sb, scrollY, maxTurnScroll, dl.turnContentHeight(players.size()), mouseX, mouseY
            );
        }
    }

    private void drawSearchAndCountRow(GuiGraphics g, DraftLayout dl, int mouseX, int mouseY, float partialTick) {
        boolean hasQuery = !this.searchQuery.isEmpty();
        boolean noMatch = hasQuery && this.filteredCards.isEmpty();
        SleeperModalChrome.drawSearchWell(
                g, this.font, dl.searchWell(), dl.searchClearHit(),
                this.searchBox, noMatch, mouseX, mouseY
        );
        if (this.searchBox != null && NocturnalUiMotion.currentUiAlpha() >= 0.08f) {
            this.searchBox.render(g, mouseX, mouseY, partialTick);
        }

        Rect badge = dl.candidateCountBadge();
        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(badge.x(), badge.y(), badge.w(), badge.h(), 2.4f, 0xB80B1324, 0xCC070C17);
        geo.strokeChamferOctagonRing(badge.x(), badge.y(), badge.w(), badge.h(), 2.4f, 0.78f,
                0x668A6A35, 0x558A6A35, 0x4447371F);
        geo.end();

        String countLabel = filteredCards.size() + "/" + allCandidateCards.size();
        int monoW = NocturnalUiMotion.monospaceWidth(this.font, countLabel);
        NocturnalUiMotion.drawMonospaceString(
                g, this.font, countLabel,
                badge.x() + (badge.w() - monoW) / 2,
                badge.y() + (badge.h() - 8) / 2,
                noMatch ? SleeperModalChrome.TEXT_DANGER_SOFT : SleeperModalChrome.BRASS_HI,
                false
        );
    }

    private void drawFactionCapsuleBar(GuiGraphics g, DraftLayout dl, int mouseX, int mouseY) {
        List<Rect> caps = dl.factionCapsules();
        DraftFaction[] factions = DraftFaction.values();
        int n = Math.min(factions.length, caps.size());
        if (n <= 0) {
            return;
        }

        VectorBatch geo = VectorBatch.begin(g);
        for (int i = 0; i < n; i++) {
            Rect r = caps.get(i);
            boolean active = i == activeFactionIndex;
            boolean hov = !modalTransition.isClosing() && r.contains(mouseX, mouseY);
            int top = active ? 0x90162442 : (hov ? 0xC0162442 : 0x8C0A1120);
            int bot = active ? 0xA40E182E : (hov ? 0xCC0E182E : 0x99060B15);
            int bdr = hov ? SleeperModalChrome.BRASS : 0x4E8A6A35;
            geo.fillChamferGradientOctagon(r.x(), r.y(), r.w(), r.h(), 2.2f, top, bot);
            geo.strokeChamferOctagonRing(r.x(), r.y(), r.w(), r.h(), 2.2f, 0.75f, bdr, bdr, 0x3A47371F);
        }

        DraftFaction activeFaction = DraftFaction.byIndex(activeFactionIndex);
        int activeAccent = NocturnalUiMotion.liftColorHsl(activeFaction.waxColor, 0.56f, 0.50f, 0.88f);
        float indX = factionIndicatorX.pos();
        float indW = Math.max(18.0f, factionIndicatorW.pos());
        Rect ref = caps.get(0);
        geo.fillChamferGradientOctagon(indX, ref.y(), indW, ref.h(), 2.2f, 0xE8223762, 0xF214213E);
        geo.rect(indX + 3.0f, ref.y() + 0.9f, indX + indW - 3.0f, ref.y() + 1.65f, 0x44F4D894);
        geo.strokeChamferOctagonRing(
                indX, ref.y(), indW, ref.h(),
                2.2f, 1.0f,
                SleeperModalChrome.BRASS_HI, activeAccent, SleeperModalChrome.BRASS_DIM
        );
        geo.end();

        for (int i = 0; i < n; i++) {
            Rect r = caps.get(i);
            DraftFaction f = factions[i];
            boolean active = i == activeFactionIndex;
            boolean hov = !modalTransition.isClosing() && r.contains(mouseX, mouseY);
            int accent = NocturnalUiMotion.liftColorHsl(f.waxColor, 0.56f, 0.50f, 0.88f);
            String name = safePlainText(Component.translatable(f.translationKey));
            String full = name + " " + factionCounts[i];
            if (this.font.width(full) > r.w() - 12) {
                full = SleeperModalChrome.truncatePlain(this.font, name, Math.max(16, r.w() - 10));
            }
            int tw = this.font.width(full);
            int contentW = 6 + tw;
            int sx = r.x() + Math.max(3, (r.w() - contentW) / 2);
            TrainHudChrome.drawMicroDiamond(
                    g, sx + 2, r.y() + r.h() / 2,
                    NocturnalUiMotion.modulateArgb(active ? SleeperModalChrome.BRASS_HI : accent)
            );
            int txtCol = active
                    ? SleeperModalChrome.TEXT_CHAMPAGNE
                    : (hov ? 0xFFDAD2BE : SleeperModalChrome.TEXT_SECONDARY);
            NocturnalUiMotion.drawSafeString(
                    g, this.font, full, sx + 6, r.y() + (r.h() - 8) / 2, txtCol, false
            );
        }
    }

    private void drawRoleTicketGrid(
            GuiGraphics g,
            DraftLayout dl,
            float dtSec,
            boolean lowMotion,
            int maxRoleScroll,
            int mouseX,
            int mouseY
    ) {
        SleeperModalChrome.drawRecessedTray(g, dl.tray());
        Rect vp = dl.viewport();
        float scrollY = roleScrollController.offset();
        String ownSelectedId = resolveOwnSelectedRoleId();
        boolean canSelectNow = canLocalPlayerSelectNow();

        hoveredCard = null;

        if (filteredCards.isEmpty()) {
            String emptyMsg = safePlainText(Component.translatable("screen.sre.role_draft.empty_filter"));
            NocturnalUiMotion.drawSafeString(
                    g, this.font, emptyMsg,
                    vp.x() + (vp.w() - this.font.width(emptyMsg)) / 2,
                    vp.y() + (vp.h() - 8) / 2,
                    SleeperModalChrome.TEXT_MUTED,
                    false
            );
            return;
        }

        SleeperModalChrome.enableModalScissor(g, vp.x(), vp.y(), vp.right(), vp.bottom());
        try {
            int visibleOrder = 0;
            for (int i = 0; i < filteredCards.size(); i++) {
                int cx = dl.cardX(i);
                int cy = dl.cardY(i, scrollY);
                if (cy + dl.cardH() < vp.y() || cy > vp.bottom()) {
                    continue;
                }
                CardEntry card = filteredCards.get(i);
                boolean insideViewportHit = mouseX >= Math.max(vp.x(), cx)
                        && mouseX < Math.min(vp.right(), cx + dl.cardW())
                        && mouseY >= Math.max(vp.y(), cy)
                        && mouseY < Math.min(vp.bottom(), cy + dl.cardH());
                if (insideViewportHit && !modalTransition.isClosing()) {
                    hoveredCard = card;
                }

                boolean selectedBySelf = !ownSelectedId.isEmpty() && ownSelectedId.equals(card.roleId());
                boolean focused = i == focusedCardIndex;
                boolean takenByOther = card.isTakenByOther() && !selectedBySelf;
                boolean activeHover = (insideViewportHit || focused) && !takenByOther;

                Spring1D hoverSpring = hoverSprings.computeIfAbsent(card.roleId(), k -> new Spring1D(0.0f));
                float hoverTarget = activeHover ? 1.0f : 0.0f;
                if (lowMotion || modalTransition.isAuditFrozen()) {
                    hoverSpring.snap(hoverTarget);
                } else {
                    hoverSpring.step(hoverTarget, dtSec, HOVER_SPRING_OMEGA, HOVER_SPRING_ZETA, false);
                }
                float hoverT = Mth.clamp(hoverSpring.pos(), 0.0f, 1.0f);

                // Staggered entrance (18ms step capped at 140ms)
                int staggerOrder = visibleOrder++;
                float delayCapSteps = CARD_STAGGER_MAX_DELAY_MS / CARD_STAGGER_STEP_MS;
                int clampedOrder = Math.min(staggerOrder, Math.round(delayCapSteps));
                float staggerProgress = (lowMotion || modalTransition.isClosing())
                        ? 1.0f
                        : modalTransition.stagger(clampedOrder, CARD_STAGGER_STEP_MS, CARD_STAGGER_ITEM_MS);
                int staggerDy = (lowMotion || modalTransition.isClosing())
                        ? 0
                        : Math.round((1.0f - staggerProgress) * 5.0f);
                float staggerAlpha = (lowMotion || modalTransition.isClosing())
                        ? 1.0f
                        : (0.22f + 0.78f * staggerProgress);

                if (staggerDy == 0 && staggerAlpha >= 0.999f) {
                    drawSingleRoleTicket(g, dl, card, cx, cy, selectedBySelf, takenByOther, canSelectNow, hoverT, lowMotion);
                } else {
                    g.pose().pushPose();
                    if (staggerDy != 0) {
                        g.pose().translate(0.0f, (float) staggerDy, 0.0f);
                    }
                    NocturnalUiMotion.pushUiAlpha(staggerAlpha);
                    try {
                        drawSingleRoleTicket(g, dl, card, cx, cy, selectedBySelf, takenByOther, canSelectNow, hoverT, lowMotion);
                    } finally {
                        g.flush();
                        NocturnalUiMotion.popUiAlpha();
                        g.pose().popPose();
                    }
                }
            }
        } finally {
            g.disableScissor();
        }

        if (maxRoleScroll > 0) {
            drawViewportVelvetFeather(g, vp, scrollY, maxRoleScroll);
            SleeperModalChrome.drawVerticalScrollChrome(
                    g, vp, dl.scrollbarRail(), scrollY, maxRoleScroll,
                    dl.contentHeight(filteredCards.size()), mouseX, mouseY
            );
        }
    }

    /**
     * Feathers partially clipped top/bottom cards smoothly into the recessed {@code #070C16} velvet well
     * with a crisp 6px vertical alpha ramp ({@code [R08-D3b]}).
     */
    private static void drawViewportVelvetFeather(GuiGraphics g, Rect vp, float scrollOffset, int maxScroll) {
        if (maxScroll <= 0) {
            return;
        }
        boolean fadeTop = scrollOffset > 0.5f;
        boolean fadeBottom = scrollOffset < maxScroll - 0.05f;
        if (!fadeTop && !fadeBottom) {
            return;
        }
        float x0 = vp.x() - 1.0f;
        float x1 = vp.right() + 1.0f;
        VectorBatch feather = VectorBatch.begin(g, 18.0f);
        if (fadeTop) {
            feather.rectV(x0, vp.y(), x1, vp.y() + VELVET_FEATHER_HEIGHT_PX, VELVET_FEATHER_EDGE, VELVET_FEATHER_CLEAR);
        }
        if (fadeBottom) {
            feather.rectV(x0, vp.bottom() - VELVET_FEATHER_HEIGHT_PX, x1, vp.bottom(), VELVET_FEATHER_CLEAR, VELVET_FEATHER_EDGE);
        }
        feather.end();
    }

    private void drawSingleRoleTicket(
            GuiGraphics g,
            DraftLayout dl,
            CardEntry card,
            int x,
            int y,
            boolean selectedBySelf,
            boolean takenByOther,
            boolean canSelectNow,
            float hoverT,
            boolean lowMotion
    ) {
        int w = dl.cardW();
        int h = dl.cardH();
        float lift = lowMotion ? 0.0f : (hoverT * 1.15f);
        float fy = y - lift;

        int waxAccent = takenByOther
                ? 0xFF566075
                : card.liftedAccentColor();

        int topPaper;
        int botPaper;
        int bdrTop;
        int bdrMid;
        int bdrBot;
        if (selectedBySelf) {
            topPaper = 0xFF2B4172;
            botPaper = 0xFF19284B;
            bdrTop = SleeperModalChrome.BRASS_HI;
            bdrMid = SleeperModalChrome.BRASS_HI;
            bdrBot = SleeperModalChrome.BRASS;
        } else if (takenByOther) {
            topPaper = 0xCC0D1322;
            botPaper = 0xD8080C17;
            bdrTop = bdrMid = 0x446E6452;
            bdrBot = 0x3447371F;
        } else {
            topPaper = TrainHudChrome.lerpColor(0xFF182544, 0xFF253966, hoverT);
            botPaper = TrainHudChrome.lerpColor(0xFF0E172C, 0xFF162444, hoverT);
            bdrTop = TrainHudChrome.lerpColor(0x988A6A35, SleeperModalChrome.BRASS_HI, hoverT);
            bdrMid = TrainHudChrome.lerpColor(0x808A6A35, SleeperModalChrome.BRASS, hoverT);
            bdrBot = TrainHudChrome.lerpColor(0x6647371F, SleeperModalChrome.BRASS_DIM, hoverT);
        }

        float c = dl.compact() ? 2.6f : 3.0f;
        float notchR = dl.compact() ? 2.6f : 3.0f;
        float bdrT = (selectedBySelf || hoverT > 0.25f) ? 1.0f : 0.85f;
        float midY = fy + h * 0.5f;
        int stubW = dl.stubWidth();
        float seamX = x + w - stubW;

        VectorBatch geo = VectorBatch.begin(g);
        if (selectedBySelf || hoverT > 0.05f) {
            geo.fillChamferGradientOctagon(
                    x - 0.9f, fy + 1.3f, w + 1.8f, h + 1.1f,
                    NocturnalUiMotion.outerChamfer(c, 0.9f), 0x34000000, 0x14000000
            );
        }

        // 1) Dual-notch ticket card face (both left & right semicircular punch cutouts stay 100% hollow)
        geo.fillTicketGradientDualNotch(x, fy, w, h, c, notchR, topPaper, botPaper);

        // 2) Right validation stub darkened tint
        int stubTint = selectedBySelf ? 0x44D0A658 : (takenByOther ? 0x3004070E : 0x3A060A14);
        float innerC = NocturnalUiMotion.innerChamfer(c, bdrT);
        geo.fillRightStubWithNotch(
                seamX, fy + bdrT, stubW - bdrT, h - bdrT * 2.0f,
                innerC, x + w, midY, Math.max(0.5f, notchR - bdrT), stubTint
        );

        // 3) Left sealing-wax spine cleanly split around left semicircular punch notch ([R03-D4] compliant!)
        int spineDark = TrainHudChrome.lerpColor(waxAccent, 0xFF000000, 0.28f);
        geo.leftSpineSplitAroundNotch(
                x + bdrT, fy + bdrT, 3.4f, h - bdrT * 2.0f,
                innerC, midY, notchR + 0.85f, waxAccent, spineDark
        );

        // 4) 2700K diagonal gilt sheen sweep on hover / selected (suppressed under F6 low-motion)
        if (!lowMotion && (hoverT > 0.08f || selectedBySelf)) {
            float sheenT = selectedBySelf ? 0.58f : hoverT;
            float bandCenter = x + 16.0f + sheenT * (w - stubW - 26.0f);
            float bw = 11.0f;
            float sx0 = Math.max(x + 6.0f, bandCenter - bw);
            float sx1 = Math.min(seamX - 2.0f, bandCenter + bw);
            if (sx1 > sx0 + 2.0f) {
                int giltAlpha = Math.round((selectedBySelf ? 14 : 28) * sheenT);
                int giltCol = (giltAlpha << 24) | 0xF4D894;
                geo.quad(
                        sx0 + 3.0f, fy + bdrT + 0.5f, giltCol,
                        sx1 + 3.0f, fy + bdrT + 0.5f, 0x00F4D894,
                        sx1 - 3.0f, fy + h - bdrT - 0.5f, giltCol,
                        sx0 - 3.0f, fy + h - bdrT - 0.5f, 0x00F4D894
                );
            }
        }

        // 5) Vertical brass perforation dotted divider
        int perfCol = selectedBySelf
                ? 0xB8F4D894
                : (hoverT > 0.2f ? 0x88D0A658 : 0x4A8A6A35);
        for (float py = fy + 3.5f; py < fy + h - 3.5f; py += 3.5f) {
            geo.rect(seamX - 0.4f, py, seamX + 0.4f, Math.min(fy + h - 3.0f, py + 1.7f), perfCol);
        }

        // 6) Dual semicircular punch notch rims & CHAMFER_INSET_K outer ticket border
        geo.halfRingRight(x, midY, Math.max(0.4f, notchR - bdrT), notchR, 8, bdrMid);
        geo.halfRingLeft(x + w, midY, Math.max(0.4f, notchR - bdrT), notchR, 8, bdrMid);
        geo.ticketOutlineDualNotch(x, fy, w, h, c, notchR, bdrT, bdrTop, bdrMid, bdrBot);

        // Selected Brass Double-Bezel Lock (inner chamfered brass frame + wax stamp ring on stub)
        if (selectedBySelf) {
            float lockInset = 2.0f;
            geo.ticketOutlineDualNotch(
                    x + lockInset, fy + lockInset, w - lockInset * 2.0f, h - lockInset * 2.0f,
                    NocturnalUiMotion.innerChamfer(c, lockInset),
                    Math.max(0.5f, notchR - lockInset + 0.6f),
                    0.65f,
                    0xAAF4D894, 0x88D0A658, 0x778A6A35
            );
        }

        // 7) Faction Wax Crest Emblem (left of title) & Right Validation Stub Seal
        float crestCx = x + (dl.compact() ? 11.5f : 13.0f);
        drawFactionCrestGlyph(geo, crestCx, midY, card.isRandom() ? null : card.faction(), waxAccent, takenByOther);

        float stubCx = seamX + (stubW - notchR) * 0.48f;
        drawRightStubValidationGlyph(geo, stubCx, midY, selectedBySelf, takenByOther, card.isRandom(), canSelectNow, hoverT);
        geo.end();

        // 8) Crisp 1.0f integer-pixel role title & faction/status sub-tag
        int textLeft = x + (dl.compact() ? 19 : 22);
        int availTextW = Math.max(28, Math.round(seamX) - textLeft - 3);
        int iy = Math.round(fy);

        String roleTitle = SleeperModalChrome.truncatePlain(this.font, safePlainText(card.label()), availTextW);
        int titleCol = selectedBySelf
                ? SELECTED_TITLE_IVORY
                : (takenByOther
                        ? 0xFF6B7387
                        : (hoverT > 0.35f ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_CHAMPAGNE));
        int titleY = iy + (dl.compact() ? 4 : 5);
        boolean titleShadow = selectedBySelf || !takenByOther;
        NocturnalUiMotion.drawSafeString(g, this.font, roleTitle, textLeft, titleY, titleCol, titleShadow);

        String subText;
        int subCol;
        if (selectedBySelf) {
            subText = safePlainText(Component.translatable("screen.sre.role_draft.card_locked"));
            subCol = 0xFF7CE0AE;
        } else if (takenByOther) {
            subText = safePlainText(Component.translatable("screen.sre.role_draft.card_taken_by", card.takenByOrderNumber()));
            subCol = 0xFF6E7485;
        } else if (card.isRandom()) {
            subText = safePlainText(Component.translatable("screen.sre.role_draft.card_random_sub"));
            subCol = SleeperModalChrome.BRASS;
        } else {
            subText = safePlainText(Component.translatable(card.faction().translationKey));
            // Keep faction subtitles consistently color-coded by faction wax tone rather than chaotic per-role rainbow hues
            subCol = TrainHudChrome.lerpColor(card.faction().waxColor, SleeperModalChrome.TEXT_SECONDARY, 0.22f);
        }
        String fitSub = SleeperModalChrome.truncatePlain(this.font, subText, availTextW);
        int subY = iy + h - (dl.compact() ? 11 : 12);
        NocturnalUiMotion.drawSafeString(g, this.font, fitSub, textLeft, subY, subCol, false);

        if (takenByOther && card.takenByOrderNumber() > 0) {
            String ordTag = "#" + card.takenByOrderNumber();
            int tw = this.font.width(ordTag);
            NocturnalUiMotion.drawSafeString(
                    g, this.font, ordTag,
                    Math.round(stubCx - tw * 0.5f), iy + (h - 8) / 2,
                    0xFF7D8599, false
            );
        }
    }

    private static void drawFactionCrestGlyph(
            VectorBatch geo,
            float cx,
            float cy,
            @Nullable DraftFaction faction,
            int accent,
            boolean dimmed
    ) {
        int rim = dimmed ? 0x66566075 : TrainHudChrome.withFixedAlpha(accent, 0xCC);
        int core = dimmed ? 0x8868738A : accent;
        int dark = 0xAA060A14;

        geo.disc(cx, cy, 4.4f, 10, dark);
        geo.ring(cx, cy, 3.5f, 4.4f, 10, rim);

        if (faction == null) {
            // Random Die Crest (3 micro brass pips)
            geo.diamond(cx - 1.3f, cy - 1.2f, 0.9f, 0.9f, SleeperModalChrome.BRASS_HI);
            geo.diamond(cx + 1.3f, cy + 1.2f, 0.9f, 0.9f, SleeperModalChrome.BRASS_HI);
            geo.diamond(cx, cy, 1.0f, 1.0f, core);
            return;
        }
        switch (faction) {
            case VIGILANTE -> {
                // Shield crest
                geo.quad(cx - 2.0f, cy - 2.2f, core, cx + 2.0f, cy - 2.2f, core,
                        cx + 1.7f, cy + 0.4f, core, cx - 1.7f, cy + 0.4f, core);
                geo.tri(cx - 1.7f, cy + 0.4f, core, cx + 1.7f, cy + 0.4f, core, cx, cy + 2.5f, SleeperModalChrome.BRASS_HI);
            }
            case KILLER -> {
                // Crimson crossed blade diamond
                geo.diamond(cx, cy, 2.2f, 2.5f, core);
                geo.line(cx - 2.0f, cy - 2.0f, cx + 2.0f, cy + 2.0f, 0.75f, SleeperModalChrome.TEXT_CHAMPAGNE);
            }
            case NEUTRAL -> {
                // Hollow balance diamond + inner core
                geo.hollowDiamond(cx, cy, 2.5f, 2.5f, 0.75f, core);
                geo.diamond(cx, cy, 0.95f, 0.95f, SleeperModalChrome.BRASS_HI);
            }
            default -> {
                // Civilian passenger emerald star-diamond
                geo.diamond(cx, cy, 2.2f, 2.2f, core);
                geo.diamond(cx, cy, 1.0f, 1.0f, SleeperModalChrome.TEXT_CHAMPAGNE);
            }
        }
    }

    private static void drawRightStubValidationGlyph(
            VectorBatch geo,
            float cx,
            float cy,
            boolean selectedBySelf,
            boolean takenByOther,
            boolean isRandom,
            boolean canSelectNow,
            float hoverT
    ) {
        if (takenByOther) {
            return;
        }
        if (selectedBySelf) {
            // Double-ring brass wax approval stamp + crisp checkmark
            geo.disc(cx, cy, 5.2f, 12, 0xCC1E352B);
            geo.ring(cx, cy, 4.1f, 5.2f, 12, SleeperModalChrome.BRASS_HI);
            geo.line(cx - 2.2f, cy + 0.2f, cx - 0.6f, cy + 1.9f, 1.15f, 0xFF7CE0AE);
            geo.line(cx - 0.6f, cy + 1.9f, cx + 2.5f, cy - 1.8f, 1.15f, SleeperModalChrome.BRASS_HI);
            return;
        }
        int col = canSelectNow
                ? TrainHudChrome.lerpColor(SleeperModalChrome.BRASS_DIM, SleeperModalChrome.BRASS_HI, hoverT)
                : 0x558A6A35;
        if (isRandom) {
            geo.hollowDiamond(cx, cy, 3.6f, 3.6f, 0.85f, col);
            geo.diamond(cx, cy, 1.3f, 1.3f, col);
        } else {
            geo.hollowDiamond(cx, cy, 3.2f, 3.2f, 0.80f, col);
            if (hoverT > 0.2f && canSelectNow) {
                geo.diamond(cx, cy, 1.3f, 1.3f, SleeperModalChrome.BRASS_HI);
            }
        }
    }

    private void drawFooterAndActionRow(GuiGraphics g, DraftLayout dl, int mouseX, int mouseY, float partialTick) {
        CardEntry preview = hoveredCard;
        if (preview == null && focusedCardIndex >= 0 && focusedCardIndex < filteredCards.size()) {
            preview = filteredCards.get(focusedCardIndex);
        }

        SRERole previewRole = preview != null ? preview.role() : null;
        String customText = null;
        if (preview != null && preview.isRandom()) {
            customText = safePlainText(Component.translatable("screen.sre.role_draft.random_desc"));
        } else if (preview != null && preview.isTakenByOther()) {
            customText = safePlainText(Component.translatable(
                    "screen.sre.role_draft.taken_desc",
                    preview.takenByOrderNumber(),
                    preview.takenByPlayerName()
            ));
        }

        SleeperModalChrome.drawFooterPreviewBar(
                g,
                this.font,
                dl.footerBar(),
                previewRole,
                customText,
                Component.translatable("screen.sre.role_draft.footer_hint")
        );

        if (this.closeActionButton != null && NocturnalUiMotion.currentUiAlpha() >= 0.08f) {
            this.closeActionButton.render(g, mouseX, mouseY, partialTick);
        }
    }

    private void drawRoleInspectionModal(
            GuiGraphics g,
            DraftLayout dl,
            CardEntry card,
            long nowMs,
            boolean lowMotion,
            int mouseX,
            int mouseY
    ) {
        Rect p = dl.panel();
        int mw = Math.min(340, p.w() - 28);
        int mh = Math.min(186, p.h() - 32);
        int mx = p.x() + (p.w() - mw) / 2;
        int my = p.y() + (p.h() - mh) / 2;
        Rect closeHit = new Rect(mx + mw - 20, my + 4, 15, 15);
        boolean closeHov = closeHit.contains(mouseX, mouseY);

        VectorBatch geo = VectorBatch.begin(g);
        // Dimmed backdrop over parent cabinet
        geo.fillChamferOctagon(p.x() + 1.0f, p.y() + 1.0f, p.w() - 2.0f, p.h() - 2.0f,
                SleeperModalChrome.MAIN_CHAMFER, 0xB404070E);

        // Dossier cabinet
        float c = 4.5f;
        geo.fillChamferGradientOctagon(mx, my, mw, mh, c, 0xFA14203A, 0xFC0A1120);
        geo.topCrownOctagonV(mx + 1.0f, my + 1.0f, mw - 2.0f, 22.0f,
                NocturnalUiMotion.innerChamfer(c, 1.0f), 0xFF182646, 0xFF0C1426);
        geo.rect(mx + 4.0f, my + 23.0f, mx + mw - 4.0f, my + 23.8f,
                TrainHudChrome.withFixedAlpha(card.liftedAccentColor(), 0xAA));
        geo.strokeChamferOctagonRing(mx, my, mw, mh, c, 1.1f,
                SleeperModalChrome.BRASS_HI, card.liftedAccentColor(), SleeperModalChrome.BRASS_DARK);
        geo.strokeChamferOctagonRing(
                mx + 2.2f, my + 2.2f, mw - 4.4f, mh - 4.4f,
                NocturnalUiMotion.innerChamfer(c, 2.2f), 0.65f,
                SleeperModalChrome.BRASS_INNER, SleeperModalChrome.BRASS_INNER, 0x3847371F
        );

        // Close micro button
        geo.fillChamferOctagon(closeHit.x(), closeHit.y(), closeHit.w(), closeHit.h(), 2.0f,
                closeHov ? 0xCC293B62 : 0x880B1222);
        geo.strokeChamferOctagonRing(closeHit.x(), closeHit.y(), closeHit.w(), closeHit.h(), 2.0f, 0.8f,
                closeHov ? SleeperModalChrome.BRASS_HI : 0x888A6A35,
                SleeperModalChrome.BRASS_DIM, SleeperModalChrome.BRASS_DARK);
        float bcx = closeHit.x() + closeHit.w() * 0.5f;
        float bcy = closeHit.y() + closeHit.h() * 0.5f;
        geo.line(bcx - 2.5f, bcy - 2.5f, bcx + 2.5f, bcy + 2.5f, 1.05f,
                closeHov ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_CHAMPAGNE);
        geo.line(bcx + 2.5f, bcy - 2.5f, bcx - 2.5f, bcy + 2.5f, 1.05f,
                closeHov ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_CHAMPAGNE);

        drawFactionCrestGlyph(geo, mx + 12.0f, my + 12.0f, card.faction(), card.liftedAccentColor(), false);
        geo.end();

        String factionTag = "[" + safePlainText(Component.translatable(card.faction().translationKey)) + "]";
        String roleTitle = safePlainText(card.label());
        NocturnalUiMotion.drawSafeString(g, this.font, roleTitle, mx + 21, my + 8, SleeperModalChrome.BRASS_HI, true);
        NocturnalUiMotion.drawSafeString(
                g, this.font, factionTag,
                mx + 26 + this.font.width(roleTitle), my + 8,
                card.liftedAccentColor(), false
        );

        Rect bodyVp = new Rect(mx + 10, my + 28, mw - 24, mh - 48);
        Rect bodySb = new Rect(mx + mw - 8, bodyVp.y() + 1, 3, Math.max(16, bodyVp.h() - 2));
        Component desc = resolveRoleDescriptionSafe(card.roleId());
        List<FormattedCharSequence> lines = this.font.split(desc, bodyVp.w());
        int lineStep = 11;
        int contentH = lines.size() * lineStep;
        int maxInspectScroll = Math.max(0, contentH - bodyVp.h());
        inspectScrollController.update(nowMs, maxInspectScroll, lowMotion, 0.0f);
        float scrollY = inspectScrollController.offset();

        SleeperModalChrome.enableModalScissor(g, bodyVp.x(), bodyVp.y(), bodyVp.right(), bodyVp.bottom());
        try {
            int safeCol = NocturnalUiMotion.withSafeTextAlpha(SleeperModalChrome.TEXT_CHAMPAGNE, NocturnalUiMotion.currentUiAlpha());
            if (NocturnalUiMotion.isRenderableTextAlpha(safeCol)) {
                for (int i = 0; i < lines.size(); i++) {
                    int ly = Math.round(bodyVp.y() + i * lineStep - scrollY);
                    if (ly + 9 < bodyVp.y() || ly > bodyVp.bottom()) {
                        continue;
                    }
                    g.drawString(this.font, lines.get(i), bodyVp.x(), ly, safeCol, false);
                }
            }
        } finally {
            g.disableScissor();
        }

        if (maxInspectScroll > 0) {
            SleeperModalChrome.drawVerticalScrollChrome(
                    g, bodyVp, bodySb, scrollY, maxInspectScroll, contentH, mouseX, mouseY
            );
        }

        String closeHint = safePlainText(Component.translatable("screen.sre.role_draft.inspect_close_hint"));
        NocturnalUiMotion.drawSafeString(
                g, this.font, closeHint,
                mx + (mw - this.font.width(closeHint)) / 2,
                my + mh - 14,
                SleeperModalChrome.TEXT_MUTED,
                false
        );
    }

    private static Component resolveRoleDescriptionSafe(String roleId) {
        try {
            return RoleUtils.getRoleDescription(roleId);
        } catch (Throwable ignored) {
            return Component.literal(roleId);
        }
    }

    // ==================== 6. 鼠标与键盘无障碍交互 ====================

    private void dispatchRoleSelection(CardEntry card) {
        if (state == null || !canLocalPlayerSelectNow() || card.isTakenByOther()) {
            return;
        }
        playUiClick(1.06f, 0.26f);
        try {
            if (ClientPlayNetworking.canSend(RoleDraftSelectC2SPayload.ID)) {
                ClientPlayNetworking.send(new RoleDraftSelectC2SPayload(state.modePath(), card.roleId()));
            } else {
                this.auditSelectedRoleOverride = card.roleId();
            }
        } catch (Throwable ignored) {
            this.auditSelectedRoleOverride = card.roleId();
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (modalTransition.isClosing()) {
            return true;
        }
        DraftLayout dl = this.layout;
        if (dl == null) {
            return super.mouseClicked(mouseX, mouseY, button);
        }

        if (showIntroOverlay) {
            showIntroOverlay = false;
            inspectedCard = null;
            playUiClick(0.95f, 0.18f);
            return true;
        }

        if (button == 0 && dl.closeBtn().contains(mouseX, mouseY)) {
            requestGracefulClose();
            return true;
        }

        if (button == 0 && !this.searchQuery.isEmpty() && dl.searchClearHit().contains(mouseX, mouseY)) {
            if (this.searchBox != null) {
                this.searchBox.setValue("");
                this.searchBox.setFocused(true);
                this.setFocused(this.searchBox);
            } else {
                setAuditSearchQuery("");
            }
            playUiClick(1.10f, 0.18f);
            return true;
        }

        if (button == 0 && dl.searchWell().contains(mouseX, mouseY) && this.searchBox != null) {
            this.searchBox.setFocused(true);
            this.setFocused(this.searchBox);
            return this.searchBox.mouseClicked(mouseX, mouseY, button) || true;
        } else if (this.searchBox != null && !dl.searchWell().contains(mouseX, mouseY)) {
            this.searchBox.setFocused(false);
        }

        if (button == 0) {
            List<Rect> caps = dl.factionCapsules();
            for (int i = 0; i < caps.size(); i++) {
                if (caps.get(i).contains(mouseX, mouseY)) {
                    if (this.activeFactionIndex != i) {
                        this.activeFactionIndex = i;
                        this.roleScrollController.reset();
                        rebuildCards();
                        playUiClick(1.08f, 0.20f);
                    }
                    return true;
                }
            }
        }

        if (button == 0 && roleScrollController.mouseClickedTrack(
                mouseX, mouseY, dl.scrollbarRail(), false, dl.viewport().h(), dl.contentHeight(filteredCards.size()))) {
            return true;
        }
        if (button == 0 && dl.turnScrollbar() != null && dl.turnViewport() != null && state != null
                && turnScrollController.mouseClickedTrack(
                        mouseX, mouseY, dl.turnScrollbar(), false,
                        dl.turnViewport().h(), dl.turnContentHeight(state.players().size()))) {
            return true;
        }

        if (this.closeActionButton != null && this.closeActionButton.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }

        if (hoveredCard != null && dl.viewport().contains(mouseX, mouseY)) {
            if (button == 1 && !hoveredCard.isRandom()) {
                inspectedCard = hoveredCard;
                showIntroOverlay = true;
                inspectScrollController.reset();
                playUiClick(1.02f, 0.20f);
                return true;
            }
            if (button == 0 && canLocalPlayerSelectNow() && !hoveredCard.isTakenByOther()) {
                dispatchRoleSelection(hoveredCard);
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        DraftLayout dl = this.layout;
        if (dl != null && button == 0) {
            if (roleScrollController.mouseDraggedTrack(
                    mouseX, mouseY, dl.scrollbarRail(), false, dl.viewport().h(), dl.contentHeight(filteredCards.size()))) {
                return true;
            }
            if (dl.turnScrollbar() != null && dl.turnViewport() != null && state != null
                    && turnScrollController.mouseDraggedTrack(
                            mouseX, mouseY, dl.turnScrollbar(), false,
                            dl.turnViewport().h(), dl.turnContentHeight(state.players().size()))) {
                return true;
            }
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        roleScrollController.mouseReleased();
        turnScrollController.mouseReleased();
        inspectScrollController.mouseReleased();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (state == null || this.layout == null) {
            return false;
        }
        long nowMs = Util.getMillis();
        DraftLayout dl = this.layout;
        if (showIntroOverlay) {
            return inspectScrollController.scrollBy(scrollY, 22.0f, 600.0f, nowMs);
        }
        if (isRotationMode() && dl.turnRail() != null && dl.turnRail().contains(mouseX, mouseY)) {
            int maxTurn = dl.maxTurnScrollY(state.players().size());
            return turnScrollController.scrollBy(scrollY, dl.turnRowPitch() * 1.5f, maxTurn, nowMs);
        }
        int maxRole = dl.maxRoleScrollY(filteredCards.size());
        return roleScrollController.scrollBy(scrollY, dl.rowPitch() * 1.25f, maxRole, nowMs);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (SleeperModalChrome.handleGlobalHotkeys(keyCode)) {
            return true;
        }
        if (showIntroOverlay) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_U) {
                showIntroOverlay = false;
                inspectedCard = null;
                return true;
            }
            return true;
        }
        if (this.searchBox != null && this.searchBox.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                this.searchBox.setFocused(false);
                this.setFocused(null);
                return true;
            }
            return this.searchBox.keyPressed(keyCode, scanCode, modifiers);
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            requestGracefulClose();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_TAB) {
            int count = DraftFaction.values().length;
            int step = (modifiers & GLFW.GLFW_MOD_SHIFT) != 0 ? -1 : 1;
            this.activeFactionIndex = (this.activeFactionIndex + step + count) % count;
            this.roleScrollController.reset();
            rebuildCards();
            playUiClick(1.06f, 0.18f);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_U) {
            CardEntry target = hoveredCard;
            if (target == null && focusedCardIndex >= 0 && focusedCardIndex < filteredCards.size()) {
                target = filteredCards.get(focusedCardIndex);
            }
            if (target != null && !target.isRandom()) {
                inspectedCard = target;
                showIntroOverlay = true;
                inspectScrollController.reset();
                playUiClick(1.02f, 0.20f);
                return true;
            }
        }
        if (this.layout != null && !filteredCards.isEmpty()) {
            int nextFocus = SleeperModalChrome.moveGridFocus(
                    focusedCardIndex, filteredCards.size(), this.layout.columns(), keyCode, false
            );
            if (nextFocus != Integer.MIN_VALUE && nextFocus >= 0) {
                focusedCardIndex = nextFocus;
                int row = focusedCardIndex / Math.max(1, this.layout.columns());
                float rowTop = row * this.layout.rowPitch();
                roleScrollController.ensureVisible(
                        rowTop,
                        rowTop + this.layout.cardH(),
                        this.layout.viewport().h(),
                        this.layout.maxRoleScrollY(filteredCards.size())
                );
                return true;
            }
            if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)
                    && focusedCardIndex >= 0 && focusedCardIndex < filteredCards.size()) {
                CardEntry focused = filteredCards.get(focusedCardIndex);
                if (canLocalPlayerSelectNow() && !focused.isTakenByOther()) {
                    dispatchRoleSelection(focused);
                    return true;
                }
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (!showIntroOverlay && this.searchBox != null && this.searchBox.isFocused()) {
            return this.searchBox.charTyped(codePoint, modifiers);
        }
        return super.charTyped(codePoint, modifiers);
    }

    private static void playUiClick(float pitch, float volume) {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, volume));
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
