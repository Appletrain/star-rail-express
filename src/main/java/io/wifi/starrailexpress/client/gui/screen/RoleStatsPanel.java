// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.replay.ReplayDisplayUtils;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.Spring1D;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.ScrollController;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.gui.screen.GeneralStatsPanel.StatMetricEntry;
import io.wifi.starrailexpress.client.gui.screen.gamemode.RoleDraftScreen;
import io.wifi.starrailexpress.client.gui.screen.gamemode.RoleDraftScreen.DraftFaction;
import io.wifi.starrailexpress.stats.PlayerStats;
import net.exmo.sre.record.client.VoyageLedgerArt;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 「乘员航行生涯统计台账 · 身份专精主从台账面板 (Role Mastery Two-Pane Ledger Panel)」
 *
 * <p>彻底替换旧版 {@code F___M_J___EditBox}、上下堆叠蓝紫硬框、拉伸心情贴图及 {@code 总胜率: %s} 未格式化缺陷：
 * 顶部配备吉洛施内凹拼音搜索槽（{@code +23px} 放大镜呼吸留白，支持中文、全拼、首字母与 ID）+
 * 五大阵营火漆筛选胶囊（{@link Spring1D} 第 0 帧瞬时对齐）；下方采用 {@link VoyageLedgerArt} 主从双栏比例，
 * 左侧陈列双边检票缺口角色专精存根列表（{@code >= 4px} 丝绒滚轮隔离槽 + {@code 6px} 边缘羽化），
 * 右侧内凹档案匣展示选中身份的专精胜率刻度条与六项生涯细项。</p>
 */
public class RoleStatsPanel extends AbstractWidget {

    public static final int SCROLLBAR_VELVET_CHANNEL_MIN_PX = 4;
    public static final int SELECTED_TITLE_IVORY = 0xFFFFF8E8;
    public static final int SELECTED_RIGHT_STUB_SAPPHIRE = 0xFF121E38;
    public static final int VELVET_FEATHER_HEIGHT_PX = 6;
    public static final int VELVET_FEATHER_CLEAR = 0x00070C16;
    public static final int VELVET_FEATHER_EDGE = 0xE8070C16;
    public static final float FACTION_TAB_OMEGA = 28.0f;
    public static final float FACTION_TAB_ZETA = 0.86f;

    public record RoleMasteryLayout(
            Rect searchWell,
            Rect searchEditBox,
            Rect searchClearHit,
            Rect countBadge,
            List<Rect> factionCapsules,
            Rect leftTray,
            Rect leftViewport,
            Rect leftScrollbarRail,
            Rect rightDossier,
            int rowHeight,
            int rowGap,
            boolean compact
    ) {
        public int rowPitch() {
            return rowHeight + rowGap;
        }

        public int listContentHeight(int count) {
            return count <= 0 ? 0 : (count * rowPitch() - rowGap);
        }

        public int maxListScrollY(int count) {
            return Math.max(0, listContentHeight(count) - leftViewport.h());
        }
    }

    public record RoleMasteryEntry(
            ResourceLocation roleId,
            @Nullable SRERole role,
            String displayName,
            DraftFaction faction,
            int liftedWaxColor,
            PlayerStats.RoleStats roleStats,
            double winRatePercent
    ) {
    }

    private PlayerStats stats;
    private @Nullable RoleMasteryLayout layout;
    private @Nullable EditBox searchBox;

    private final List<RoleMasteryEntry> allEntries = new ArrayList<>();
    private final List<RoleMasteryEntry> filteredEntries = new ArrayList<>();
    private final int[] factionCounts = new int[DraftFaction.values().length];

    private final ScrollController listScrollController = new ScrollController();
    private final Spring1D factionIndicatorX = new Spring1D(0.0f);
    private final Spring1D factionIndicatorW = new Spring1D(0.0f);
    private boolean factionSpringSnapPending = true;
    private long lastFrameMs = -1L;

    private String searchQuery = "";
    private int activeFactionIndex = 0;
    private int selectedIndex = 0;

    public RoleStatsPanel(int x, int y, int width, int height, PlayerStats stats) {
        super(x, y, width, height, Component.empty());
        this.stats = stats != null ? stats : new PlayerStats(java.util.UUID.nameUUIDFromBytes(new byte[]{0}));
        rebuildLayoutAndEntries();
    }

