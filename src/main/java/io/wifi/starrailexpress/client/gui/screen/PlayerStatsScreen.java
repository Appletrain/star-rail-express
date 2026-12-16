// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.Spring1D;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.SleeperButton;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.stats.ClientPlayerStatsCache;
import io.wifi.starrailexpress.client.util.ClientKeyEdgeGuard;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import io.wifi.starrailexpress.game.data.PlayerStatsData;
import io.wifi.starrailexpress.stats.PlayerStats;
import io.wifi.utils.client.betterrender.OptimizedTextRenderer;
import net.exmo.sre.nametag.NameTagInventoryComponent;
import net.exmo.sre.record.client.VoyageLedgerArt;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 「星夜快车 · 乘员航行生涯统计台账 (Star-Night Express · Voyage Career Statistics Ledger)」
 *
 * <p>100% 对齐 {@link VoyageLedgerArt} 与 {@link SleeperModalChrome} 午夜摩洛哥深蓝皮革及双层拉丝古铜视觉体系：
 * 配备乘员档案徽签横梁、{@link Spring1D} 滑动亮铜页签框（总览履历 / 身份专精，第 0 帧瞬时对齐）、
 * {@code 135ms} 优雅收起过渡与 {@code F6} 低动效瞬时模式，严格保证 {@code panel.bottom() <= screenH - 28}。</p>
 */
public class PlayerStatsScreen extends Screen {

    public static final @NotNull ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath("wathe", "textures/gui/game.png");

    public static final int GENERAL_STATS_VIEW = 0;
    public static final int ROLE_STATS_VIEW = 1;
    public static final float TAB_SPRING_OMEGA = 28.0f;
    public static final float TAB_SPRING_ZETA = 0.86f;

    public record StatsLedgerLayout(
            Rect panel,
            Rect header,
            Rect closeBtn,
            Rect identityPlaque,
            List<Rect> tabCapsules,
            Rect contentBounds,
            Rect footerBar,
            Rect closeActionBtn,
            boolean compact
    ) {
    }

    private static volatile @Nullable PlayerStats auditStatsOverride = null;

    private final UUID targetPlayerUuid;
    private PlayerStats stats;

    private @Nullable GeneralStatsPanel generalStatsPanel;
    private @Nullable RoleStatsPanel roleStatsPanel;
    private @Nullable StatsLedgerLayout layout;
    private @Nullable SleeperButton closeActionButton;

    private final ModalTransition modalTransition = new ModalTransition();
    private final Spring1D tabIndicatorX = new Spring1D(0.0f);
    private final Spring1D tabIndicatorW = new Spring1D(0.0f);

    private boolean transitionInitialized = false;
    private boolean tabSpringSnapPending = true;
    private long lastFrameMs = -1L;
    private int currentView = GENERAL_STATS_VIEW;

    public PlayerStatsScreen(UUID targetPlayerUuid) {
        this(targetPlayerUuid, resolveStatsForTarget(targetPlayerUuid));
    }

    public PlayerStatsScreen(UUID targetPlayerUuid, PlayerStats explicitStats) {
        super(Component.translatable("screen.sre.player_stats.ledger_title"));
        this.targetPlayerUuid = targetPlayerUuid != null
                ? targetPlayerUuid
                : UUID.nameUUIDFromBytes("audit_career".getBytes(StandardCharsets.UTF_8));
        this.stats = explicitStats != null ? explicitStats : new PlayerStats(this.targetPlayerUuid);
    }

    private static PlayerStats resolveStatsForTarget(@Nullable UUID uuid) {
        PlayerStats override = auditStatsOverride;
        if (override != null) {
            return override;
        }
        UUID safeId = uuid != null ? uuid : UUID.nameUUIDFromBytes("empty_career".getBytes(StandardCharsets.UTF_8));
        try {
            return ClientPlayerStatsCache.getOrEmpty(safeId);
        } catch (Throwable ignored) {
            return new PlayerStats(safeId);
        }
    }