    public static RoleMasteryLayout solveRoleMasteryLayout(int panelX, int panelY, int panelW, int panelH) {
        boolean compact = panelH <= 175 || panelW <= 450;
        int gap = compact ? 3 : 5;

        int searchH = compact ? 16 : 18;
        int badgeW = compact ? 58 : 70;
        int searchW = Math.max(120, panelW - badgeW - 5);
        Rect searchWell = new Rect(panelX, panelY, searchW, searchH);
        int editInset = SleeperModalChrome.SEARCH_TEXT_LEFT_INSET;
        Rect searchEditBox = new Rect(
                searchWell.x() + editInset,
                searchWell.y() + (searchH - 8) / 2,
                Math.max(36, searchWell.w() - editInset - 18),
                10
        );
        Rect searchClearHit = new Rect(searchWell.right() - 16, searchWell.y() + (searchH - 14) / 2, 14, 14);
        Rect countBadge = new Rect(panelX + panelW - badgeW, panelY, badgeW, searchH);

        int capY = searchWell.bottom() + (compact ? 3 : 4);
        int capH = compact ? 14 : 16;
        int factionCount = DraftFaction.values().length;
        int capGap = compact ? 3 : 4;
        int eachCapW = (panelW - capGap * (factionCount - 1)) / factionCount;
        List<Rect> capsules = new ArrayList<>(factionCount);
        for (int i = 0; i < factionCount; i++) {
            int cx = panelX + i * (eachCapW + capGap);
            int cw = (i == factionCount - 1) ? (panelX + panelW - cx) : eachCapW;
            capsules.add(new Rect(cx, capY, cw, capH));
        }

        int bodyY = capY + capH + gap;
        int bodyH = Math.max(60, panelY + panelH - bodyY);
        int paneGap = compact ? 5 : 7;
        int leftW = Math.max(150, Math.round((panelW - paneGap) * 0.45f));
        int rightW = Math.max(150, panelW - paneGap - leftW);

        Rect leftTray = new Rect(panelX, bodyY, leftW, bodyH);
        Rect leftScrollbar = new Rect(leftTray.right() - 6, leftTray.y() + 5, 3, Math.max(16, leftTray.h() - 10));
        int vpLeftPad = compact ? 4 : 5;
        int vpRightEdge = leftScrollbar.x() - (SCROLLBAR_VELVET_CHANNEL_MIN_PX + 1);
        int vpPadV = compact ? 4 : 5;
        Rect leftViewport = new Rect(
                leftTray.x() + vpLeftPad,
                leftTray.y() + vpPadV,
                Math.max(100, vpRightEdge - (leftTray.x() + vpLeftPad)),
                Math.max(40, leftTray.h() - vpPadV * 2)
        );

        Rect rightDossier = new Rect(leftTray.right() + paneGap, bodyY, rightW, bodyH);
        int rowH = compact ? 24 : 28;
        int rowGap = compact ? 3 : 4;

        return new RoleMasteryLayout(
                searchWell,
                searchEditBox,
                searchClearHit,
                countBadge,
                List.copyOf(capsules),
                leftTray,
                leftViewport,
                leftScrollbar,
                rightDossier,
                rowH,
                rowGap,
                compact
        );
    }

    public static List<StatMetricEntry> buildRoleDetailMetrics(PlayerStats.RoleStats rs) {
        int played = rs.getTimesPlayed();
        int wins = rs.getWinsAsRole();
        int losses = Math.max(rs.getLossesAsRole(), Math.max(0, played - wins));
        int kills = rs.getKillsAsRole();
        int deaths = rs.getDeathsAsRole();
        int teamKills = rs.getTeamKillsAsRole();
        double kd = deaths <= 0 ? kills : ((double) kills / deaths);

        return List.of(
                new StatMetricEntry(
                        "screen.sre.player_stats.role_metric.played",
                        GeneralStatsPanel.resolveCleanLabel("screen.sre.player_stats.role_metric.played", "登场场次"),
                        String.valueOf(played),
                        VoyageLedgerArt.BRASS_HI
                ),
                new StatMetricEntry(
                        "screen.sre.player_stats.role_metric.wins",
                        GeneralStatsPanel.resolveCleanLabel("screen.sre.player_stats.role_metric.wins", "获胜场次"),
                        String.valueOf(wins),
                        VoyageLedgerArt.INK_INNOCENT
                ),
                new StatMetricEntry(
                        "screen.sre.player_stats.role_metric.losses",
                        GeneralStatsPanel.resolveCleanLabel("screen.sre.player_stats.role_metric.losses", "落败场次"),
                        String.valueOf(losses),
                        VoyageLedgerArt.TEXT_SILVER_BLUE
                ),
                new StatMetricEntry(
                        "screen.sre.player_stats.role_metric.kills",
                        GeneralStatsPanel.resolveCleanLabel("screen.sre.player_stats.role_metric.kills", "角色淘汰"),
                        String.valueOf(kills),
                        VoyageLedgerArt.INK_KILLER
                ),
                new StatMetricEntry(
                        "screen.sre.player_stats.role_metric.deaths",
                        GeneralStatsPanel.resolveCleanLabel("screen.sre.player_stats.role_metric.deaths", "角色阵亡"),
                        String.valueOf(deaths),
                        VoyageLedgerArt.TEXT_IVORY
                ),
                new StatMetricEntry(
                        teamKills > 0 ? "screen.sre.player_stats.role_metric.team_kills" : "screen.sre.player_stats.kpi.kd_ratio",
                        teamKills > 0
                                ? GeneralStatsPanel.resolveCleanLabel("screen.sre.player_stats.role_metric.team_kills", "误伤友军")
                                : GeneralStatsPanel.resolveCleanLabel("screen.sre.player_stats.kpi.kd_ratio", "综合 K/D"),
                        teamKills > 0 ? String.valueOf(teamKills) : String.format(Locale.ROOT, "%.2f", kd),
                        teamKills > 0 ? VoyageLedgerArt.INK_NEUTRAL : VoyageLedgerArt.BRASS
                )
        );
    }

    public void setBounds(Rect bounds) {
        this.setX(bounds.x());
        this.setY(bounds.y());
        this.setWidth(bounds.w());
        this.setHeight(bounds.h());
        this.layout = solveRoleMasteryLayout(bounds.x(), bounds.y(), bounds.w(), bounds.h());
        this.factionSpringSnapPending = true;
        syncSearchWidget();
    }

    public void setStats(PlayerStats updated) {
        if (updated != null) {
            this.stats = updated;
            rebuildEntries();
        }
    }

    private void rebuildLayoutAndEntries() {
        this.layout = solveRoleMasteryLayout(getX(), getY(), Math.max(240, getWidth()), Math.max(120, getHeight()));
        this.factionSpringSnapPending = true;
        syncSearchWidget();
        rebuildEntries();
    }

    private void syncSearchWidget() {
        RoleMasteryLayout rl = this.layout;
        if (rl == null) {
            return;
        }
        Minecraft mc = safeMinecraft();
        Font font = mc != null ? mc.font : null;
        if (font == null) {
            return;
        }
        if (this.searchBox == null) {
            this.searchBox = SleeperModalChrome.createSearchEditBox(
                    font,
                    rl.searchEditBox(),
                    Component.translatable("screen.sre.player_stats.search_hint")
            );
            this.searchBox.setValue(this.searchQuery);
            this.searchBox.setResponder(text -> {
                String trimmed = text == null ? "" : text.trim();
                if (!trimmed.equals(this.searchQuery)) {
                    this.searchQuery = trimmed;
                    this.listScrollController.reset();
                    applyFilter();
                }
            });
        } else {
            this.searchBox.setX(rl.searchEditBox().x());
            this.searchBox.setY(rl.searchEditBox().y());
            this.searchBox.setWidth(rl.searchEditBox().w());
            this.searchBox.setHeight(rl.searchEditBox().h());
        }
    }

    private void rebuildEntries() {
        allEntries.clear();
        Map<ResourceLocation, PlayerStats.RoleStats> map = this.stats.getRoleStats();
        for (Map.Entry<ResourceLocation, PlayerStats.RoleStats> e : map.entrySet()) {
            ResourceLocation id = e.getKey();
            PlayerStats.RoleStats rs = e.getValue();
            if (id == null || rs == null) {
                continue;
            }
            SRERole role = lookupRoleSafe(id);
            String name = resolveRoleDisplayName(role, id);
            DraftFaction faction = RoleDraftScreen.classifyDraftFaction(role, id.toString());
            int rawColor = role != null ? role.getColor() : faction.waxColor;
            int liftedColor = NocturnalUiMotion.liftRoleColorHsl(rawColor);
            double wr = GeneralStatsPanel.computeWinRatePercent(rs.getWinsAsRole(), rs.getTimesPlayed());
            allEntries.add(new RoleMasteryEntry(id, role, name, faction, liftedColor, rs, wr));
        }
        allEntries.sort(Comparator
                .comparingInt((RoleMasteryEntry e) -> e.roleStats().getTimesPlayed()).reversed()
                .thenComparing(Comparator.comparingInt((RoleMasteryEntry e) -> e.roleStats().getWinsAsRole()).reversed())
                .thenComparing(e -> e.roleId().toString()));
        applyFilter();
    }

    private void applyFilter() {
        filteredEntries.clear();
        for (int i = 0; i < factionCounts.length; i++) {
            factionCounts[i] = 0;
        }
        DraftFaction targetFaction = DraftFaction.byIndex(this.activeFactionIndex);
        for (RoleMasteryEntry entry : allEntries) {
            if (!RoleDraftScreen.matchesSearchQuery(this.searchQuery, entry.displayName(), entry.roleId().toString())) {
                continue;
            }
            factionCounts[DraftFaction.ALL.ordinal()]++;
            if (entry.faction() != DraftFaction.ALL) {
                factionCounts[entry.faction().ordinal()]++;
            }
            if (targetFaction == DraftFaction.ALL || entry.faction() == targetFaction) {
                filteredEntries.add(entry);
            }
        }
        if (filteredEntries.isEmpty()) {
            selectedIndex = -1;
        } else {
            selectedIndex = Mth.clamp(selectedIndex < 0 ? 0 : selectedIndex, 0, filteredEntries.size() - 1);
        }
    }

    // ==================== 1. 审计与测试桥接钩子 ====================

    public void setSearchQueryForAudit(@Nullable String query) {
        this.searchQuery = query == null ? "" : query.trim();
        if (this.searchBox != null) {
            this.searchBox.setValue(this.searchQuery);
        }
        this.listScrollController.reset();
        applyFilter();
    }

    public void setFactionFilterForAudit(int factionIndex) {
        this.activeFactionIndex = Mth.clamp(factionIndex, 0, DraftFaction.values().length - 1);
        this.factionSpringSnapPending = true;
        this.listScrollController.reset();
        applyFilter();
    }

    public void setSelectedRoleIndexForAudit(int index) {
        if (filteredEntries.isEmpty()) {
            this.selectedIndex = -1;
            return;
        }
        this.selectedIndex = Mth.clamp(index, 0, filteredEntries.size() - 1);
    }

    public List<RoleMasteryEntry> filteredEntriesView() {
        return List.copyOf(filteredEntries);
    }

    public int selectedRoleIndex() {
        return selectedIndex;
    }

    public @Nullable RoleMasteryLayout currentLayout() {
        return layout;
    }

    // ==================== 2. 绘制管线 ====================