    /**
     * Deterministic audit factory populated with realistic multi-faction voyage statistics and 12 role records.
     */
    public static PlayerStatsScreen createAuditSampleScreen() {
        UUID sampleId = UUID.nameUUIDFromBytes("audit_mike_ledger".getBytes(StandardCharsets.UTF_8));
        Minecraft mc = safeMinecraft();
        if (mc != null && mc.player != null) {
            sampleId = mc.player.getUUID();
        }
        return new PlayerStatsScreen(sampleId, buildSampleAuditStats(sampleId));
    }

    public static PlayerStats buildSampleAuditStats(UUID playerUuid) {
        UUID safeId = playerUuid != null
                ? playerUuid
                : UUID.nameUUIDFromBytes("audit_mike_ledger".getBytes(StandardCharsets.UTF_8));
        PlayerStatsData data = new PlayerStatsData();
        data.setUuid(safeId.toString());
        data.setTotalPlayTime((18L * 3600L + 36L * 60L) * 20L); // 18h 36m
        data.setTotalGamesPlayed(128);
        data.setTotalWins(80); // 62.5% overall win rate
        data.setTotalLosses(48);
        data.setTotalKills(64);
        data.setTotalDeaths(38);
        data.setTotalTeamKills(1);
        data.setTotalLoversWins(5);

        data.setTotalCivilianGames(54);
        data.setTotalCivilianWins(36);
        data.setTotalCivilianKills(4);
        data.setTotalCivilianDeaths(16);

        data.setTotalSheriffGames(28);
        data.setTotalSheriffWins(19);
        data.setTotalSheriffKills(21);
        data.setTotalSheriffDeaths(8);

        data.setTotalKillerGames(26);
        data.setTotalKillerWins(16);
        data.setTotalKillerKills(34);
        data.setTotalKillerDeaths(7);

        data.setTotalNeutralGames(20);
        data.setTotalNeutralWins(9);
        data.setTotalNeutralKills(5);
        data.setTotalNeutralDeaths(7);

        Map<String, PlayerStatsData.RoleStatsData> roles = new LinkedHashMap<>();
        putSampleRole(roles, "noellesroles:sheriff", 18, 12, 6, 15, 5, 0);
        putSampleRole(roles, "noellesroles:conductor", 16, 11, 5, 1, 4, 0);
        putSampleRole(roles, "starrailexpress:civilian", 15, 10, 5, 0, 5, 0);
        putSampleRole(roles, "starrailexpress:killer", 12, 8, 4, 17, 3, 0);
        putSampleRole(roles, "noellesroles:detective", 10, 7, 3, 6, 3, 1);
        putSampleRole(roles, "noellesroles:bartender", 12, 8, 4, 1, 4, 0);
        putSampleRole(roles, "noellesroles:doctor", 11, 7, 4, 2, 3, 0);
        putSampleRole(roles, "noellesroles:morphling", 8, 5, 3, 11, 2, 0);
        putSampleRole(roles, "noellesroles:phantom", 6, 3, 3, 6, 2, 0);
        putSampleRole(roles, "noellesroles:jester", 9, 4, 5, 0, 3, 0);
        putSampleRole(roles, "noellesroles:vulture", 6, 3, 3, 2, 2, 0);
        putSampleRole(roles, "noellesroles:executioner", 5, 2, 3, 3, 2, 0);
        data.setRoleStats(roles);

        PlayerStats built = new PlayerStats(safeId);
        built.replaceWith(data);
        return built;
    }

    private static void putSampleRole(
            Map<String, PlayerStatsData.RoleStatsData> map,
            String roleId,
            int played,
            int wins,
            int losses,
            int kills,
            int deaths,
            int teamKills
    ) {
        PlayerStatsData.RoleStatsData r = new PlayerStatsData.RoleStatsData();
        r.setTimesPlayed(played);
        r.setWinsAsRole(wins);
        r.setLossesAsRole(losses);
        r.setKillsAsRole(kills);
        r.setDeathsAsRole(deaths);
        r.setTeamKillsAsRole(teamKills);
        map.put(roleId, r);
    }

    public static void setAuditStatsOverride(@Nullable PlayerStats override) {
        auditStatsOverride = override;
    }

    public static void clearAuditStatsOverride() {
        auditStatsOverride = null;
    }

    // ==================== 1. 纯函数双分辨率台账外壳求解器 ====================