    @Override
    public void renderWidget(GuiGraphics g, int mx, int my, float delta) {
        if (!isVisible()) {
            return;
        }
        if (this.layout == null) {
            this.layout = solveRoleMasteryLayout(getX(), getY(), getWidth(), getHeight());
        }
        syncSearchWidget();
        RoleMasteryLayout rl = this.layout;
        Font font = Minecraft.getInstance().font;

        long nowMs = Util.getMillis();
        float dtSec = lastFrameMs < 0L ? (1.0f / 60.0f) : Mth.clamp((nowMs - lastFrameMs) / 1000.0f, 0.0f, 0.05f);
        lastFrameMs = nowMs;
        boolean lowMotion = SleeperModalChrome.isLowMotion();

        int maxScroll = rl.maxListScrollY(filteredEntries.size());
        listScrollController.update(nowMs, maxScroll, lowMotion, 0.0f);

        List<Rect> caps = rl.factionCapsules();
        if (!caps.isEmpty()) {
            Rect target = caps.get(Mth.clamp(activeFactionIndex, 0, caps.size() - 1));
            if (factionSpringSnapPending || lowMotion) {
                factionIndicatorX.snap(target.x());
                factionIndicatorW.snap(target.w());
                factionSpringSnapPending = false;
            } else {
                factionIndicatorX.step(target.x(), dtSec, FACTION_TAB_OMEGA, FACTION_TAB_ZETA, false);
                factionIndicatorW.step(target.w(), dtSec, FACTION_TAB_OMEGA, FACTION_TAB_ZETA, false);
            }
        }

        drawSearchAndCountRow(g, font, rl, mx, my, delta);
        drawFactionCapsuleBar(g, font, rl, mx, my);
        drawLeftRoleMasteryList(g, font, rl, maxScroll, mx, my);
        drawRightRoleDossier(g, font, rl);
    }

    private void drawSearchAndCountRow(
            GuiGraphics g, Font font, RoleMasteryLayout rl, int mx, int my, float partialTick
    ) {
        boolean hasQuery = !this.searchQuery.isEmpty();
        boolean noMatch = hasQuery && this.filteredEntries.isEmpty();
        SleeperModalChrome.drawSearchWell(
                g, font, rl.searchWell(), rl.searchClearHit(), this.searchBox, noMatch, mx, my
        );
        if (this.searchBox != null && NocturnalUiMotion.currentUiAlpha() >= 0.08f) {
            this.searchBox.render(g, mx, my, partialTick);
        }

        Rect badge = rl.countBadge();
        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(badge.x(), badge.y(), badge.w(), badge.h(), 2.4f, 0xB80B1324, 0xCC070C17);
        geo.strokeChamferOctagonRing(badge.x(), badge.y(), badge.w(), badge.h(), 2.4f, 0.78f,
                0x668A6A35, 0x558A6A35, 0x4447371F);
        geo.end();

        String countStr = filteredEntries.size() + "/" + allEntries.size();
        int mw = NocturnalUiMotion.monospaceWidth(font, countStr);
        NocturnalUiMotion.drawMonospaceString(
                g, font, countStr,
                badge.x() + (badge.w() - mw) / 2,
                badge.y() + (badge.h() - 8) / 2,
                noMatch ? SleeperModalChrome.TEXT_DANGER_SOFT : VoyageLedgerArt.BRASS_HI,
                false
        );
    }

    private void drawFactionCapsuleBar(GuiGraphics g, Font font, RoleMasteryLayout rl, int mx, int my) {
        List<Rect> caps = rl.factionCapsules();
        DraftFaction[] factions = DraftFaction.values();
        int n = Math.min(factions.length, caps.size());
        if (n <= 0) {
            return;
        }

        VectorBatch geo = VectorBatch.begin(g);
        for (int i = 0; i < n; i++) {
            Rect r = caps.get(i);
            boolean active = i == activeFactionIndex;
            boolean hov = r.contains(mx, my);
            int top = active ? 0x90162442 : (hov ? 0xC0162442 : 0x8C0A1120);
            int bot = active ? 0xA40E182E : (hov ? 0xCC0E182E : 0x99060B15);
            int bdr = hov ? VoyageLedgerArt.BRASS : 0x4E8A6A35;
            geo.fillChamferGradientOctagon(r.x(), r.y(), r.w(), r.h(), 2.2f, top, bot);
            geo.strokeChamferOctagonRing(r.x(), r.y(), r.w(), r.h(), 2.2f, 0.75f, bdr, bdr, 0x3A47371F);
        }

        DraftFaction activeFaction = DraftFaction.byIndex(activeFactionIndex);
        int activeAccent = NocturnalUiMotion.liftColorHsl(activeFaction.waxColor, 0.56f, 0.50f, 0.88f);
        float indX = factionIndicatorX.pos();
        float indW = Math.max(18.0f, factionIndicatorW.pos());
        Rect ref = caps.get(0);
        geo.fillChamferGradientOctagon(indX, ref.y(), indW, ref.h(), 2.2f, 0xE8223762, 0xF214213E);
        geo.rect(indX + 3.0f, ref.y() + 0.85f, indX + indW - 3.0f, ref.y() + 1.55f, 0x44F4D894);
        geo.strokeChamferOctagonRing(
                indX, ref.y(), indW, ref.h(),
                2.2f, 1.0f,
                VoyageLedgerArt.BRASS_HI, activeAccent, VoyageLedgerArt.BRASS_DIM
        );
        geo.end();

        for (int i = 0; i < n; i++) {
            Rect r = caps.get(i);
            DraftFaction f = factions[i];
            boolean active = i == activeFactionIndex;
            boolean hov = r.contains(mx, my);
            int accent = NocturnalUiMotion.liftColorHsl(f.waxColor, 0.56f, 0.50f, 0.88f);
            String label = GeneralStatsPanel.resolveCleanLabel(f.translationKey, f.name());
            String full = label + " " + factionCounts[i];
            if (font.width(full) > r.w() - 12) {
                full = SleeperModalChrome.truncatePlain(font, label, Math.max(16, r.w() - 10));
            }
            int tw = font.width(full);
            int sx = r.x() + Math.max(3, (r.w() - (6 + tw)) / 2);
            TrainHudChrome.drawMicroDiamond(
                    g, sx + 2, r.y() + r.h() / 2,
                    NocturnalUiMotion.modulateArgb(active ? VoyageLedgerArt.BRASS_HI : accent)
            );
            int txtCol = active
                    ? VoyageLedgerArt.TEXT_CHAMPAGNE
                    : (hov ? VoyageLedgerArt.TEXT_IVORY : VoyageLedgerArt.TEXT_SILVER_BLUE);
            NocturnalUiMotion.drawSafeString(g, font, full, sx + 6, r.y() + (r.h() - 8) / 2, txtCol, false);
        }
    }