    public static StatsLedgerLayout solveStatsLedgerLayout(int screenW, int screenH) {
        boolean compact = screenH <= 295 || screenW <= 510;
        int safeTop = compact ? 6 : 12;
        int safeBottom = Math.max(safeTop + 185, screenH - 28);

        int maxPanelW = compact ? 460 : 556;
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

        int navY = panelY + headerH + (compact ? 3 : 4);
        int navH = compact ? 18 : 20;
        int tabW = compact ? 82 : 98;
        int tabGap = compact ? 4 : 6;
        int tabsTotalW = tabW * 2 + tabGap;

        Rect identityPlaque = new Rect(innerX, navY, Math.max(120, innerW - tabsTotalW - 6), navH);
        Rect tab0 = new Rect(innerX + innerW - tabsTotalW, navY, tabW, navH);
        Rect tab1 = new Rect(tab0.right() + tabGap, navY, tabW, navH);

        int footerH = compact ? 16 : 18;
        int bottomPad = compact ? 5 : 6;
        int footerY = panelY + panelH - bottomPad - footerH;

        int contentY = navY + navH + (compact ? 3 : 4);
        int contentH = Math.max(96, footerY - (compact ? 3 : 4) - contentY);
        Rect contentBounds = new Rect(innerX, contentY, innerW, contentH);

        int actionBtnW = compact ? 76 : 92;
        Rect footerBar = new Rect(innerX, footerY, Math.max(120, innerW - actionBtnW - 6), footerH);
        Rect closeActionBtn = new Rect(innerX + innerW - actionBtnW, footerY, actionBtnW, footerH);

        return new StatsLedgerLayout(
                panel,
                header,
                closeBtn,
                identityPlaque,
                List.of(tab0, tab1),
                contentBounds,
                footerBar,
                closeActionBtn,
                compact
        );
    }

    // ==================== 2. 确定性视觉审计控制接口 ====================

    public void setAuditTabIndex(int tabIndex) {
        int clamped = Mth.clamp(tabIndex, GENERAL_STATS_VIEW, ROLE_STATS_VIEW);
        this.tabSpringSnapPending = true;
        switchView(clamped);
    }

    public void setAuditSearchQuery(@Nullable String query) {
        ensureSubPanelsInitialized();
        if (this.roleStatsPanel != null) {
            this.roleStatsPanel.setSearchQueryForAudit(query);
        }
    }

    public void setAuditFactionFilter(int factionIndex) {
        ensureSubPanelsInitialized();
        if (this.roleStatsPanel != null) {
            this.roleStatsPanel.setFactionFilterForAudit(factionIndex);
        }
    }

    public void setAuditSelectedRoleIndex(int index) {
        ensureSubPanelsInitialized();
        if (this.roleStatsPanel != null) {
            this.roleStatsPanel.setSelectedRoleIndexForAudit(index);
        }
    }

    public void seekModalTransitionForAudit(float normalizedPhase) {
        seekModalTransitionForAudit(normalizedPhase, false);
    }

    public void seekModalTransitionForAudit(float normalizedPhase, boolean exiting) {
        SleeperModalChrome.registerActiveTransition(modalTransition);
        modalTransition.seekForAudit(normalizedPhase, exiting);
    }

    public ModalTransition modalTransition() {
        return modalTransition;
    }

    public RoleStatsPanel roleStatsPanelForTest() {
        ensureSubPanelsInitialized();
        return this.roleStatsPanel;
    }

    public GeneralStatsPanel generalStatsPanelForTest() {
        ensureSubPanelsInitialized();
        return this.generalStatsPanel;
    }

    private void ensureSubPanelsInitialized() {
        if (this.layout == null) {
            int w = this.width > 0 ? this.width : 640;
            int h = this.height > 0 ? this.height : 360;
            this.layout = solveStatsLedgerLayout(w, h);
        }
        Rect cb = this.layout.contentBounds();
        if (this.generalStatsPanel == null) {
            this.generalStatsPanel = new GeneralStatsPanel(
                    cb.x(), cb.y(), cb.w(), cb.h(), this.stats,
                    this.width > 0 ? this.width : 640,
                    this.height > 0 ? this.height : 360
            );
            this.generalStatsPanel.init();
        }
        if (this.roleStatsPanel == null) {
            this.roleStatsPanel = new RoleStatsPanel(cb.x(), cb.y(), cb.w(), cb.h(), this.stats);
        }
        switchView(this.currentView);
    }

    // ==================== 3. 生命周期与主绘制管线 ====================

    @Override
    protected void init() {
        super.init();
        try {
            OptimizedTextRenderer.INSTANCE.markTickDirty();
        } catch (Throwable ignored) {
        }

        if (!transitionInitialized) {
            modalTransition.open(SleeperModalChrome.isLowMotion());
            SleeperModalChrome.registerActiveTransition(modalTransition);
            transitionInitialized = true;
        }

        this.layout = solveStatsLedgerLayout(this.width, this.height);
        this.tabSpringSnapPending = true;
        Rect cb = this.layout.contentBounds();

        if (this.generalStatsPanel == null) {
            this.generalStatsPanel = new GeneralStatsPanel(
                    cb.x(), cb.y(), cb.w(), cb.h(), this.stats, this.width, this.height
            );
        } else {
            this.generalStatsPanel.setBounds(cb);
        }
        this.generalStatsPanel.init();

        if (this.roleStatsPanel == null) {
            this.roleStatsPanel = new RoleStatsPanel(cb.x(), cb.y(), cb.w(), cb.h(), this.stats);
        } else {
            this.roleStatsPanel.setBounds(cb);
        }

        this.closeActionButton = this.addWidget(new SleeperButton(
                this.layout.closeActionBtn().x(),
                this.layout.closeActionBtn().y(),
                this.layout.closeActionBtn().w(),
                this.layout.closeActionBtn().h(),
                Component.translatable("screen.sre.player_stats.close_ledger"),
                true,
                b -> requestGracefulClose()
        ));

        switchView(this.currentView);
    }

    private void switchView(int view) {
        this.currentView = Mth.clamp(view, GENERAL_STATS_VIEW, ROLE_STATS_VIEW);
        if (this.generalStatsPanel != null) {
            this.generalStatsPanel.setVisible(this.currentView == GENERAL_STATS_VIEW);
        }
        if (this.roleStatsPanel != null) {
            this.roleStatsPanel.setVisible(this.currentView == ROLE_STATS_VIEW);
            if (this.currentView != ROLE_STATS_VIEW) {
                this.roleStatsPanel.setFocused(false);
            }
        }
    }