    private void drawLeftRoleMasteryList(
            GuiGraphics g, Font font, RoleMasteryLayout rl, int maxScroll, int mx, int my
    ) {
        SleeperModalChrome.drawRecessedTray(g, rl.leftTray());
        Rect vp = rl.leftViewport();
        float scrollY = listScrollController.offset();

        if (filteredEntries.isEmpty()) {
            String empty = GeneralStatsPanel.resolveCleanLabel(
                    "screen.sre.player_stats.empty_roles", "尚无匹配的身份航行记录"
            );
            String fit = SleeperModalChrome.truncatePlain(font, empty, vp.w() - 8);
            NocturnalUiMotion.drawSafeString(
                    g, font, fit,
                    vp.x() + (vp.w() - font.width(fit)) / 2,
                    vp.y() + (vp.h() - 8) / 2,
                    VoyageLedgerArt.TEXT_MUTED_BLUE, false
            );
            return;
        }

        SleeperModalChrome.enableModalScissor(g, vp.x(), vp.y(), vp.right(), vp.bottom());
        try {
            int pitch = rl.rowPitch();
            for (int i = 0; i < filteredEntries.size(); i++) {
                int ry = Math.round(vp.y() + i * pitch - scrollY);
                if (ry + rl.rowHeight() < vp.y() || ry > vp.bottom()) {
                    continue;
                }
                RoleMasteryEntry entry = filteredEntries.get(i);
                boolean selected = i == selectedIndex;
                boolean hovered = !selected
                        && mx >= vp.x() && mx < vp.right()
                        && my >= Math.max(vp.y(), ry) && my < Math.min(vp.bottom(), ry + rl.rowHeight());
                drawRoleMasteryStubRow(g, font, rl, entry, vp.x(), ry, vp.w(), rl.rowHeight(), selected, hovered);
            }
        } finally {
            g.disableScissor();
        }

        if (maxScroll > 0) {
            drawVelvetFeather(g, vp, scrollY, maxScroll);
            SleeperModalChrome.drawVerticalScrollChrome(
                    g, vp, rl.leftScrollbarRail(), scrollY, maxScroll,
                    rl.listContentHeight(filteredEntries.size()), mx, my
            );
        }
    }

    private void drawRoleMasteryStubRow(
            GuiGraphics g,
            Font font,
            RoleMasteryLayout rl,
            RoleMasteryEntry entry,
            int x,
            int y,
            int w,
            int h,
            boolean selected,
            boolean hovered
    ) {
        int accent = entry.liftedWaxColor();
        int topBg = selected ? 0xFF293E6E : (hovered ? 0xFF21335B : 0xFF15213D);
        int botBg = selected ? 0xFF182749 : (hovered ? 0xFF14203B : 0xFF0C1427);
        int bdrTop = selected ? VoyageLedgerArt.BRASS_HI : (hovered ? VoyageLedgerArt.BRASS : 0x808A6A35);
        int bdrBot = selected ? VoyageLedgerArt.BRASS : (hovered ? VoyageLedgerArt.BRASS_DIM : 0x5547371F);

        float c = 2.5f;
        float notchR = rl.compact() ? 2.3f : 2.6f;
        float bdrT = (selected || hovered) ? 1.0f : 0.82f;
        float midY = y + h * 0.5f;
        int stubW = rl.compact() ? 38 : 44;
        float seamX = x + w - stubW;

        VectorBatch geo = VectorBatch.begin(g);
        geo.fillTicketGradientDualNotch(x, y, w, h, c, notchR, topBg, botBg);
        float innerC = NocturnalUiMotion.innerChamfer(c, bdrT);
        geo.fillRightStubWithNotch(
                seamX, y + bdrT, stubW - bdrT, h - bdrT * 2.0f,
                innerC, x + w, midY, Math.max(0.4f, notchR - bdrT),
                selected ? SELECTED_RIGHT_STUB_SAPPHIRE : 0x38050811
        );
        geo.leftSpineSplitAroundNotch(
                x + bdrT, y + bdrT, 3.3f, h - bdrT * 2.0f,
                innerC, midY, notchR + 0.8f,
                accent, TrainHudChrome.lerpColor(accent, 0xFF000000, 0.28f)
        );
        for (float py = y + 3.2f; py < y + h - 3.2f; py += 3.4f) {
            geo.rect(seamX - 0.35f, py, seamX + 0.35f, Math.min(y + h - 2.8f, py + 1.6f),
                    selected ? 0xAAFFF0C2 : 0x4A8A6A35);
        }
        geo.halfRingRight(x, midY, Math.max(0.4f, notchR - bdrT), notchR, 8, bdrTop);
        geo.halfRingLeft(x + w, midY, Math.max(0.4f, notchR - bdrT), notchR, 8, bdrTop);
        geo.ticketOutlineDualNotch(x, y, w, h, c, notchR, bdrT, bdrTop, bdrTop, bdrBot);
        if (selected) {
            float lockInset = 1.8f;
            geo.ticketOutlineDualNotch(
                    x + lockInset, y + lockInset, w - lockInset * 2.0f, h - lockInset * 2.0f,
                    NocturnalUiMotion.innerChamfer(c, lockInset),
                    Math.max(0.4f, notchR - lockInset + 0.5f),
                    0.60f,
                    0xAAF4D894, 0x88D0A658, 0x778A6A35
            );
        }
        geo.diamond(x + 10.0f, midY, 2.0f, 2.0f, accent);
        geo.end();

        int textLeft = x + 16;
        int availNameW = Math.max(28, Math.round(seamX) - textLeft - 4);
        String fitName = SleeperModalChrome.truncatePlain(font, entry.displayName(), availNameW);
        int nameCol = selected
                ? SELECTED_TITLE_IVORY
                : (hovered ? VoyageLedgerArt.BRASS_HI : VoyageLedgerArt.TEXT_CHAMPAGNE);
        if (rl.compact()) {
            NocturnalUiMotion.drawSafeString(g, font, fitName, textLeft, y + (h - 8) / 2, nameCol, true);
        } else {
            NocturnalUiMotion.drawSafeString(g, font, fitName, textLeft, y + 4, nameCol, true);
            String gamesSub = entry.roleStats().getTimesPlayed() + " "
                    + GeneralStatsPanel.resolveCleanLabel("screen.sre.player_stats.unit_matches", "场");
            NocturnalUiMotion.drawSafeString(g, font, gamesSub, textLeft, y + h - 11, VoyageLedgerArt.TEXT_SILVER_BLUE, false);
        }

        String rateStr = GeneralStatsPanel.formatPercentOneDecimal(entry.winRatePercent());
        int rw = NocturnalUiMotion.monospaceWidth(font, rateStr);
        int rx = Math.round(seamX + (stubW - notchR - rw) * 0.5f);
        int rateCol = selected
                ? SELECTED_TITLE_IVORY
                : (entry.winRatePercent() >= 50.0 ? VoyageLedgerArt.INK_INNOCENT : VoyageLedgerArt.BRASS_HI);
        NocturnalUiMotion.drawMonospaceString(g, font, rateStr, rx, y + (h - 8) / 2, rateCol, selected);
    }

    private void drawRightRoleDossier(GuiGraphics g, Font font, RoleMasteryLayout rl) {
        Rect box = rl.rightDossier();
        SleeperModalChrome.drawRecessedTray(g, box);

        if (selectedIndex < 0 || selectedIndex >= filteredEntries.size()) {
            String hint = GeneralStatsPanel.resolveCleanLabel(
                    "screen.starrailexpress.player_stats.no_role_selected", "请选择左侧身份查阅专精档案"
            );
            String fit = SleeperModalChrome.truncatePlain(font, hint, box.w() - 16);
            NocturnalUiMotion.drawSafeString(
                    g, font, fit,
                    box.x() + (box.w() - font.width(fit)) / 2,
                    box.y() + (box.h() - 8) / 2,
                    VoyageLedgerArt.TEXT_MUTED_BLUE, false
            );
            return;
        }

        RoleMasteryEntry sel = filteredEntries.get(selectedIndex);
        int accent = sel.liftedWaxColor();
        int pad = rl.compact() ? 6 : 9;
        int ix = box.x() + pad;
        int iw = box.w() - pad * 2;
        int curY = box.y() + (rl.compact() ? 5 : 8);

        // 1) Dossier Role Crest Header & Faction Capsule
        String facLabel = "[" + GeneralStatsPanel.resolveCleanLabel(sel.faction().translationKey, sel.faction().name()) + "]";
        int facW = font.width(facLabel);
        String fitTitle = SleeperModalChrome.truncatePlain(font, sel.displayName(), Math.max(40, iw - facW - 18));

        VectorBatch headGeo = VectorBatch.begin(g);
        headGeo.disc(ix + 5.0f, curY + 4.0f, 4.2f, 10, 0xCC060A14);
        headGeo.ring(ix + 5.0f, curY + 4.0f, 3.2f, 4.2f, 10, accent);
        headGeo.diamond(ix + 5.0f, curY + 4.0f, 1.8f, 1.8f, VoyageLedgerArt.BRASS_HI);
        headGeo.rect(ix, curY + 11.5f, ix + iw, curY + 12.3f, TrainHudChrome.withFixedAlpha(accent, 0x88));
        headGeo.end();

        NocturnalUiMotion.drawSafeString(g, font, fitTitle, ix + 13, curY, SELECTED_TITLE_IVORY, true);
        NocturnalUiMotion.drawSafeString(g, font, facLabel, ix + iw - facW, curY, accent, false);
        curY += rl.compact() ? 15 : 18;

        // 2) Graduated Mastery Win-Rate Gauge Plaque
        int gaugeH = rl.compact() ? 22 : 28;
        Rect gaugeBox = new Rect(ix, curY, iw, gaugeH);
        float barX = gaugeBox.x() + 7.0f;
        float barW = Math.max(40.0f, gaugeBox.w() - 14.0f);
        float barY = gaugeBox.bottom() - (rl.compact() ? 6.5f : 8.0f);
        float barH = rl.compact() ? 3.8f : 4.8f;
        float ratio = (float) Mth.clamp(sel.winRatePercent() / 100.0, 0.0, 1.0);

        VectorBatch gaugeGeo = VectorBatch.begin(g);
        gaugeGeo.fillChamferGradientOctagon(gaugeBox.x(), gaugeBox.y(), gaugeBox.w(), gaugeBox.h(),
                2.4f, 0xE0111B31, 0xEC080E1B);
        gaugeGeo.strokeChamferOctagonRing(gaugeBox.x(), gaugeBox.y(), gaugeBox.w(), gaugeBox.h(),
                2.4f, 0.80f, 0x778A6A35, 0x558A6A35, 0x4047371F);
        gaugeGeo.rect(barX, barY, barX + barW, barY + barH, 0xB804070E);
        if (ratio > 0.004f) {
            gaugeGeo.rectH(barX, barY + 0.3f, barX + barW * ratio, barY + barH - 0.3f,
                    VoyageLedgerArt.BRASS, accent);
        }
        for (int t = 1; t <= 3; t++) {
            float tx = barX + barW * (t * 0.25f);
            gaugeGeo.rect(tx - 0.35f, barY, tx + 0.35f, barY + barH, 0x66050811);
        }
        gaugeGeo.end();

        String wrTitle = GeneralStatsPanel.resolveCleanLabel("screen.sre.player_stats.role_metric.win_rate", "专精胜率");
        String wrVal = GeneralStatsPanel.formatPercentOneDecimal(sel.winRatePercent());
        int wrValW = NocturnalUiMotion.monospaceWidth(font, wrVal);
        int wrTextY = gaugeBox.y() + (rl.compact() ? 3 : 5);
        NocturnalUiMotion.drawSafeString(g, font, wrTitle, gaugeBox.x() + 7, wrTextY, VoyageLedgerArt.TEXT_SILVER_BLUE, false);
        NocturnalUiMotion.drawMonospaceString(g, font, wrVal, gaugeBox.right() - 7 - wrValW, wrTextY, accent, true);
        curY += gaugeH + (rl.compact() ? 4 : 6);

        // 3) 2x3 Structured Career Metric Grid (Zero %s placeholders!)
        List<StatMetricEntry> metrics = buildRoleDetailMetrics(sel.roleStats());
        int remainH = Math.max(42, box.bottom() - pad - curY);
        int rowGap = rl.compact() ? 3 : 4;
        int colGap = rl.compact() ? 4 : 6;
        int cellH = Math.max(13, (remainH - rowGap * 2) / 3);
        int cellW = (iw - colGap) / 2;

        VectorBatch cellGeo = VectorBatch.begin(g);
        for (int i = 0; i < metrics.size(); i++) {
            int col = i % 2;
            int row = i / 2;
            int cx = col == 0 ? ix : (ix + cellW + colGap);
            int cw = col == 0 ? cellW : (ix + iw - cx);
            int cy = curY + row * (cellH + rowGap);
            cellGeo.fillChamferGradientOctagon(cx, cy, cw, cellH, 2.0f, 0xCC0E172B, 0xDC080E1B);
            cellGeo.strokeChamferOctagonRing(cx, cy, cw, cellH, 2.0f, 0.72f,
                    0x4E8A6A35, 0x3E8A6A35, 0x3447371F);
        }
        cellGeo.end();

        for (int i = 0; i < metrics.size(); i++) {
            StatMetricEntry m = metrics.get(i);
            int col = i % 2;
            int row = i / 2;
            int cx = col == 0 ? ix : (ix + cellW + colGap);
            int cw = col == 0 ? cellW : (ix + iw - cx);
            int cy = curY + row * (cellH + rowGap);
            int ty = cy + (cellH - 8) / 2;
            int vw = NocturnalUiMotion.monospaceWidth(font, m.valueText());
            String fitLbl = SleeperModalChrome.truncatePlain(font, m.labelText(), Math.max(20, cw - vw - 14));
            NocturnalUiMotion.drawSafeString(g, font, fitLbl, cx + 5, ty, VoyageLedgerArt.TEXT_SILVER_BLUE, false);
            NocturnalUiMotion.drawMonospaceString(g, font, m.valueText(), cx + cw - 5 - vw, ty, m.accentColor(), false);
        }
    }