    private void requestGracefulClose() {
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
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // Intentionally empty: zero 1.21 Gaussian double-blur
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long nowMs = Util.getMillis();
        float dtSec = lastFrameMs < 0L ? (1.0f / 60.0f) : Mth.clamp((nowMs - lastFrameMs) / 1000.0f, 0.0f, 0.05f);
        lastFrameMs = nowMs;

        boolean lowMotion = SleeperModalChrome.isLowMotion();
        modalTransition.update(nowMs, lowMotion);
        if (modalTransition.isCloseCompleted()) {
            return;
        }

        ensureSubPanelsInitialized();
        StatsLedgerLayout sl = this.layout;

        List<Rect> tabs = sl.tabCapsules();
        Rect targetTab = tabs.get(Mth.clamp(this.currentView, 0, tabs.size() - 1));
        if (tabSpringSnapPending || lowMotion || modalTransition.isAuditFrozen()) {
            tabIndicatorX.snap(targetTab.x());
            tabIndicatorW.snap(targetTab.w());
            tabSpringSnapPending = false;
        } else {
            tabIndicatorX.step(targetTab.x(), dtSec, TAB_SPRING_OMEGA, TAB_SPRING_ZETA, false);
            tabIndicatorW.step(targetTab.w(), dtSec, TAB_SPRING_OMEGA, TAB_SPRING_ZETA, false);
        }

        SleeperModalChrome.drawBackdrop(g, this.width, this.height, modalTransition);
        if (modalTransition.alpha() <= 0.004f) {
            return;
        }

        SleeperModalChrome.beginModalContent(g, modalTransition);
        try {
            SleeperModalChrome.drawModalFrame(
                    g,
                    this.font,
                    sl.panel(),
                    sl.closeBtn(),
                    this.title,
                    false,
                    mouseX,
                    mouseY
            );

            drawCrewIdentityAndTabRow(g, sl, mouseX, mouseY);

            if (this.currentView == GENERAL_STATS_VIEW && this.generalStatsPanel != null) {
                this.generalStatsPanel.render(g, mouseX, mouseY, delta);
            } else if (this.currentView == ROLE_STATS_VIEW && this.roleStatsPanel != null) {
                this.roleStatsPanel.render(g, mouseX, mouseY, delta);
            }

            drawFooterDock(g, sl, mouseX, mouseY, delta);
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }

    private void drawCrewIdentityAndTabRow(GuiGraphics g, StatsLedgerLayout sl, int mx, int my) {
        Rect idBox = sl.identityPlaque();
        List<Rect> tabs = sl.tabCapsules();

        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(idBox.x(), idBox.y(), idBox.w(), idBox.h(), 2.4f, 0xD00D162A, 0xE0080E1C);
        geo.strokeChamferOctagonRing(idBox.x(), idBox.y(), idBox.w(), idBox.h(), 2.4f, 0.80f,
                0x778A6A35, 0x558A6A35, 0x4047371F);

        int faceSize = sl.compact() ? 12 : 14;
        int faceX = idBox.x() + 4;
        int faceY = idBox.y() + (idBox.h() - faceSize) / 2;
        geo.fillChamferOctagon(faceX - 1.0f, faceY - 1.0f, faceSize + 2.0f, faceSize + 2.0f, 1.0f, 0xCC050811);
        geo.strokeChamferOctagonRing(faceX - 1.0f, faceY - 1.0f, faceSize + 2.0f, faceSize + 2.0f, 1.0f, 0.7f,
                VoyageLedgerArt.BRASS, VoyageLedgerArt.BRASS_DIM, VoyageLedgerArt.BRASS_DARK);

        for (int i = 0; i < tabs.size(); i++) {
            Rect t = tabs.get(i);
            boolean active = i == this.currentView;
            boolean hov = !modalTransition.isClosing() && t.contains(mx, my);
            int top = active ? 0x90162442 : (hov ? 0xC4162442 : 0x8C0A1120);
            int bot = active ? 0xA40E182E : (hov ? 0xD00E182E : 0x99060B15);
            int bdr = hov ? VoyageLedgerArt.BRASS : 0x558A6A35;
            geo.fillChamferGradientOctagon(t.x(), t.y(), t.w(), t.h(), 2.4f, top, bot);
            geo.strokeChamferOctagonRing(t.x(), t.y(), t.w(), t.h(), 2.4f, 0.78f, bdr, bdr, 0x3A47371F);
        }

        // Spring1D sliding active brass tab capsule
        float indX = tabIndicatorX.pos();
        float indW = Math.max(24.0f, tabIndicatorW.pos());
        Rect ref = tabs.get(0);
        geo.fillChamferGradientOctagon(indX, ref.y(), indW, ref.h(), 2.4f, 0xEC243A68, 0xF4152342);
        geo.rect(indX + 3.5f, ref.y() + 0.9f, indX + indW - 3.5f, ref.y() + 1.65f, 0x4CF4D894);
        geo.strokeChamferOctagonRing(
                indX, ref.y(), indW, ref.h(), 2.4f, 1.05f,
                VoyageLedgerArt.BRASS_HI, VoyageLedgerArt.BRASS, VoyageLedgerArt.BRASS_DIM
        );
        geo.end();

        // Crisp 1.0f integer-pixel player face & crew name
        ResourceLocation skin = resolveTargetSkin();
        float uiAlpha = NocturnalUiMotion.currentUiAlpha();
        if (skin != null && uiAlpha > 0.02f) {
            g.flush();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, uiAlpha);
            try {
                PlayerFaceRenderer.draw(g, skin, faceX, faceY, faceSize);
                g.flush();
            } finally {
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                RenderSystem.disableBlend();
            }
        } else if (uiAlpha > 0.02f) {
            g.fill(faceX, faceY, faceX + faceSize, faceY + faceSize, NocturnalUiMotion.modulateArgb(0xFF283652));
        }

        String crewName = resolveCrewDisplayName();
        String nameTag = resolveCrewNameTag();
        String combined = nameTag.isEmpty() ? crewName : (crewName + " · " + nameTag);
        String fitCrew = SleeperModalChrome.truncatePlain(this.font, combined, Math.max(40, idBox.w() - faceSize - 16));
        NocturnalUiMotion.drawSafeString(
                g, this.font, fitCrew,
                faceX + faceSize + 6, idBox.y() + (idBox.h() - 8) / 2,
                VoyageLedgerArt.TEXT_CHAMPAGNE, true
        );

        String[] tabKeys = {
                "screen.sre.player_stats.tab.overview",
                "screen.sre.player_stats.tab.roles"
        };
        String[] tabFallbacks = {"总览履历", "身份专精"};
        for (int i = 0; i < tabs.size(); i++) {
            Rect t = tabs.get(i);
            boolean active = i == this.currentView;
            boolean hov = !modalTransition.isClosing() && t.contains(mx, my);
            String label = GeneralStatsPanel.resolveCleanLabel(tabKeys[i], tabFallbacks[i]);
            String fit = SleeperModalChrome.truncatePlain(this.font, label, t.w() - 14);
            int tw = this.font.width(fit);
            int sx = t.x() + Math.max(4, (t.w() - (6 + tw)) / 2);
            TrainHudChrome.drawMicroDiamond(
                    g, sx + 2, t.y() + t.h() / 2,
                    NocturnalUiMotion.modulateArgb(active ? VoyageLedgerArt.BRASS_HI : VoyageLedgerArt.BRASS_DIM)
            );
            int col = active
                    ? RoleStatsPanel.SELECTED_TITLE_IVORY
                    : (hov ? VoyageLedgerArt.TEXT_IVORY : VoyageLedgerArt.TEXT_SILVER_BLUE);
            NocturnalUiMotion.drawSafeString(g, this.font, fit, sx + 6, t.y() + (t.h() - 8) / 2, col, active);
        }
    }