    private static void drawVelvetFeather(GuiGraphics g, Rect vp, float scrollOffset, int maxScroll) {
        boolean fadeTop = scrollOffset > 0.5f;
        boolean fadeBot = scrollOffset < maxScroll - 0.05f;
        if (!fadeTop && !fadeBot) {
            return;
        }
        VectorBatch feather = VectorBatch.begin(g, 18.0f);
        if (fadeTop) {
            feather.rectV(vp.x() - 1.0f, vp.y(), vp.right() + 1.0f, vp.y() + VELVET_FEATHER_HEIGHT_PX,
                    VELVET_FEATHER_EDGE, VELVET_FEATHER_CLEAR);
        }
        if (fadeBot) {
            feather.rectV(vp.x() - 1.0f, vp.bottom() - VELVET_FEATHER_HEIGHT_PX, vp.right() + 1.0f, vp.bottom(),
                    VELVET_FEATHER_CLEAR, VELVET_FEATHER_EDGE);
        }
        feather.end();
    }

    // ==================== 3. 交互与辅助查询 ====================

    private static @Nullable Minecraft safeMinecraft() {
        try {
            return Minecraft.getInstance();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static @Nullable SRERole lookupRoleSafe(ResourceLocation id) {
        try {
            if (safeMinecraft() == null) {
                return null;
            }
            return TMMRoles.ROLES.get(id);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String resolveRoleDisplayName(@Nullable SRERole role, ResourceLocation id) {
        try {
            if (safeMinecraft() != null) {
                String replayName = TrainHudChrome.cleanPlainText(ReplayDisplayUtils.getRoleDisplayName(id.toString()));
                if (!replayName.isBlank() && !replayName.equals(id.toString())) {
                    return replayName;
                }
            }
        } catch (Throwable ignored) {
        }
        String key = "announcement.star.role." + id.getPath();
        try {
            Language lang = Language.getInstance();
            if (lang != null && lang.has(key)) {
                return lang.getOrDefault(key);
            }
        } catch (Throwable ignored) {
        }
        String pretty = id.getPath().replace('_', ' ');
        return pretty.isEmpty() ? id.toString() : (Character.toUpperCase(pretty.charAt(0)) + pretty.substring(1));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int b) {
        if (!isVisible() || this.layout == null) {
            return false;
        }
        RoleMasteryLayout rl = this.layout;

        if (b == 0 && !this.searchQuery.isEmpty() && rl.searchClearHit().contains(mx, my)) {
            setSearchQueryForAudit("");
            if (this.searchBox != null) {
                this.searchBox.setFocused(true);
            }
            playUiClick(1.10f, 0.18f);
            return true;
        }

        if (b == 0 && rl.searchWell().contains(mx, my) && this.searchBox != null) {
            this.searchBox.setFocused(true);
            return this.searchBox.mouseClicked(mx, my, b) || true;
        } else if (this.searchBox != null && !rl.searchWell().contains(mx, my)) {
            this.searchBox.setFocused(false);
        }

        if (b == 0) {
            List<Rect> caps = rl.factionCapsules();
            for (int i = 0; i < caps.size(); i++) {
                if (caps.get(i).contains(mx, my)) {
                    if (this.activeFactionIndex != i) {
                        this.activeFactionIndex = i;
                        this.listScrollController.reset();
                        applyFilter();
                        playUiClick(1.06f, 0.20f);
                    }
                    return true;
                }
            }
        }

        if (b == 0 && listScrollController.mouseClickedTrack(
                mx, my, rl.leftScrollbarRail(), false,
                rl.leftViewport().h(), rl.listContentHeight(filteredEntries.size()))) {
            return true;
        }

        if (b == 0 && rl.leftViewport().contains(mx, my) && !filteredEntries.isEmpty()) {
            float relY = (float) (my - rl.leftViewport().y()) + listScrollController.offset();
            int idx = (int) (relY / rl.rowPitch());
            if (idx >= 0 && idx < filteredEntries.size()) {
                int rowTop = idx * rl.rowPitch();
                if (relY - rowTop <= rl.rowHeight()) {
                    this.selectedIndex = idx;
                    playUiClick(1.04f, 0.22f);
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int b, double dx, double dy) {
        if (!isVisible() || this.layout == null || b != 0) {
            return false;
        }
        RoleMasteryLayout rl = this.layout;
        return listScrollController.mouseDraggedTrack(
                mx, my, rl.leftScrollbarRail(), false,
                rl.leftViewport().h(), rl.listContentHeight(filteredEntries.size())
        );
    }

    @Override
    public boolean mouseReleased(double mx, double my, int b) {
        listScrollController.mouseReleased();
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (!isVisible() || this.layout == null || filteredEntries.isEmpty()) {
            return false;
        }
        RoleMasteryLayout rl = this.layout;
        int maxScroll = rl.maxListScrollY(filteredEntries.size());
        return listScrollController.scrollBy(sy, rl.rowPitch() * 1.25f, maxScroll, Util.getMillis());
    }

    @Override
    public boolean keyPressed(int k, int s, int m) {
        if (!isVisible()) {
            return false;
        }
        if (this.searchBox != null && this.searchBox.isFocused()) {
            if (k == GLFW.GLFW_KEY_ESCAPE) {
                this.searchBox.setFocused(false);
                return true;
            }
            return this.searchBox.keyPressed(k, s, m);
        }
        if (k == GLFW.GLFW_KEY_UP && selectedIndex > 0) {
            selectedIndex--;
            ensureSelectedRowVisible();
            return true;
        }
        if (k == GLFW.GLFW_KEY_DOWN && selectedIndex + 1 < filteredEntries.size()) {
            selectedIndex++;
            ensureSelectedRowVisible();
            return true;
        }
        return false;
    }

    private void ensureSelectedRowVisible() {
        RoleMasteryLayout rl = this.layout;
        if (rl == null || selectedIndex < 0) {
            return;
        }
        float top = selectedIndex * rl.rowPitch();
        listScrollController.ensureVisible(
                top, top + rl.rowHeight(), rl.leftViewport().h(), rl.maxListScrollY(filteredEntries.size())
        );
    }

    @Override
    public boolean charTyped(char c, int m) {
        if (!isVisible()) {
            return false;
        }
        if (this.searchBox != null && this.searchBox.isFocused()) {
            return this.searchBox.charTyped(c, m);
        }
        return false;
    }

    public boolean isSearchFocused() {
        return this.searchBox != null && this.searchBox.isFocused();
    }

    public boolean isVisible() {
        return super.visible;
    }

    public void setVisible(boolean v) {
        super.visible = v;
    }

    @Override
    public boolean isMouseOver(double mx, double my) {
        return isVisible()
                && mx >= getX() && mx <= getX() + getWidth()
                && my >= getY() && my <= getY() + getHeight();
    }

    @Override
    public boolean isFocused() {
        return isSearchFocused();
    }

    @Override
    public void setFocused(boolean f) {
        if (this.searchBox != null) {
            this.searchBox.setFocused(f);
        }
    }

    @Override
    public NarrationPriority narrationPriority() {
        return NarrationPriority.NONE;
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput o) {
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