    private void drawFooterDock(GuiGraphics g, StatsLedgerLayout sl, int mx, int my, float delta) {
        Component hintComp = Component.translatable(
                this.currentView == ROLE_STATS_VIEW
                        ? "screen.sre.player_stats.footer_roles"
                        : "screen.sre.player_stats.footer_overview"
        );
        SleeperModalChrome.drawFooterPreviewBar(g, this.font, sl.footerBar(), null, null, hintComp);
        if (this.closeActionButton != null && NocturnalUiMotion.currentUiAlpha() >= 0.08f) {
            this.closeActionButton.render(g, mx, my, delta);
        }
    }

    private @Nullable ResourceLocation resolveTargetSkin() {
        try {
            PlayerInfo info = ClientSkinCache.getCachedPlayerInfo(this.targetPlayerUuid);
            if (info != null && info.getSkin().texture() != null) {
                return info.getSkin().texture();
            }
            Minecraft mc = safeMinecraft();
            if (mc != null && mc.player != null) {
                PlayerInfo selfInfo = ClientSkinCache.getCachedPlayerInfo(mc.player.getUUID());
                if (selfInfo != null && selfInfo.getSkin().texture() != null) {
                    return selfInfo.getSkin().texture();
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private String resolveCrewDisplayName() {
        try {
            PlayerInfo info = ClientSkinCache.getCachedPlayerInfo(this.targetPlayerUuid);
            if (info != null && info.getProfile() != null && info.getProfile().getName() != null) {
                return info.getProfile().getName();
            }
            Minecraft mc = safeMinecraft();
            if (mc != null && mc.player != null) {
                return mc.player.getName().getString();
            }
        } catch (Throwable ignored) {
        }
        return "Mike";
    }

    private String resolveCrewNameTag() {
        try {
            Minecraft mc = safeMinecraft();
            if (mc != null && mc.player != null && mc.player.getUUID().equals(this.targetPlayerUuid)) {
                String tag = NameTagInventoryComponent.KEY.get(mc.player).CurrentNameTag;
                if (tag != null && !tag.isBlank()) {
                    return TrainHudChrome.cleanPlainText(Component.translatable(tag));
                }
            }
        } catch (Throwable ignored) {
        }
        return GeneralStatsPanel.resolveCleanLabel("screen.sre.player_stats.default_badge", "星夜乘员航行档案");
    }

    // ==================== 4. 鼠标与键盘事件派发 ====================

    public void playDownSound(SoundManager soundManager) {
        soundManager.play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (modalTransition.isClosing()) {
            return true;
        }
        StatsLedgerLayout sl = this.layout;
        if (sl != null && button == 0) {
            if (sl.closeBtn().contains(mx, my)) {
                requestGracefulClose();
                return true;
            }
            List<Rect> tabs = sl.tabCapsules();
            for (int i = 0; i < tabs.size(); i++) {
                if (tabs.get(i).contains(mx, my)) {
                    if (this.currentView != i) {
                        switchView(i);
                        playUiClick(1.06f, 0.22f);
                    }
                    return true;
                }
            }
        }
        if (this.closeActionButton != null && this.closeActionButton.mouseClicked(mx, my, button)) {
            return true;
        }
        if (this.currentView == GENERAL_STATS_VIEW && this.generalStatsPanel != null
                && this.generalStatsPanel.mouseClicked(mx, my, button)) {
            return true;
        }
        if (this.currentView == ROLE_STATS_VIEW && this.roleStatsPanel != null
                && this.roleStatsPanel.mouseClicked(mx, my, button)) {
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (this.generalStatsPanel != null) {
            this.generalStatsPanel.mouseReleased(mx, my, button);
        }
        if (this.roleStatsPanel != null) {
            this.roleStatsPanel.mouseReleased(mx, my, button);
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (this.currentView == GENERAL_STATS_VIEW && this.generalStatsPanel != null
                && this.generalStatsPanel.mouseScrolled(mx, my, sx, sy)) {
            return true;
        }
        if (this.currentView == ROLE_STATS_VIEW && this.roleStatsPanel != null
                && this.roleStatsPanel.mouseScrolled(mx, my, sx, sy)) {
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int b, double dx, double dy) {
        if (this.currentView == GENERAL_STATS_VIEW && this.generalStatsPanel != null
                && this.generalStatsPanel.mouseDragged(mx, my, b, dx, dy)) {
            return true;
        }
        if (this.currentView == ROLE_STATS_VIEW && this.roleStatsPanel != null
                && this.roleStatsPanel.mouseDragged(mx, my, b, dx, dy)) {
            return true;
        }
        return super.mouseDragged(mx, my, b, dx, dy);
    }

    @Override
    public boolean charTyped(char c, int m) {
        if (this.currentView == ROLE_STATS_VIEW && this.roleStatsPanel != null
                && this.roleStatsPanel.charTyped(c, m)) {
            return true;
        }
        return super.charTyped(c, m);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (SleeperModalChrome.handleGlobalHotkeys(keyCode)) {
            return true;
        }
        if (this.currentView == ROLE_STATS_VIEW && this.roleStatsPanel != null) {
            if (this.roleStatsPanel.isSearchFocused()) {
                return this.roleStatsPanel.keyPressed(keyCode, scanCode, modifiers);
            }
            if (this.roleStatsPanel.keyPressed(keyCode, scanCode, modifiers)) {
                return true;
            }
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            requestGracefulClose();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_TAB) {
            switchView(this.currentView == GENERAL_STATS_VIEW ? ROLE_STATS_VIEW : GENERAL_STATS_VIEW);
            playUiClick(1.06f, 0.20f);
            return true;
        }
        try {
            if (SREClient.statsKeybind != null && SREClient.statsKeybind.matches(keyCode, scanCode)) {
                if (!ClientKeyEdgeGuard.isRepeatEvent()) {
                    SREClient.suppressStatsKeyUntilRelease();
                    requestGracefulClose();
                }
                return true;
            }
            Minecraft mc = safeMinecraft();
            if (mc != null && mc.options != null && mc.options.keyInventory.matches(keyCode, scanCode)) {
                requestGracefulClose();
                return true;
            }
        } catch (Throwable ignored) {
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void tick() {
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    public int getCurrentView() {
        return currentView;
    }

    public UUID getTargetPlayerUuid() {
        return targetPlayerUuid;
    }

    private static @Nullable Minecraft safeMinecraft() {
        try {
            return Minecraft.getInstance();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void playUiClick(float pitch, float volume) {
        try {
            Minecraft mc = safeMinecraft();
            if (mc != null) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, volume));
            }
        } catch (Throwable ignored) {
        }
    }
}
