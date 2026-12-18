// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.record.client;

import io.wifi.starrailexpress.api.replay.ReplayDisplayUtils;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import net.exmo.sre.record.MatchRecord;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Star-Night Express · Voyage Ledger & Incident Logbook ({@code MatchRecordsScreen}).
 *
 * <p>Cohesive procedural 2D Art Deco archive screen sharing material DNA with
 * {@link SleeperModalChrome} while providing a dedicated two-column master-detail layout
 * for historical voyage indexing and structured single-match case review.</p>
 */
public class MatchRecordsScreen extends Screen {
    public interface Factory {
        MatchRecordsScreen open(Screen parent);
        MatchRecordsScreen openRecord(MatchRecord record);
    }
    private static Factory factory = new Factory() {
        public MatchRecordsScreen open(Screen parent) { return new MatchRecordsScreen(parent); }
        public MatchRecordsScreen openRecord(MatchRecord record) { return new MatchRecordsScreen(record); }
    };
    public static void installFactory(Factory value) { factory = java.util.Objects.requireNonNull(value); }
    public static MatchRecordsScreen open(Screen parent) { return factory.open(parent); }
    public static MatchRecordsScreen openRecord(MatchRecord record) { return factory.openRecord(record); }

    private static final String STORE_BUY = "STORE_BUY";
    public static final int PAGE_SIZE = 16;

    private static final int MAX_SHELL_WIDTH = 700;
    private static final int PANEL_PAD = 6;
    private static final int CARD_SPACING = 4;
    private static final int SCROLL_RAIL_W = 3;
    private static final int SCROLL_GUTTER_W = 6;

    private static final int[] FACTION_ORDER = { 1, 5, 2, 3, 4, 0 };

    // ==================== Public Cross-Mod Extension Types ====================

    public record LedgerMetricChip(String label, String value, int accentColor) {
    }

    public record LedgerSummaryRow(
            Component playerLabel,
            String totalGainText,
            String finalBalanceText,
            List<LedgerMetricChip> chips,
            @Nullable Component fullTooltip,
            @Nullable Component rawFallback
    ) {
    }

    public record ShellGeometry(
            boolean compact,
            int shellX,
            int shellY,
            int shellW,
            int shellH,
            int headerH,
            int dockH,
            int verdictH,
            int stubCardH,
            int bannerSlotX,
            int bannerSlotY,
            int bannerSlotW,
            int panelY,
            int panelH,
            int leftX,
            int leftW,
            int rightX,
            int rightW
    ) {
    }

    private enum GuideAction {
        NONE,
        REFRESH,
        RETRY_SELECTED
    }

    // ==================== Guarded Fields (Binary & Mixin Contract) ====================

    private final Screen parent;
    protected String selectedMatchId;
    protected int selectedIndex = -1;
    protected MatchRecord selectedRecord;
    private final List<FormattedCharSequence> detailLines = new ArrayList<>();

    private int usableWidth, leftW, rightW;
    private int panelX, panelY, panelH, leftX, rightX;

    protected int listScrollOffset;
    private int maxListScroll;
    private boolean draggingListScroll;

    protected int detailScrollOffset;
    private int maxDetailScroll;
    private boolean draggingDetailScroll;

    // ==================== Shell & Extension State ====================

    private long openedAtMs;
    private boolean compactLayout;
    private int shellX, shellY, shellW, shellH;
    private int headerH = 26;
    private int dockH = 28;
    private int verdictH = 40;
    private int stubCardH = 44;

    private int topBannerSlotHeight = 0;
    private int verdictRightReservedWidth = 0;
    private int actionDockReservedWidth = 0;
    private boolean detailToggleHintInstalled = false;
    private boolean recordUnavailableState = false;

    private boolean detailExpandedMode = false;
    private @Nullable String excludedTimelineEventType = null;
    private List<LedgerMetricChip> aggregateKpis = Collections.emptyList();
    private List<LedgerSummaryRow> playerSummaryRows = Collections.emptyList();

    private final SleeperModalChrome.ScrollController listScroll = new SleeperModalChrome.ScrollController();
    private final SleeperModalChrome.ScrollController detailScroll = new SleeperModalChrome.ScrollController();
    private int lastSyncedListOffset = 0;
    private int lastSyncedDetailOffset = 0;

    private final List<DossierBlock> dossierBlocks = new ArrayList<>();
    private int dossierTotalHeight = 0;
    private int timelineFirstNodeRelY = -1;
    private int timelineLastNodeRelY = -1;

    private SleeperModalChrome.Rect refreshBtnRect = new SleeperModalChrome.Rect(0, 0, 16, 16);
    private SleeperModalChrome.Rect closeBtnRect = new SleeperModalChrome.Rect(0, 0, 16, 16);
    private SleeperModalChrome.Rect guideActionBtnRect = new SleeperModalChrome.Rect(0, 0, 0, 0);
    private GuideAction guideAction = GuideAction.NONE;

    public MatchRecordsScreen() {
        this((Screen) null);
    }

    public MatchRecordsScreen(Screen parent) {
        super(Component.translatable("screen.sre.records.list.title"));
        this.parent = parent;
    }

    public MatchRecordsScreen(MatchRecord initial) {
        this((Screen) null);
        if (initial != null) {
            this.selectedRecord = initial;
            this.selectedMatchId = initial.matchId;
        }
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(parent);
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Explicitly suppress Minecraft 1.21 native full-screen Gaussian blur & resource-pack tint.
    }

    @Override
    protected void init() {
        super.init();
        if (openedAtMs == 0L) {
            openedAtMs = Util.getMillis();
        }
        recomputeGeometry();
        ensurePage(0);
        onWindowUpdated();
        rebuildDetailLines();
    }

    public static ShellGeometry computeShellGeometry(int screenW, int screenH, int topBannerSlotHeight) {
        boolean compact = screenW < 540 || screenH < 300;
        int headerH = compact ? 24 : 26;
        int dockH = compact ? 26 : 28;
        int verdictH = compact ? 38 : 40;
        int stubCardH = compact ? 42 : 44;

        // Strictly clear top LobbyPlayersRenderer lines (y=10..18, y=25..33) & bottom hotbar/stamina (h-27..h)
        int topSafe = screenH < 300 ? 37 : 38;
        int bottomSafe = screenH < 300 ? 29 : 32;

        float widthRatio = compact ? 0.95f : 0.90f;
        int minShellW = Math.min(320, Math.max(240, screenW - 12));
        int shellW = Mth.clamp(Math.round(screenW * widthRatio), minShellW, Math.min(MAX_SHELL_WIDTH, screenW - 12));
        int shellX = (screenW - shellW) / 2;
        int shellY = topSafe;
        int shellH = Math.max(164, screenH - shellY - bottomSafe);

        int padX = compact ? 6 : 8;
        int colGap = compact ? 5 : 6;
        int bodyPadY = compact ? 4 : 5;

        int bannerSlotX = shellX + 4;
        int bannerSlotY = shellY + headerH + 3;
        int bannerSlotW = Math.max(120, shellW - 8);

        int clampedBanner = Math.max(0, Math.min(36, topBannerSlotHeight));
        int panelY = clampedBanner > 0
                ? (bannerSlotY + clampedBanner + bodyPadY - 1)
                : (shellY + headerH + bodyPadY);
        int dockTop = shellY + shellH - dockH;
        int panelH = Math.max(76, dockTop - panelY - bodyPadY);

        int innerW = Math.max(180, shellW - padX * 2 - colGap);
        float leftRatio = compact ? 0.315f : 0.335f;
        int leftW = Math.round(innerW * leftRatio);
        int rightW = innerW - leftW;
        int leftX = shellX + padX;
        int rightX = leftX + leftW + colGap;

        return new ShellGeometry(
                compact, shellX, shellY, shellW, shellH,
                headerH, dockH, verdictH, stubCardH,
                bannerSlotX, bannerSlotY, bannerSlotW,
                panelY, panelH, leftX, leftW, rightX, rightW
        );
    }

    private void recomputeGeometry() {
        ShellGeometry geo = computeShellGeometry(this.width, this.height, this.topBannerSlotHeight);
        compactLayout = geo.compact();
        headerH = geo.headerH();
        dockH = geo.dockH();
        verdictH = geo.verdictH();
        stubCardH = geo.stubCardH();

        shellW = geo.shellW();
        usableWidth = shellW;
        shellX = geo.shellX();
        panelX = shellX;
        shellY = geo.shellY();
        shellH = geo.shellH();

        int btnSize = compactLayout ? 15 : 16;
        int btnY = shellY + (headerH - btnSize) / 2;
        closeBtnRect = new SleeperModalChrome.Rect(shellX + shellW - 7 - btnSize, btnY, btnSize, btnSize);
        refreshBtnRect = new SleeperModalChrome.Rect(closeBtnRect.x() - 4 - btnSize, btnY, btnSize, btnSize);

        panelY = geo.panelY();
        panelH = geo.panelH();
        leftW = geo.leftW();
        rightW = geo.rightW();
        leftX = geo.leftX();
        rightX = geo.rightX();

        recomputeListScroll();
    }

    // ==================== Cross-Mod Slot & Extension API ====================

    public int getShellX() { return shellX; }
    public int getShellY() { return shellY; }
    public int getShellW() { return shellW; }
    public int getShellH() { return shellH; }
    public boolean isCompactLayout() { return compactLayout; }

    public int getTopBannerSlotX() { return shellX + 4; }
    public int getTopBannerSlotY() { return shellY + headerH + 3; }
    public int getTopBannerSlotW() { return Math.max(120, shellW - 8); }
    public int getTopBannerSlotHeight() { return topBannerSlotHeight; }

    public void setTopBannerSlotHeight(int height) {
        int clamped = Math.max(0, Math.min(36, height));
        if (this.topBannerSlotHeight != clamped) {
            this.topBannerSlotHeight = clamped;
            int prevContentH = detailContentH();
            recomputeGeometry();
            if (detailContentH() != prevContentH) {
                rebuildDetailLines();
            }
        }
    }

    public int getVerdictPlaqueX() { return rightX; }
    public int getVerdictPlaqueY() { return panelY; }
    public int getVerdictPlaqueW() { return rightW; }
    public int getVerdictPlaqueH() { return verdictH; }

    public void setVerdictRightReservedWidth(int width) {
        this.verdictRightReservedWidth = Math.max(0, width);
    }

    public int getActionDockX() { return shellX + (compactLayout ? 8 : 10); }
    public int getActionDockY() { return shellY + shellH - dockH; }
    public int getActionDockW() { return Math.max(120, shellW - (compactLayout ? 16 : 20)); }
    public int getActionDockH() { return dockH; }

    public void setActionDockReservedWidth(int width) {
        this.actionDockReservedWidth = Math.max(0, width);
    }

    public void setDetailToggleHintInstalled(boolean installed) {
        this.detailToggleHintInstalled = installed;
    }

    public void setRecordUnavailableState(boolean unavailable) {
        this.recordUnavailableState = unavailable;
    }

    public void configureDetailExtension(
            boolean expandedMode,
            @Nullable String excludedEventType,
            @Nullable List<LedgerMetricChip> aggregateKpis,
            @Nullable List<LedgerSummaryRow> playerSummaryRows
    ) {
        this.detailExpandedMode = expandedMode;
        this.excludedTimelineEventType = excludedEventType;
        this.aggregateKpis = aggregateKpis != null ? List.copyOf(aggregateKpis) : Collections.emptyList();
        this.playerSummaryRows = playerSummaryRows != null ? List.copyOf(playerSummaryRows) : Collections.emptyList();
    }

    public void triggerRefresh() {
        ClientMatchRecordCache.resetWindows();
        selectedMatchId = null;
        selectedRecord = null;
        selectedIndex = -1;
        recordUnavailableState = false;
        setListScrollImmediate(0);
        setDetailScrollImmediate(0);
        rebuildDetailLines();
        ensurePage(0);
    }

    public void retrySelectedRecord() {
        if (selectedMatchId != null) {
            recordUnavailableState = false;
            setDetailScrollImmediate(0);
            loadSelected(selectedMatchId);
        }
    }

    public void resetDetailScroll() {
        setDetailScrollImmediate(0);
    }

    public void setShowcaseImmediateScroll(int listOffset, int detailOffset) {
        setListScrollImmediate(listOffset);
        setDetailScrollImmediate(detailOffset);
    }

    private void setListScrollImmediate(int next) {
        int clamped = Mth.clamp(next, 0, Math.max(0, maxListScroll));
        listScrollOffset = clamped;
        lastSyncedListOffset = clamped;
        listScroll.reset();
        listScroll.setTarget(clamped, Math.max(0, maxListScroll));
        listScroll.update(Util.getMillis(), Math.max(0, maxListScroll), true, 0.0f);
    }

    private void setDetailScrollImmediate(int next) {
        int clamped = Mth.clamp(next, 0, Math.max(0, maxDetailScroll));
        detailScrollOffset = clamped;
        lastSyncedDetailOffset = clamped;
        detailScroll.reset();
        detailScroll.setTarget(clamped, Math.max(0, maxDetailScroll));
        detailScroll.update(Util.getMillis(), Math.max(0, maxDetailScroll), true, 0.0f);
    }

    private void syncExternalScrollMutations() {
        if (listScrollOffset != lastSyncedListOffset) {
            int target = Mth.clamp(listScrollOffset, 0, Math.max(0, maxListScroll));
            listScroll.setTarget(target, Math.max(0, maxListScroll));
            if (target == 0 || SleeperModalChrome.isLowMotion()) {
                listScroll.update(Util.getMillis(), Math.max(0, maxListScroll), true, 0.0f);
            }
            lastSyncedListOffset = Math.round(listScroll.offset());
            listScrollOffset = lastSyncedListOffset;
        }
        if (detailScrollOffset != lastSyncedDetailOffset) {
            int target = Mth.clamp(detailScrollOffset, 0, Math.max(0, maxDetailScroll));
            detailScroll.setTarget(target, Math.max(0, maxDetailScroll));
            if (target == 0 || SleeperModalChrome.isLowMotion()) {
                detailScroll.update(Util.getMillis(), Math.max(0, maxDetailScroll), true, 0.0f);
            }
            lastSyncedDetailOffset = Math.round(detailScroll.offset());
            detailScrollOffset = lastSyncedDetailOffset;
        }
    }

    // ==================== Data & Pagination ====================

    private int total() {
        return ClientMatchRecordCache.getTotal();
    }

    private MatchRecord.Summary at(int index) {
        return ClientMatchRecordCache.getAt(index);
    }

    private void ensurePage(int index) {
        if (index < 0) {
            return;
        }
        int page = index / PAGE_SIZE;
        if (ClientMatchRecordCache.markPageRequested(page)) {
            MatchRecordClientNetwork.requestWindow(page * PAGE_SIZE, PAGE_SIZE);
        }
    }

    public void onWindowUpdated() {
        recomputeListScroll();
        if (selectedMatchId == null && selectedIndex >= 0 && selectedIndex < total()) {
            MatchRecord.Summary pending = at(selectedIndex);
            if (pending != null && pending.matchId != null) {
                selectIndex(selectedIndex);
                return;
            }
        }
        if (selectedMatchId == null && selectedIndex < 0 && total() > 0) {
            selectIndex(0);
        } else if (selectedRecord == null && selectedIndex >= 0) {
            MatchRecord.Summary summary = at(selectedIndex);
            if (summary != null && summary.matchId != null && summary.matchId.equals(selectedMatchId)) {
                loadSelected(summary.matchId);
            }
        }
    }

    public void showRecord(MatchRecord record) {
        if (record == null) {
            return;
        }
        if (selectedMatchId == null || selectedMatchId.equals(record.matchId)) {
            selectedMatchId = record.matchId;
            selectedRecord = record;
            recordUnavailableState = false;
            setDetailScrollImmediate(0);
            rebuildDetailLines();
        }
    }

    protected void selectIndex(int index) {
        if (index < 0 || index >= total()) {
            return;
        }
        selectedIndex = index;
        recordUnavailableState = false;
        ensurePage(index);
        MatchRecord.Summary summary = at(index);
        setDetailScrollImmediate(0);
        if (summary != null && summary.matchId != null) {
            selectedMatchId = summary.matchId;
            loadSelected(summary.matchId);
        } else {
            selectedMatchId = null;
            selectedRecord = null;
            rebuildDetailLines();
        }
        recomputeListScroll();
        int pitch = stubCardH + CARD_SPACING;
        float itemTop = index * pitch;
        float itemBot = itemTop + stubCardH;
        listScroll.ensureVisible(itemTop, itemBot, listAreaH(), maxListScroll);
        if (SleeperModalChrome.isLowMotion()) {
            listScroll.update(Util.getMillis(), maxListScroll, true, 0.0f);
        }
        lastSyncedListOffset = Math.round(listScroll.offset());
        listScrollOffset = lastSyncedListOffset;
    }

    private void loadSelected(String matchId) {
        MatchRecord cached = ClientMatchRecordCache.getRecord(matchId);
        if (cached != null) {
            selectedRecord = cached;
        } else {
            selectedRecord = null;
            MatchRecordClientNetwork.requestReplay(matchId);
        }
        rebuildDetailLines();
    }

    private int listAreaH() {
        return Math.max(24, panelH - PANEL_PAD * 2);
    }

    private int detailContentH() {
        return Math.max(24, panelH - verdictH - PANEL_PAD * 2 - 2);
    }

    private int listContentHeight() {
        int count = total();
        if (count <= 0) {
            return 0;
        }
        return count * (stubCardH + CARD_SPACING) - CARD_SPACING;
    }

    private void recomputeListScroll() {
        maxListScroll = Math.max(0, listContentHeight() - listAreaH());
        listScroll.clampToMax(maxListScroll);
        lastSyncedListOffset = Math.round(listScroll.offset());
        listScrollOffset = Mth.clamp(lastSyncedListOffset, 0, maxListScroll);
    }

    // ==================== Structured Dossier Builder ====================

    private sealed interface DossierBlock {
        int y();
        int height();
    }

    private record FactionHeaderBlock(int y, int height, Component label, int memberCount, int accentColor)
            implements DossierBlock {
    }

    private record CrewRowBlock(
            int y,
            int height,
            MatchRecord.MatchPlayer first,
            @Nullable MatchRecord.MatchPlayer second,
            int columns,
            int factionAccent
    ) implements DossierBlock {
    }

    private record SectionTitleBlock(int y, int height, Component title, @Nullable Component rightNote, int accentColor)
            implements DossierBlock {
    }

    private record KpiGridBlock(int y, int height, List<LedgerMetricChip> kpis, int columns)
            implements DossierBlock {
    }

    private record ChipPlacement(LedgerMetricChip chip, int relX, int relY, int width) {
    }

    private record EconomyPlayerBlock(
            int y,
            int height,
            LedgerSummaryRow row,
            List<ChipPlacement> chipPlacements,
            List<FormattedCharSequence> fallbackLines
    ) implements DossierBlock {
    }

    private record TimelineEventBlock(
            int y,
            int height,
            int nodeCenterRelY,
            String clockText,
            int nodeColor,
            boolean diamondNode,
            List<FormattedCharSequence> lines
    ) implements DossierBlock {
    }

    private record EmptyTimelineBlock(int y, int height, Component message) implements DossierBlock {
    }

    protected void rebuildDetailLines() {
        syncExternalScrollMutations();
        detailLines.clear();
        dossierBlocks.clear();
        dossierTotalHeight = 0;
        timelineFirstNodeRelY = -1;
        timelineLastNodeRelY = -1;

        if (font == null || selectedMatchId == null || selectedRecord == null) {
            maxDetailScroll = 0;
            setDetailScrollImmediate(0);
            return;
        }

        // First build at full inner width, then re-layout with 6px scrollbar gutter if content overflows viewport!
        int fullInnerW = Math.max(80, rightW - PANEL_PAD * 2);
        buildDossierLayout(fullInnerW);
        if (dossierTotalHeight > detailContentH()) {
            dossierBlocks.clear();
            timelineFirstNodeRelY = -1;
            timelineLastNodeRelY = -1;
            buildDossierLayout(Math.max(80, fullInnerW - SCROLL_GUTTER_W));
        }

        maxDetailScroll = Math.max(0, dossierTotalHeight - detailContentH());
        detailScroll.clampToMax(maxDetailScroll);
        lastSyncedDetailOffset = Math.round(detailScroll.offset());
        detailScrollOffset = Mth.clamp(lastSyncedDetailOffset, 0, maxDetailScroll);
    }

    private void buildDossierLayout(int contentW) {
        int cursorY = 2;
        int crewColumns = (compactLayout || contentW < 305) ? 1 : 2;

        // 1. Section One: Crew Manifest Grid grouped by FACTION_ORDER
        if (selectedRecord.players != null && !selectedRecord.players.isEmpty()) {
            for (int faction : FACTION_ORDER) {
                List<MatchRecord.MatchPlayer> members = new ArrayList<>();
                for (MatchRecord.MatchPlayer p : selectedRecord.players) {
                    if (p != null && factionBucket(p.faction) == faction) {
                        members.add(p);
                    }
                }
                if (members.isEmpty()) {
                    continue;
                }
                int accent = VoyageLedgerArt.factionInkColor(faction);
                Component facTitle = Component.translatable(factionKey(faction));
                dossierBlocks.add(new FactionHeaderBlock(cursorY, 15, facTitle, members.size(), accent));
                cursorY += 17;

                for (int i = 0; i < members.size(); i += crewColumns) {
                    MatchRecord.MatchPlayer first = members.get(i);
                    MatchRecord.MatchPlayer second = (crewColumns == 2 && i + 1 < members.size())
                            ? members.get(i + 1)
                            : null;
                    boolean hasRoleTransition = hasOldRole(first) || hasOldRole(second);
                    int rowH = hasRoleTransition ? 31 : 20;
                    dossierBlocks.add(new CrewRowBlock(cursorY, rowH, first, second, crewColumns, accent));
                    cursorY += rowH + 4;
                }
                cursorY += 4;
            }
        }

        // 2. Optional Detail-Mode Section: Economy & Task Settlement Summary Band
        if (detailExpandedMode && (!aggregateKpis.isEmpty() || !playerSummaryRows.isEmpty())) {
            cursorY += 2;
            Component econHeader = Component.translatableWithFallback(
                    "screen.sre.records.detail.economy_band", "经济与任务结案摘要");
            Component econSub = playerSummaryRows.isEmpty()
                    ? null
                    : Component.translatableWithFallback(
                            "screen.sre.records.detail.economy_players", "%s 名乘员明细", playerSummaryRows.size());
            dossierBlocks.add(new SectionTitleBlock(cursorY, 16, econHeader, econSub, VoyageLedgerArt.INK_NEUTRAL));
            cursorY += 19;

            if (!aggregateKpis.isEmpty()) {
                int kpiCols = (contentW >= 300 && aggregateKpis.size() >= 4) ? 4 : 2;
                int kpiRows = (aggregateKpis.size() + kpiCols - 1) / kpiCols;
                int kpiH = kpiRows * 26 + (kpiRows - 1) * 4;
                dossierBlocks.add(new KpiGridBlock(cursorY, kpiH, aggregateKpis, kpiCols));
                cursorY += kpiH + 6;
            }

            for (LedgerSummaryRow row : playerSummaryRows) {
                EconomyPlayerBlock block = layoutEconomyPlayerBlock(cursorY, contentW, row);
                dossierBlocks.add(block);
                cursorY += block.height() + 4;
            }
            cursorY += 5;
        }

        // 3. Section Two: Chronological Event Rail
        List<MatchRecord.MatchEvent> visibleEvents = new ArrayList<>();
        int foldedCount = 0;
        if (selectedRecord.events != null) {
            for (MatchRecord.MatchEvent ev : selectedRecord.events) {
                if (ev == null) {
                    continue;
                }
                if (excludedTimelineEventType != null && excludedTimelineEventType.equals(ev.type)) {
                    continue;
                }
                boolean hiddenOrStore = ev.hidden || STORE_BUY.equals(ev.type);
                if (!detailExpandedMode && hiddenOrStore) {
                    foldedCount++;
                    continue;
                }
                visibleEvents.add(ev);
            }
        }

        Component timelineTitle = Component.translatableWithFallback(
                "screen.sre.records.detail.timeline_rail", "航程时间轴");
        Component timelineNote;
        if (detailExpandedMode) {
            timelineNote = Component.translatableWithFallback(
                    "screen.sre.records.detail.timeline_note_full", "全量 %s 条 · 按 D 精简", visibleEvents.size());
        } else if (foldedCount > 0 && detailToggleHintInstalled) {
            timelineNote = compactLayout
                    ? Component.translatableWithFallback(
                            "screen.sre.records.detail.timeline_note_folded_short",
                            "%1$s 条 · 已折 %2$s 条 [D]", visibleEvents.size(), foldedCount)
                    : Component.translatableWithFallback(
                            "screen.sre.records.detail.timeline_note_folded",
                            "关键 %1$s 条 · 已折叠 %2$s 条购买/经济 [按 D 展开]", visibleEvents.size(), foldedCount);
        } else {
            timelineNote = Component.translatableWithFallback(
                    "screen.sre.records.detail.timeline_note_count", "共 %s 条记录", visibleEvents.size());
        }
        dossierBlocks.add(new SectionTitleBlock(cursorY, 16, timelineTitle, timelineNote, VoyageLedgerArt.BRASS));
        cursorY += 19;

        if (visibleEvents.isEmpty()) {
            Component emptyMsg = foldedCount > 0 && detailToggleHintInstalled
                    ? Component.translatableWithFallback(
                            "screen.sre.records.detail.no_key_events", "无公开关键事件 · 按 D 展开 %s 条详细流水", foldedCount)
                    : Component.translatable("screen.sre.records.detail.no_events");
            dossierBlocks.add(new EmptyTimelineBlock(cursorY, 22, emptyMsg));
            cursorY += 24;
        } else {
            int eventTextW = Math.max(54, contentW - 58);
            int linePitch = font.lineHeight + 3;
            for (MatchRecord.MatchEvent ev : visibleEvents) {
                Component parsed = formatTimelineEventBody(ev);
                MutableComponent restyled = VoyageLedgerArt.vintageRestyle(parsed, VoyageLedgerArt.TEXT_IVORY);
                List<FormattedCharSequence> wrapped = font.split(restyled, eventTextW);
                if (wrapped.isEmpty()) {
                    wrapped = List.of(FormattedCharSequence.EMPTY);
                }
                int textBlockH = Math.max(15, wrapped.size() * linePitch + 2);
                int nodeCenterY = cursorY + 7;
                if (timelineFirstNodeRelY < 0) {
                    timelineFirstNodeRelY = nodeCenterY;
                }
                timelineLastNodeRelY = nodeCenterY;

                VoyageLedgerArt.EventNodeVisual vis = VoyageLedgerArt.classifyEventNode(ev.type, ev.hidden);
                String clock = RecordClientUtil.formatFixedClock(ev.relativeTimestamp);
                dossierBlocks.add(new TimelineEventBlock(
                        cursorY, textBlockH, nodeCenterY, clock, vis.color(), vis.diamond(), wrapped));
                cursorY += textBlockH + 4;
            }
        }

        dossierTotalHeight = cursorY + 4;
    }

    private EconomyPlayerBlock layoutEconomyPlayerBlock(int y, int contentW, LedgerSummaryRow row) {
        int innerW = Math.max(60, contentW - 12);
        if ((row.chips() == null || row.chips().isEmpty()) && row.rawFallback() != null) {
            MutableComponent restyled = VoyageLedgerArt.vintageRestyle(row.rawFallback(), VoyageLedgerArt.TEXT_SILVER_BLUE);
            List<FormattedCharSequence> lines = font.split(restyled, innerW);
            int h = 8 + lines.size() * (font.lineHeight + 2);
            return new EconomyPlayerBlock(y, h, row, Collections.emptyList(), lines);
        }

        List<ChipPlacement> placements = new ArrayList<>();
        int chipX = 6;
        int chipY = 18;
        int chipH = 12;
        int chipGapX = 4;
        int chipGapY = 3;
        int maxRight = contentW - 6;

        if (row.chips() != null) {
            for (LedgerMetricChip chip : row.chips()) {
                String combined = chip.label() + " " + chip.value();
                int cw = Math.min(innerW, font.width(combined) + 8);
                if (chipX > 6 && chipX + cw > maxRight) {
                    chipX = 6;
                    chipY += chipH + chipGapY;
                }
                placements.add(new ChipPlacement(chip, chipX, chipY, cw));
                chipX += cw + chipGapX;
            }
        }

        int totalH = placements.isEmpty() ? 18 : (chipY + chipH + 4);
        return new EconomyPlayerBlock(y, totalH, row, placements, Collections.emptyList());
    }

    private static Component formatTimelineEventBody(MatchRecord.MatchEvent event) {
        if (event.textJson != null && !event.textJson.isBlank()) {
            Component parsed = RecordClientUtil.parseComponent(event.textJson);
            if (parsed != null && !parsed.getString().isBlank()) {
                return parsed;
            }
        }
        if (STORE_BUY.equals(event.type)) {
            String actor = (event.actorName != null && !event.actorName.isBlank()) ? event.actorName : "?";
            return Component.translatableWithFallback(
                    "habitrain_lottery.records.event.store_buy_legacy",
                    "%1$s 在商店购买了物品",
                    Component.literal(actor)
            );
        }
        String fallbackType = (event.type != null && !event.type.isBlank()) ? event.type : "EVENT";
        if (event.actorName != null && !event.actorName.isBlank()) {
            return Component.literal(event.actorName + " · " + fallbackType);
        }
        return Component.literal("[" + fallbackType + "]");
    }

    private static boolean hasOldRole(@Nullable MatchRecord.MatchPlayer player) {
        return player != null && player.oldRoleId != null && !player.oldRoleId.isBlank()
                && !player.oldRoleId.equals(player.roleId);
    }

    private static int factionBucket(int faction) {
        return (faction >= 1 && faction <= 5) ? faction : 0;
    }

    private static String factionKey(int faction) {
        return switch (faction) {
            case 1 -> "display.type.role.innocent";
            case 2 -> "display.type.role.neutral";
            case 3 -> "display.type.role.neutral_for_killer";
            case 4 -> "display.type.role.killer";
            case 5 -> "display.type.role.vigilante";
            default -> "screen.sre.records.faction.unknown";
        };
    }

    // ==================== Rendering Pipeline ====================

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long now = Util.getMillis();
        syncExternalScrollMutations();
        recomputeListScroll();

        boolean lowMotion = SleeperModalChrome.isLowMotion();
        listScroll.update(now, maxListScroll, lowMotion, 0.0f);
        detailScroll.update(now, maxDetailScroll, lowMotion, 0.0f);
        lastSyncedListOffset = Math.round(listScroll.offset());
        listScrollOffset = lastSyncedListOffset;
        lastSyncedDetailOffset = Math.round(detailScroll.offset());
        detailScrollOffset = lastSyncedDetailOffset;

        // 1) Pure black ~35% neutral dim backdrop (zero Gaussian blur)
        VoyageLedgerArt.drawNeutralBackdrop(g, this.width, this.height, openedAtMs);

        // 2) Main Star-Night Express Voyage Ledger shell + header + integrated dock
        VoyageLedgerArt.drawLedgerShell(g, shellX, shellY, shellW, shellH, headerH, dockH);

        // 3) Render renderable widgets if any exist (kept clean)
        super.render(g, mouseX, mouseY, partialTick);

        List<Component> deferredTooltip = new ArrayList<>(4);

        // 4) Top Nameplate Header (Total badge + Rail title + Refresh [R] & Close [x])
        renderHeaderNameplate(g, mouseX, mouseY, deferredTooltip);

        // 5) Left Column: Historical Voyage Index Rail
        renderLeftVoyageIndex(g, mouseX, mouseY, now, deferredTooltip);

        // 6) Right Column: Single-Match Case Dossier
        renderRightCaseDossier(g, mouseX, mouseY, deferredTooltip);

        // 7) Bottom Integrated Action Dock (Left crisp shortcut hint)
        renderBottomDockHint(g);

        if (!deferredTooltip.isEmpty()) {
            g.renderTooltip(font, deferredTooltip, Optional.empty(), mouseX, mouseY);
        }
    }

    private void renderHeaderNameplate(GuiGraphics g, int mouseX, int mouseY, List<Component> tooltipOut) {
        int total = total();
        String badgeText = Component.translatableWithFallback(
                "screen.sre.records.total_voyages", "共 %s 班次", total).getString();
        int badgeH = compactLayout ? 14 : 15;
        int badgeW = font.width(badgeText) + 16;
        int badgeX = shellX + 8;
        int badgeY = shellY + (headerH - badgeH) / 2;

        VoyageLedgerArt.drawChamferedPill(g, badgeX, badgeY, badgeW, badgeH, 2.2f,
                0xDA101B36, 0xE8080F1F, 0x8C8A6A35);
        VoyageLedgerArt.Batch geo = VoyageLedgerArt.Batch.begin(g);
        geo.rect(badgeX + 2.5f, badgeY + 0.8f, badgeX + badgeW - 2.5f, badgeY + 1.5f, 0x26F4D894);
        geo.diamond(badgeX + 6.0f, badgeY + badgeH * 0.5f, 1.9f, 1.9f, VoyageLedgerArt.BRASS_HI);
        geo.end();
        drawTwoToneCountBadgeText(g, badgeText, badgeX + 11, badgeY + (badgeH - 8) / 2);

        // Right micro-buttons: Refresh (R) and Close (x)
        boolean refreshHov = refreshBtnRect.contains(mouseX, mouseY);
        boolean closeHov = closeBtnRect.contains(mouseX, mouseY);
        VoyageLedgerArt.drawChamferedButton(g, font, refreshBtnRect.x(), refreshBtnRect.y(),
                refreshBtnRect.w(), refreshBtnRect.h(), "R",
                VoyageLedgerArt.ButtonStyle.ICON, true, refreshHov);
        String closeGlyph = parent != null ? "\u21A9" : "\u00D7";
        VoyageLedgerArt.drawChamferedButton(g, font, closeBtnRect.x(), closeBtnRect.y(),
                closeBtnRect.w(), closeBtnRect.h(), closeGlyph,
                VoyageLedgerArt.ButtonStyle.ICON, true, closeHov);

        if (refreshHov) {
            tooltipOut.add(Component.translatableWithFallback(
                    "screen.sre.records.refresh_tip", "刷新行车日志档案 [快捷键 R]"));
        } else if (closeHov) {
            tooltipOut.add(Component.translatableWithFallback(
                    "screen.sre.records.close_tip", "关闭行车日志簿 [Esc]"));
        }

        // Centered vintage rail nameplate title, safely bounded between left badge and right buttons
        int leftLimit = badgeX + badgeW + 8;
        int rightLimit = refreshBtnRect.x() - 8;
        int availCenterW = Math.max(40, rightLimit - leftLimit);

        String fullTitle = Component.translatableWithFallback(
                "screen.sre.records.ledger_header", "--+||◆ 乘务行车日志 · MATCH LEDGER ◆||+--").getString();
        String midTitle = Component.translatableWithFallback(
                "screen.sre.records.ledger_header_short", "◆ 乘务行车日志 · MATCH LEDGER ◆").getString();
        String chosenTitle;
        if (font.width(fullTitle) <= availCenterW) {
            chosenTitle = fullTitle;
        } else if (font.width(midTitle) <= availCenterW) {
            chosenTitle = midTitle;
        } else {
            chosenTitle = VoyageLedgerArt.truncate(font, VoyageLedgerArt.cleanSingleLine(this.title), availCenterW);
        }

        int titleW = font.width(chosenTitle);
        int idealTitleX = shellX + (shellW - titleW) / 2;
        int clampedTitleX = Mth.clamp(idealTitleX, leftLimit, Math.max(leftLimit, rightLimit - titleW));
        VoyageLedgerArt.drawHeaderRailWings(
                g, badgeX + badgeW, clampedTitleX, clampedTitleX + titleW, refreshBtnRect.x(),
                shellY + headerH * 0.5f);
        g.drawString(font, chosenTitle, clampedTitleX, shellY + (headerH - 8) / 2,
                VoyageLedgerArt.TEXT_CHAMPAGNE, true);
    }

    private void drawTwoToneCountBadgeText(GuiGraphics g, String text, int x, int y) {
        int cursorX = x;
        int i = 0;
        int len = text.length();
        while (i < len) {
            boolean digitRun = Character.isDigit(text.charAt(i));
            int j = i + 1;
            while (j < len && Character.isDigit(text.charAt(j)) == digitRun) {
                j++;
            }
            String part = text.substring(i, j);
            int col = digitRun ? VoyageLedgerArt.TEXT_CHAMPAGNE : VoyageLedgerArt.TEXT_SILVER_BLUE;
            g.drawString(font, part, cursorX, y, col, false);
            cursorX += font.width(part);
            i = j;
        }
    }

    private void renderLeftVoyageIndex(
            GuiGraphics g,
            int mouseX,
            int mouseY,
            long nowMs,
            List<Component> tooltipOut
    ) {
        VoyageLedgerArt.drawRecessedWell(g, leftX, panelY, leftW, panelH, false);

        int areaX = leftX + PANEL_PAD;
        int areaY = panelY + PANEL_PAD;
        int areaH = listAreaH();
        int total = total();

        // When total == 0: hide scrollbar track completely and draw vintage empty postmark
        if (total <= 0) {
            int cx = leftX + leftW / 2;
            int cy = areaY + areaH / 2;
            VoyageLedgerArt.drawEmptyPostmark(g, cx, cy - 14);
            String line1 = Component.translatableWithFallback(
                    "screen.sre.records.empty_title", "尚无行车日志").getString();
            String line2 = Component.translatableWithFallback(
                    "screen.sre.records.empty_sub", "完成对局后自动归档").getString();
            String s1 = VoyageLedgerArt.truncate(font, line1, leftW - 12);
            String s2 = VoyageLedgerArt.truncate(font, line2, leftW - 12);
            g.drawString(font, s1, cx - font.width(s1) / 2, cy + 5, VoyageLedgerArt.TEXT_IVORY, false);
            g.drawString(font, s2, cx - font.width(s2) / 2, cy + 17, VoyageLedgerArt.TEXT_MUTED_BLUE, false);
            return;
        }

        boolean showScrollbar = maxListScroll > 0;
        int cardW = Math.max(60, leftW - PANEL_PAD * 2 - (showScrollbar ? SCROLL_GUTTER_W : 0));
        float smoothOffset = listScroll.offset();
        int pitch = stubCardH + CARD_SPACING;

        g.enableScissor(leftX + 2, areaY, leftX + leftW - 2, areaY + areaH);
        int firstVis = Math.max(0, (int) Math.floor(smoothOffset / pitch));
        int lastVis = Math.min(total - 1, (int) Math.ceil((smoothOffset + areaH) / pitch));

        for (int i = firstVis; i <= lastVis; i++) {
            int cardY = Math.round(areaY + i * pitch - smoothOffset);
            if (cardY + stubCardH <= areaY || cardY >= areaY + areaH) {
                continue;
            }
            MatchRecord.Summary summary = at(i);
            if (summary == null) {
                ensurePage(i);
                renderSkeletonStubCard(g, areaX, cardY, cardW, stubCardH, nowMs, i);
                continue;
            }
            boolean inViewport = mouseY >= areaY && mouseY < areaY + areaH;
            boolean hovered = inViewport && isInRect(mouseX, mouseY, areaX, cardY, cardW, stubCardH);
            boolean selected = summary.matchId != null && summary.matchId.equals(selectedMatchId);
            renderVoyageStubCard(g, summary, areaX, cardY, cardW, stubCardH, hovered, selected, tooltipOut);
        }

        // Soft 5px top/bottom scroll edge fades inside scissor
        if (showScrollbar) {
            VoyageLedgerArt.Batch fadeGeo = VoyageLedgerArt.Batch.begin(g);
            if (smoothOffset > 1.0f) {
                fadeGeo.rectV(areaX, areaY, areaX + cardW, areaY + 5, 0xCC060A15, 0x00060A15);
            }
            if (smoothOffset < maxListScroll - 1.0f) {
                fadeGeo.rectV(areaX, areaY + areaH - 5, areaX + cardW, areaY + areaH, 0x00080D1B, 0xDC080D1B);
            }
            fadeGeo.end();
        }
        g.disableScissor();

        if (showScrollbar) {
            int sbX = leftX + leftW - PANEL_PAD - SCROLL_RAIL_W + 1;
            boolean sbHover = draggingListScroll || isInRect(mouseX, mouseY, sbX - 3, areaY, SCROLL_RAIL_W + 6, areaH);
            VoyageLedgerArt.drawFineBrassScrollbar(
                    g, sbX, areaY, areaH, smoothOffset, maxListScroll, listContentHeight(), sbHover);
        }
    }

    private void renderSkeletonStubCard(GuiGraphics g, int x, int y, int w, int h, long nowMs, int index) {
        float pulse = SleeperModalChrome.isLowMotion()
                ? 0.5f
                : (0.45f + 0.35f * Mth.sin((nowMs / 420.0f) + index * 0.7f));
        int barAlpha = Math.round(28 + 24 * pulse);
        int barCol = (barAlpha << 24) | 0x8AA0C8;

        VoyageLedgerArt.Batch geo = VoyageLedgerArt.Batch.begin(g);
        geo.chamferOctagonV(x, y, w, h, 2.5f, 0xCC0D1528, 0xDC090E1C);
        geo.leftSpine(x + 1.0f, y + 1.0f, 3.0f, h - 2.0f, 1.5f, 0x557A623E, 0x4447371F);
        geo.rect(x + 9.0f, y + 8.0f, x + Math.min(w - 30.0f, 68.0f), y + 13.0f, barCol);
        geo.rect(x + 9.0f, y + 23.0f, x + Math.max(36.0f, w * 0.68f), y + 29.0f, barCol);
        geo.chamferOutline(x, y, w, h, 2.5f, 0.75f, 0x388A6A35, 0x388A6A35, 0x388A6A35);
        geo.end();
    }

    private void renderVoyageStubCard(
            GuiGraphics g,
            MatchRecord.Summary summary,
            int x,
            int y,
            int w,
            int h,
            boolean hovered,
            boolean selected,
            List<Component> tooltipOut
    ) {
        Component rawWinner = resolveWinnerComponent(summary.winningTitleJson, summary.winningTeam, true);
        int factionInk = VoyageLedgerArt.resolveWinnerAccent(summary.winningTeam, rawWinner);

        int bgTop = selected ? 0xF6223661 : (hovered ? 0xF21A2A4D : 0xEC111B33);
        int bgBot = selected ? 0xF8152344 : (hovered ? 0xF5111C35 : 0xF00B1223);
        int bdrTop = selected ? VoyageLedgerArt.BRASS_HI : (hovered ? VoyageLedgerArt.BRASS : 0x628A6A35);
        int bdrSide = selected ? VoyageLedgerArt.BRASS_HI : (hovered ? VoyageLedgerArt.BRASS : 0x528A6A35);
        int bdrBot = selected ? VoyageLedgerArt.BRASS : (hovered ? VoyageLedgerArt.BRASS_DIM : 0x448A6A35);

        // Right-aligned player count micro-capsule metrics
        String countText = Component.translatableWithFallback(
                "screen.sre.records.player_count_short", "%s人", summary.playerCount).getString();
        int pillW = font.width(countText) + 8;
        int pillH = 11;
        int pillX = x + w - 5 - pillW;
        int pillY = y + 5;

        VoyageLedgerArt.Batch geo = VoyageLedgerArt.Batch.begin(g);
        geo.chamferOctagonV(x, y, w, h, 2.6f, bgTop, bgBot);
        if (selected) {
            geo.rect(x + 3.5f, y + 0.9f, x + w - 3.5f, y + 1.85f, 0x46F4D894);
            geo.rectH(x + 3.5f, y + 1.2f, x + w * 0.52f, y + h - 1.2f,
                    VoyageLedgerArt.withAlpha(factionInk, 0x26), 0x00152344);
        }
        // Left 3px vertical winner vintage ink band
        int spineBot = TrainHudChrome_darken(factionInk);
        geo.leftSpine(x + 1.0f, y + 1.0f, 3.0f, h - 2.0f, 1.6f, factionInk, spineBot);

        // Subtle ledger rule dividing row-1 metadata from row-2 verdict title
        float ruleY = y + (compactLayout ? 18.2f : 19.0f);
        float ruleLeft = x + (selected ? 11.0f : 8.5f);
        geo.rectH(ruleLeft, ruleY, x + w - 5.0f, ruleY + 0.65f,
                VoyageLedgerArt.withAlpha(factionInk, selected ? 0x5A : 0x34), 0x108A6A35);

        // Selected bright-gold triangle pointer on left edge
        if (selected) {
            geo.triangleRight(x + 4.0f, y + h * 0.5f, 3.5f, 3.0f, VoyageLedgerArt.BRASS_HI);
        }

        // Player-count micro-capsule background
        int pBgTop = selected ? 0xEA17264A : 0xD0091020;
        int pBdr = selected ? 0xBD8A6A35 : 0x5E8A6A35;
        geo.chamferOctagonV(pillX, pillY, pillW, pillH, 1.8f, pBgTop, pBgTop);
        geo.chamferOutline(pillX, pillY, pillW, pillH, 1.8f, 0.65f, pBdr, pBdr, pBdr);

        geo.chamferOutline(x, y, w, h, 2.6f, (selected || hovered) ? 1.05f : 0.75f, bdrSide, bdrTop, bdrBot);
        if (selected) {
            geo.chamferOutline(x + 1.8f, y + 1.8f, w - 3.6f, h - 3.6f, 1.6f, 0.55f,
                    0x3CF4D894, 0x48F4D894, 0x28D0A658);
        }
        geo.end();

        int contentLeft = x + (selected ? 11 : 9);

        // Row 1: Date/time (muted silver-blue) + right-aligned player-count micro-capsule
        int availDateW = Math.max(24, pillX - contentLeft - 4);
        String fullDate = RecordClientUtil.formatDate(summary.createdAt);
        String dateToDraw = font.width(fullDate) <= availDateW
                ? fullDate
                : VoyageLedgerArt.truncate(font, RecordClientUtil.formatCompactDate(summary.createdAt), availDateW);
        g.drawString(font, dateToDraw, contentLeft, y + 5,
                selected ? 0xFFCCD8EE : VoyageLedgerArt.TEXT_MUTED_BLUE, false);

        g.drawString(font, countText, pillX + (pillW - font.width(countText)) / 2, pillY + 2,
                selected ? VoyageLedgerArt.BRASS_HI : VoyageLedgerArt.TEXT_SILVER_BLUE, false);

        // Row 2: Verdict main title (warm ivory / selected champagne gold, single-line ellipsis)
        String cleanWinner = VoyageLedgerArt.cleanSingleLine(rawWinner);
        if (cleanWinner.isEmpty()) {
            cleanWinner = Component.translatable("screen.sre.records.no_winner").getString();
        }
        int availTitleW = Math.max(30, w - (contentLeft - x) - 6);
        String shownWinner = VoyageLedgerArt.truncate(font, cleanWinner, availTitleW);
        int row2Y = y + (compactLayout ? 23 : 24);
        int titleColor = selected ? VoyageLedgerArt.BRASS_HI : (hovered ? VoyageLedgerArt.TEXT_CHAMPAGNE : VoyageLedgerArt.TEXT_IVORY);
        g.drawString(font, shownWinner, contentLeft, row2Y, titleColor, selected);

        if (hovered && (font.width(cleanWinner) > availTitleW || !dateToDraw.equals(fullDate))) {
            tooltipOut.add(Component.literal(cleanWinner).withColor(VoyageLedgerArt.BRASS_HI));
            tooltipOut.add(Component.literal(fullDate + " · " + countText).withColor(VoyageLedgerArt.TEXT_SILVER_BLUE));
        }
    }

    private void renderRightCaseDossier(GuiGraphics g, int mouseX, int mouseY, List<Component> tooltipOut) {
        VoyageLedgerArt.drawRecessedWell(g, rightX, panelY, rightW, panelH, true);
        guideAction = GuideAction.NONE;
        guideActionBtnRect = new SleeperModalChrome.Rect(0, 0, 0, 0);

        if (selectedMatchId == null) {
            boolean noRecords = total() <= 0;
            boolean pendingPage = !noRecords && selectedIndex >= 0;
            if (pendingPage) {
                String title = Component.translatable("screen.sre.records.loading").getString();
                String sub = Component.translatableWithFallback(
                        "screen.sre.records.loading_sub", "正在自乘务档案库同步班次明细，请稍候").getString();
                renderRightCenterGuideCard(g, mouseX, mouseY, title, sub, VoyageLedgerArt.INK_VIGILANTE,
                        false, null, GuideAction.NONE);
                return;
            }
            String title = noRecords
                    ? Component.translatableWithFallback("screen.sre.records.guide_empty_title", "尚无归档结案卷宗").getString()
                    : Component.translatableWithFallback("screen.sre.records.guide_select_title", "待调阅单局结案卷宗").getString();
            String sub = noRecords
                    ? Component.translatableWithFallback("screen.sre.records.guide_empty_sub", "完成星夜快车航程后，阵营花名册与事件时间轴将自动记录于此").getString()
                    : Component.translatableWithFallback("screen.sre.records.guide_select_sub", "从左侧历史班次索引轨点选记录，查阅乘员身份与航程时间轴").getString();
            String btnText = noRecords
                    ? Component.translatableWithFallback("screen.sre.records.guide_refresh_btn", "刷新档案库 [R]").getString()
                    : null;
            renderRightCenterGuideCard(g, mouseX, mouseY, title, sub, VoyageLedgerArt.BRASS,
                    false, btnText, noRecords ? GuideAction.REFRESH : GuideAction.NONE);
            return;
        }

        if (selectedRecord == null) {
            if (recordUnavailableState) {
                String title = Component.translatableWithFallback(
                        "screen.sre.records.unavailable_title", "未能调阅该班次卷宗").getString();
                String sub = Component.translatableWithFallback(
                        "screen.habitrain_lottery.records.unavailable",
                        "未能读取这场对局。可以再次点击左侧记录重试，或按 R 刷新。").getString();
                String retryLabel = Component.translatableWithFallback(
                        "screen.sre.records.unavailable_retry_btn", "重新调阅卷宗").getString();
                renderRightCenterGuideCard(g, mouseX, mouseY, title, sub, VoyageLedgerArt.INK_KILLER,
                        true, retryLabel, GuideAction.RETRY_SELECTED);
            } else {
                String title = Component.translatable("screen.sre.records.loading").getString();
                String sub = Component.translatableWithFallback(
                        "screen.sre.records.loading_sub", "正在自乘务档案库同步班次明细，请稍候").getString();
                renderRightCenterGuideCard(g, mouseX, mouseY, title, sub, VoyageLedgerArt.INK_VIGILANTE,
                        false, null, GuideAction.NONE);
            }
            return;
        }

        // A. Fixed Top Verdict Plaque (does NOT scroll)
        renderVerdictPlaque(g);

        // B. Middle Structured Scrollable Dossier
        int vpX = rightX + 2;
        int vpY = panelY + verdictH + PANEL_PAD;
        int vpH = detailContentH();
        boolean showScrollbar = maxDetailScroll > 0;
        int contentX = rightX + PANEL_PAD;
        int contentW = Math.max(80, rightW - PANEL_PAD * 2 - (showScrollbar ? SCROLL_GUTTER_W : 0));
        float smoothScroll = detailScroll.offset();

        g.enableScissor(vpX, vpY, rightX + rightW - 2, vpY + vpH);

        // Continuous 1px antique-brass vertical rail behind timeline event nodes
        if (timelineFirstNodeRelY >= 0 && timelineLastNodeRelY >= timelineFirstNodeRelY) {
            float railX = contentX + 41.5f;
            float rTop = vpY + timelineFirstNodeRelY - smoothScroll;
            float rBot = vpY + timelineLastNodeRelY - smoothScroll;
            if (rBot >= vpY - 4 && rTop <= vpY + vpH + 4) {
                VoyageLedgerArt.Batch railGeo = VoyageLedgerArt.Batch.begin(g);
                railGeo.rect(railX - 0.5f, Math.max(vpY - 2.0f, rTop), railX + 0.5f, Math.min(vpY + vpH + 2.0f, rBot),
                        0x7A8A6A35);
                railGeo.end();
            }
        }

        boolean mouseInDossier = mouseX >= vpX && mouseX < rightX + rightW - 2 && mouseY >= vpY && mouseY < vpY + vpH;

        for (DossierBlock block : dossierBlocks) {
            int drawY = Math.round(vpY + block.y() - smoothScroll);
            if (drawY + block.height() < vpY - 2 || drawY > vpY + vpH + 2) {
                continue;
            }
            switch (block) {
                case FactionHeaderBlock fh -> renderFactionHeaderBlock(g, contentX, drawY, contentW, fh);
                case CrewRowBlock cr -> renderCrewRowBlock(
                        g, contentX, drawY, contentW, cr, mouseX, mouseY, mouseInDossier, tooltipOut);
                case SectionTitleBlock st -> renderSectionTitleBlock(g, contentX, drawY, contentW, st);
                case KpiGridBlock kg -> renderKpiGridBlock(g, contentX, drawY, contentW, kg);
                case EconomyPlayerBlock ep -> renderEconomyPlayerBlock(
                        g, contentX, drawY, contentW, ep, mouseX, mouseY, mouseInDossier, tooltipOut);
                case TimelineEventBlock te -> renderTimelineEventBlock(g, contentX, drawY, contentW, te);
                case EmptyTimelineBlock et -> {
                    String txt = VoyageLedgerArt.truncate(font, et.message().getString(), contentW - 8);
                    g.drawString(font, txt, contentX + 6, drawY + 6, VoyageLedgerArt.TEXT_MUTED_BLUE, false);
                }
            }
        }

        // Top & bottom (>= 6px) soft midnight transition fades to prevent harsh glyph slicing
        if (showScrollbar) {
            VoyageLedgerArt.Batch fadeGeo = VoyageLedgerArt.Batch.begin(g);
            if (smoothScroll > 1.0f) {
                fadeGeo.rectV(vpX, vpY, rightX + rightW - 2, vpY + 5, 0xCC070C18, 0x00070C18);
            }
            if (smoothScroll < maxDetailScroll - 1.0f) {
                fadeGeo.rectV(vpX, vpY + vpH - 6, rightX + rightW - 2, vpY + vpH, 0x00080E1D, 0xE8080E1D);
            }
            fadeGeo.end();
        }
        g.disableScissor();

        if (showScrollbar) {
            int sbX = rightX + rightW - PANEL_PAD - SCROLL_RAIL_W + 1;
            boolean sbHover = draggingDetailScroll || isInRect(mouseX, mouseY, sbX - 3, vpY, SCROLL_RAIL_W + 6, vpH);
            VoyageLedgerArt.drawFineBrassScrollbar(
                    g, sbX, vpY, vpH, smoothScroll, maxDetailScroll, dossierTotalHeight, sbHover);
        }
    }

    private void renderRightCenterGuideCard(
            GuiGraphics g,
            int mouseX,
            int mouseY,
            String title,
            String subtitle,
            int accentColor,
            boolean warning,
            @Nullable String actionLabel,
            GuideAction actionKind
    ) {
        int cardW = Math.min(rightW - 20, 274);
        List<FormattedCharSequence> subLines = font.split(Component.literal(subtitle), Math.max(80, cardW - 24));
        int shownSubCount = Math.min(3, subLines.size());
        int actionExtra = (actionLabel != null && !actionLabel.isEmpty()) ? 24 : 0;
        int cardH = Math.min(panelH - 12, 64 + shownSubCount * (font.lineHeight + 2) + actionExtra);
        int cardX = rightX + (rightW - cardW) / 2;
        int cardY = panelY + (panelH - cardH) / 2;

        int bgTop = warning ? 0xE41D121E : 0xE20F1830;
        int bgBot = warning ? 0xEE120A14 : 0xEC090F1F;
        int bdr = VoyageLedgerArt.withAlpha(accentColor, warning ? 0x94 : 0x6A);
        VoyageLedgerArt.drawChamferedPill(g, cardX, cardY, cardW, cardH, 4.0f, bgTop, bgBot, bdr);

        int cx = cardX + cardW / 2;
        VoyageLedgerArt.drawLocomotiveCrest(g, cx, cardY + 19, accentColor, warning);

        String shownTitle = VoyageLedgerArt.truncate(font, title, cardW - 18);
        g.drawString(font, shownTitle, cx - font.width(shownTitle) / 2, cardY + 35,
                warning ? 0xFFF4D8DC : VoyageLedgerArt.TEXT_CHAMPAGNE, false);

        int sy = cardY + 48;
        for (int i = 0; i < shownSubCount; i++) {
            FormattedCharSequence line = subLines.get(i);
            g.drawString(font, line, cx - font.width(line) / 2, sy, VoyageLedgerArt.TEXT_SILVER_BLUE, false);
            sy += font.lineHeight + 2;
        }

        if (actionLabel != null && !actionLabel.isEmpty() && actionKind != GuideAction.NONE) {
            int btnW = Math.min(cardW - 24, Math.max(76, font.width(actionLabel) + 22));
            int btnH = 16;
            int btnX = cx - btnW / 2;
            int btnY = Math.min(cardY + cardH - btnH - 7, sy + 5);
            guideAction = actionKind;
            guideActionBtnRect = new SleeperModalChrome.Rect(btnX, btnY, btnW, btnH);
            boolean btnHov = guideActionBtnRect.contains(mouseX, mouseY);
            VoyageLedgerArt.drawChamferedButton(
                    g, font, btnX, btnY, btnW, btnH, actionLabel,
                    warning ? VoyageLedgerArt.ButtonStyle.PRIMARY : VoyageLedgerArt.ButtonStyle.SECONDARY,
                    true, btnHov);
        }
    }

    private void renderVerdictPlaque(GuiGraphics g) {
        Component rawVerdict = resolveWinnerComponent(
                selectedRecord.winningTitleJson, selectedRecord.winningTeam, false);
        int winnerAccent = VoyageLedgerArt.resolveWinnerAccent(selectedRecord.winningTeam, rawVerdict);

        int px = rightX + 1;
        int py = panelY + 1;
        int pw = rightW - 2;
        int ph = verdictH - 1;

        VoyageLedgerArt.Batch geo = VoyageLedgerArt.Batch.begin(g);
        geo.topCrownOctagonV(px, py, pw, ph, 2.5f, 0xF00E1830, 0xF6091020);
        // Subtle faction ambient wash on left 35%
        geo.rectH(px + 3.5f, py, px + pw * 0.38f, py + ph,
                VoyageLedgerArt.withAlpha(winnerAccent, 0x24), 0x00091020);
        // Left vertical vintage-ink verdict bar
        geo.leftSpine(px + 0.5f, py + 0.5f, 3.5f, ph - 1.0f, 1.8f, winnerAccent, TrainHudChrome_darken(winnerAccent));
        // Bottom 1px antique-brass divider + drop shadow
        geo.rect(px + 2.0f, py + ph - 0.8f, px + pw - 2.0f, py + ph, 0x808A6A35);
        geo.rectV(px + 2.0f, py + ph, px + pw - 2.0f, py + ph + 2.5f, 0x52000000, 0x00000000);
        geo.diamond(px + 10.5f, py + (compactLayout ? 10.5f : 11.5f), 2.4f, 2.4f, winnerAccent);
        geo.end();

        int rightReserve = verdictRightReservedWidth > 0 ? (verdictRightReservedWidth + 8) : 8;
        int availW = Math.max(50, pw - 20 - rightReserve);

        String verdictText = VoyageLedgerArt.cleanSingleLine(rawVerdict);
        if (verdictText.isEmpty()) {
            verdictText = Component.translatable("screen.sre.records.replay.title").getString();
        }
        String shownVerdict = VoyageLedgerArt.truncate(font, verdictText, availW);
        g.drawString(font, shownVerdict, px + 17, py + (compactLayout ? 6 : 7),
                VoyageLedgerArt.TEXT_CHAMPAGNE, true);

        // Metadata line: timestamp · crew count · alive / eliminated counts
        int alive = 0;
        int dead = 0;
        if (selectedRecord.players != null && !selectedRecord.players.isEmpty()) {
            for (MatchRecord.MatchPlayer p : selectedRecord.players) {
                if (p == null) continue;
                if (p.alive) alive++;
                else dead++;
            }
        }
        int crewTotal = (alive + dead) > 0 ? (alive + dead) : Math.max(0, selectedRecord.playerCount);

        String fullDate = RecordClientUtil.formatDate(selectedRecord.createdAt);
        String shortDate = RecordClientUtil.formatCompactDate(selectedRecord.createdAt);
        String fullPrefix = fullDate + " · "
                + Component.translatableWithFallback("screen.sre.records.crew_count", "%s 名乘员", crewTotal).getString()
                + " · ";
        String shortPrefix = shortDate + " · "
                + Component.translatableWithFallback("screen.sre.records.player_count_short", "%s人", crewTotal).getString()
                + " · ";
        String alivePart = Component.translatableWithFallback("screen.sre.records.alive_count", "%s 存活", alive).getString();
        String sepPart = " / ";
        String deadPart = Component.translatableWithFallback("screen.sre.records.dead_count", "%s 淘汰", dead).getString();

        int survivalW = font.width(alivePart) + font.width(sepPart) + font.width(deadPart);
        String prefix = (font.width(fullPrefix) + survivalW <= availW) ? fullPrefix : shortPrefix;

        int metaX = px + 10;
        int metaY = py + (compactLayout ? 21 : 23);
        if (font.width(prefix) + survivalW <= availW) {
            g.drawString(font, prefix, metaX, metaY, VoyageLedgerArt.TEXT_SILVER_BLUE, false);
            int sx = metaX + font.width(prefix);
            g.drawString(font, alivePart, sx, metaY, VoyageLedgerArt.INK_INNOCENT, false);
            sx += font.width(alivePart);
            g.drawString(font, sepPart, sx, metaY, VoyageLedgerArt.TEXT_MUTED_BLUE, false);
            sx += font.width(sepPart);
            g.drawString(font, deadPart, sx, metaY,
                    dead > 0 ? VoyageLedgerArt.INK_KILLER : VoyageLedgerArt.TEXT_MUTED_BLUE, false);
        } else {
            String combined = VoyageLedgerArt.truncate(font, prefix + alivePart + sepPart + deadPart, availW);
            g.drawString(font, combined, metaX, metaY, VoyageLedgerArt.TEXT_SILVER_BLUE, false);
        }
    }

    private void renderFactionHeaderBlock(
            GuiGraphics g,
            int x,
            int y,
            int w,
            FactionHeaderBlock block
    ) {
        String title = VoyageLedgerArt.cleanSingleLine(block.label());
        String countStr = " (" + block.memberCount() + ")";
        int tw = font.width(title);
        int cw = font.width(countStr);

        VoyageLedgerArt.Batch geo = VoyageLedgerArt.Batch.begin(g);
        geo.diamond(x + 4.0f, y + 7.5f, 2.5f, 2.5f, block.accentColor());
        float lineStart = Math.min(x + w - 4.0f, x + 11.0f + tw + cw + 6.0f);
        if (x + w - 2.0f > lineStart + 6.0f) {
            geo.rectH(lineStart, y + 7.2f, x + w - 2.0f, y + 8.0f,
                    VoyageLedgerArt.withAlpha(block.accentColor(), 0x70), 0x188A6A35);
        }
        geo.end();

        g.drawString(font, title, x + 10, y + 4, block.accentColor(), false);
        g.drawString(font, countStr, x + 10 + tw, y + 4, VoyageLedgerArt.TEXT_MUTED_BLUE, false);
    }

    private void renderCrewRowBlock(
            GuiGraphics g,
            int x,
            int y,
            int w,
            CrewRowBlock block,
            int mouseX,
            int mouseY,
            boolean mouseInDossier,
            List<Component> tooltipOut
    ) {
        if (block.columns() == 1) {
            renderCrewPlaqueCard(g, x, y, w, block.height(), block.first(), block.factionAccent(),
                    true, mouseX, mouseY, mouseInDossier, tooltipOut);
        } else {
            int gap = 6;
            int cardW = (w - gap) / 2;
            renderCrewPlaqueCard(g, x, y, cardW, block.height(), block.first(), block.factionAccent(),
                    false, mouseX, mouseY, mouseInDossier, tooltipOut);
            if (block.second() != null) {
                renderCrewPlaqueCard(g, x + cardW + gap, y, w - cardW - gap, block.height(),
                        block.second(), block.factionAccent(), false, mouseX, mouseY, mouseInDossier, tooltipOut);
            }
        }
    }

    private void renderCrewPlaqueCard(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            MatchRecord.MatchPlayer player,
            int factionAccent,
            boolean wideSingleCol,
            int mouseX,
            int mouseY,
            boolean mouseInDossier,
            List<Component> tooltipOut
    ) {
        boolean alive = player.alive;
        boolean roleChanged = hasOldRole(player);
        boolean hovered = mouseInDossier && isInRect(mouseX, mouseY, x, y, w, h);

        int bgTop = alive
                ? (hovered ? 0xEE19294D : 0xE0121D37)
                : (hovered ? 0xE419172A : 0xD00D1120);
        int bgBot = alive
                ? (hovered ? 0xF4121D38 : 0xEA0B1326)
                : (hovered ? 0xEC110F1D : 0xDC090C17);
        int bdr = hovered
                ? VoyageLedgerArt.BRASS
                : (alive ? 0x5E8A6A35 : 0x487A4E56);

        int row1Y = roleChanged ? (y + 5) : (y + (h - 8) / 2);

        String elimTag = !alive
                ? Component.translatableWithFallback("screen.sre.records.tag_eliminated", "淘汰").getString()
                : (wideSingleCol
                        ? Component.translatableWithFallback("screen.sre.records.tag_alive", "存活").getString()
                        : null);
        int tagW = elimTag != null ? (font.width(elimTag) + 6) : 0;
        int tagX = x + w - 5 - tagW;
        int tagY = row1Y - 1;

        VoyageLedgerArt.Batch geo = VoyageLedgerArt.Batch.begin(g);
        geo.chamferOctagonV(x, y, w, h, 2.2f, bgTop, bgBot);
        geo.leftSpine(x + 0.8f, y + 0.8f, 2.0f, h - 1.6f, 1.2f,
                VoyageLedgerArt.withAlpha(factionAccent, alive ? 0xA8 : 0x52),
                VoyageLedgerArt.withAlpha(TrainHudChrome_darken(factionAccent), alive ? 0x90 : 0x42));
        if (roleChanged) {
            geo.rectH(x + 14.0f, y + 15.6f, x + w - 6.0f, y + 16.2f,
                    VoyageLedgerArt.withAlpha(factionAccent, 0x3A), 0x108A6A35);
        }
        geo.chamferOutline(x, y, w, h, 2.2f, hovered ? 0.95f : 0.7f, bdr, bdr, bdr);

        // Left survival indicator dot / micro-emblem
        float dotCx = x + 7.8f;
        float dotCy = row1Y + 4.0f;
        if (alive) {
            geo.diamond(dotCx, dotCy, 3.4f, 3.4f, 0x3847B384);
            geo.diamond(dotCx, dotCy, 2.1f, 2.1f, VoyageLedgerArt.INK_INNOCENT);
        } else {
            geo.hollowDiamond(dotCx, dotCy, 2.3f, 2.3f, 0.85f, VoyageLedgerArt.INK_KILLER);
        }

        if (elimTag != null) {
            int pillBg = alive ? 0x2647B384 : 0x32D45560;
            int pillBdr = alive ? 0x5C47B384 : 0x6AD45560;
            geo.chamferOctagonV(tagX, tagY, tagW, 11, 1.5f, pillBg, pillBg);
            geo.chamferOutline(tagX, tagY, tagW, 11, 1.5f, 0.6f, pillBdr, pillBdr, pillBdr);
        }
        geo.end();

        if (elimTag != null) {
            g.drawString(font, elimTag, tagX + 3, tagY + 2,
                    alive ? 0xFF72CCA2 : 0xFFE8919A, false);
        }

        String playerName = (player.name == null || player.name.isBlank()) ? "?" : player.name;
        String roleName = VoyageLedgerArt.cleanSingleLine(ReplayDisplayUtils.getRoleDisplayName(player.roleId));
        if (roleName.isEmpty() && player.roleId != null) {
            roleName = ReplayDisplayUtils.getRolePath(player.roleId);
        }

        int nameLeft = x + 15;
        int rightCursor = elimTag != null ? (tagX - 4) : (x + w - 6);
        int maxRoleW = Math.max(28, (rightCursor - nameLeft) / 2);
        String shownRole = VoyageLedgerArt.truncate(font, roleName, maxRoleW);
        int roleW = font.width(shownRole);
        int roleX = rightCursor - roleW;
        g.drawString(font, shownRole, roleX, row1Y, factionAccent, false);

        int availNameW = Math.max(24, roleX - nameLeft - 5);
        String shownName = VoyageLedgerArt.truncate(font, playerName, availNameW);
        int nameColor = alive ? VoyageLedgerArt.TEXT_CHAMPAGNE : 0xFFC8C2B4;
        g.drawString(font, shownName, nameLeft, row1Y, nameColor, false);

        String oldRoleName = "";
        if (roleChanged) {
            oldRoleName = VoyageLedgerArt.cleanSingleLine(ReplayDisplayUtils.getRoleDisplayName(player.oldRoleId));
            if (oldRoleName.isEmpty()) {
                oldRoleName = ReplayDisplayUtils.getRolePath(player.oldRoleId);
            }
            String lead = "\u21B3 ";
            String arrow = " \u2192 ";
            int leadW = font.width(lead);
            int arrowW = font.width(arrow);
            int subMaxW = Math.max(36, w - 21 - leadW);
            int halfW = Math.max(14, (subMaxW - arrowW) / 2);
            String sOld = VoyageLedgerArt.truncate(font, oldRoleName, halfW);
            String sNew = VoyageLedgerArt.truncate(font, roleName, subMaxW - font.width(sOld) - arrowW);

            int sx = nameLeft;
            int sy = y + 19;
            g.drawString(font, lead, sx, sy, VoyageLedgerArt.BRASS_DIM, false);
            sx += leadW;
            g.drawString(font, sOld, sx, sy, VoyageLedgerArt.TEXT_SILVER_BLUE, false);
            sx += font.width(sOld);
            g.drawString(font, arrow, sx, sy, VoyageLedgerArt.BRASS_HI, false);
            sx += arrowW;
            g.drawString(font, sNew, sx, sy, factionAccent, false);
        }

        if (hovered) {
            String statusStr = alive
                    ? Component.translatableWithFallback("screen.sre.records.tag_alive", "存活").getString()
                    : Component.translatableWithFallback("screen.sre.records.tag_eliminated", "淘汰").getString();
            tooltipOut.add(Component.literal(playerName)
                    .withColor(VoyageLedgerArt.TEXT_CHAMPAGNE)
                    .append(Component.literal(" · " + statusStr)
                            .withColor(alive ? VoyageLedgerArt.INK_INNOCENT : VoyageLedgerArt.INK_KILLER)));
            if (roleChanged) {
                tooltipOut.add(Component.literal(oldRoleName + " \u2192 " + roleName).withColor(factionAccent));
            } else if (!roleName.isEmpty()) {
                tooltipOut.add(Component.literal(roleName).withColor(factionAccent));
            }
        }
    }

    private void renderSectionTitleBlock(
            GuiGraphics g,
            int x,
            int y,
            int w,
            SectionTitleBlock block
    ) {
        String title = VoyageLedgerArt.cleanSingleLine(block.title());
        String note = block.rightNote() != null ? VoyageLedgerArt.cleanSingleLine(block.rightNote()) : "";
        int noteMaxW = Math.max(0, w - font.width(title) - 24);
        String shownNote = note.isEmpty() ? "" : VoyageLedgerArt.truncate(font, note, noteMaxW);
        int noteW = shownNote.isEmpty() ? 0 : font.width(shownNote);

        VoyageLedgerArt.Batch geo = VoyageLedgerArt.Batch.begin(g);
        geo.diamond(x + 4.0f, y + 8.0f, 2.6f, 2.6f, block.accentColor());
        float lineStart = x + 11.0f + font.width(title) + 6.0f;
        float lineEnd = shownNote.isEmpty() ? (x + w - 2.0f) : (x + w - noteW - 8.0f);
        if (lineEnd > lineStart + 6.0f) {
            geo.rect(lineStart, y + 7.6f, lineEnd, y + 8.3f, 0x488A6A35);
        }
        geo.end();

        g.drawString(font, title, x + 10, y + 4, VoyageLedgerArt.BRASS_HI, false);
        if (!shownNote.isEmpty()) {
            g.drawString(font, shownNote, x + w - noteW - 2, y + 4, VoyageLedgerArt.TEXT_SILVER_BLUE, false);
        }
    }

    private void renderKpiGridBlock(GuiGraphics g, int x, int y, int w, KpiGridBlock block) {
        int cols = Math.max(1, block.columns());
        int gapX = 5;
        int gapY = 4;
        int cellW = (w - gapX * (cols - 1)) / cols;
        int cellH = 26;

        List<LedgerMetricChip> kpis = block.kpis();
        for (int i = 0; i < kpis.size(); i++) {
            LedgerMetricChip kpi = kpis.get(i);
            int col = i % cols;
            int row = i / cols;
            int cx = x + col * (cellW + gapX);
            int cw = (col == cols - 1) ? (x + w - cx) : cellW;
            int cy = y + row * (cellH + gapY);

            VoyageLedgerArt.Batch geo = VoyageLedgerArt.Batch.begin(g);
            geo.chamferOctagonV(cx, cy, cw, cellH, 2.2f, 0xE4111C35, 0xEE0A1122);
            geo.rectH(cx + 2.5f, cy + 1.0f, cx + cw * 0.55f, cy + cellH - 1.0f,
                    VoyageLedgerArt.withAlpha(kpi.accentColor(), 0x1A), 0x000A1122);
            geo.leftSpine(cx + 0.8f, cy + 0.8f, 2.6f, cellH - 1.6f, 1.4f,
                    kpi.accentColor(), TrainHudChrome_darken(kpi.accentColor()));
            geo.hollowDiamond(cx + cw - 7.5f, cy + 7.0f, 2.2f, 2.2f, 0.65f,
                    VoyageLedgerArt.withAlpha(kpi.accentColor(), 0x46));
            geo.chamferOutline(cx, cy, cw, cellH, 2.2f, 0.75f, 0x5A8A6A35, 0x6A8A6A35, 0x4A8A6A35);
            geo.end();

            String lbl = VoyageLedgerArt.truncate(font, kpi.label(), cw - 11);
            String val = VoyageLedgerArt.truncate(font, kpi.value(), cw - 10);
            g.drawString(font, lbl, cx + 7, cy + 3, VoyageLedgerArt.TEXT_SILVER_BLUE, false);
            g.drawString(font, val, cx + 7, cy + 14, kpi.accentColor(), false);
        }
    }

    private void renderEconomyPlayerBlock(
            GuiGraphics g,
            int x,
            int y,
            int w,
            EconomyPlayerBlock block,
            int mouseX,
            int mouseY,
            boolean mouseInDossier,
            List<Component> tooltipOut
    ) {
        boolean hovered = mouseInDossier && isInRect(mouseX, mouseY, x, y, w, block.height());
        int bgTop = hovered ? 0xEA172546 : 0xD80F182F;
        int bgBot = hovered ? 0xF0101A33 : 0xE20A1020;
        int bdr = hovered ? VoyageLedgerArt.BRASS : 0x488A6A35;
        VoyageLedgerArt.drawChamferedPill(g, x, y, w, block.height(), 2.2f, bgTop, bgBot, bdr);

        LedgerSummaryRow row = block.row();
        if (!block.fallbackLines().isEmpty()) {
            int ly = y + 4;
            for (FormattedCharSequence seq : block.fallbackLines()) {
                g.drawString(font, seq, x + 6, ly, VoyageLedgerArt.TEXT_SILVER_BLUE, false);
                ly += font.lineHeight + 2;
            }
        } else {
            if (!block.chipPlacements().isEmpty()) {
                VoyageLedgerArt.Batch sepGeo = VoyageLedgerArt.Batch.begin(g);
                sepGeo.rect(x + 6.0f, y + 15.0f, x + w - 6.0f, y + 15.6f, 0x2A8A6A35);
                sepGeo.end();
            }

            String rightBal = row.finalBalanceText();
            String rightGain = row.totalGainText();
            int rx = x + w - 6;
            if (rightBal != null && !rightBal.isEmpty()) {
                rx -= font.width(rightBal);
                g.drawString(font, rightBal, rx, y + 5, VoyageLedgerArt.INK_INNOCENT, false);
                if (rightGain != null && !rightGain.isEmpty()) {
                    String sep = " · ";
                    rx -= font.width(sep);
                    g.drawString(font, sep, rx, y + 5, VoyageLedgerArt.TEXT_MUTED_BLUE, false);
                } else {
                    rx -= 6;
                }
            }
            if (rightGain != null && !rightGain.isEmpty()) {
                rx -= font.width(rightGain);
                g.drawString(font, rightGain, rx, y + 5, VoyageLedgerArt.BRASS_HI, false);
                rx -= 6;
            }

            MutableComponent cleanPlayer = VoyageLedgerArt.vintageRestyle(row.playerLabel(), VoyageLedgerArt.TEXT_CHAMPAGNE);
            String pStr = VoyageLedgerArt.truncate(font, cleanPlayer.getString(), Math.max(32, rx - (x + 6)));
            g.drawString(font, pStr, x + 6, y + 5, VoyageLedgerArt.TEXT_CHAMPAGNE, false);

            for (ChipPlacement cp : block.chipPlacements()) {
                int px = x + cp.relX();
                int py = y + cp.relY();
                int accent = cp.chip().accentColor();
                VoyageLedgerArt.drawChamferedPill(g, px, py, cp.width(), 12, 1.6f,
                        VoyageLedgerArt.withAlpha(accent, 0x20),
                        VoyageLedgerArt.withAlpha(accent, 0x16),
                        VoyageLedgerArt.withAlpha(accent, 0x55));
                String text = VoyageLedgerArt.truncate(font, cp.chip().label() + " " + cp.chip().value(), cp.width() - 6);
                g.drawString(font, text, px + 4, py + 2, accent, false);
            }
        }

        if (hovered && row.fullTooltip() != null) {
            tooltipOut.add(VoyageLedgerArt.vintageRestyle(row.fullTooltip(), VoyageLedgerArt.TEXT_SILVER_BLUE));
        }
    }

    private void renderTimelineEventBlock(GuiGraphics g, int x, int y, int contentW, TimelineEventBlock block) {
        // Left fixed-width timestamp micro-capsule (01:23)
        int pillW = 34;
        int pillH = 12;
        int pillY = y + 1;
        int plateX = x + 48;
        int plateW = Math.max(40, contentW - 48);

        VoyageLedgerArt.Batch geo = VoyageLedgerArt.Batch.begin(g);
        geo.chamferOctagonV(x, pillY, pillW, pillH, 2.0f, 0xDF0C152A, 0xEA070C19);
        geo.chamferOutline(x, pillY, pillW, pillH, 2.0f, 0.65f, 0x5C8A6A35, 0x6A8A6A35, 0x4A8A6A35);

        // Witness brass tick linking timestamp capsule to the vertical timeline rail
        float nodeX = x + 41.5f;
        float nodeY = y + 7.0f;
        geo.rect(x + pillW + 0.8f, nodeY - 0.35f, nodeX - 3.2f, nodeY + 0.35f, 0x528A6A35);

        // Middle brass timeline node (diamond for high-salience events, fine gem dot for standard actions)
        geo.diamond(nodeX, nodeY, block.diamondNode() ? 4.0f : 2.9f, block.diamondNode() ? 4.0f : 2.9f,
                VoyageLedgerArt.withAlpha(block.nodeColor(), 0x3C));
        if (block.diamondNode()) {
            geo.diamond(nodeX, nodeY, 2.35f, 2.35f, block.nodeColor());
        } else {
            geo.rect(nodeX - 1.4f, nodeY - 1.4f, nodeX + 1.4f, nodeY + 1.4f, block.nodeColor());
        }

        // Subtle low-contrast incident entry plate behind wrapped event body
        geo.chamferOctagonV(plateX, y, plateW, block.height(), 1.8f, 0x5A0D162E, 0x42091021);
        geo.leftSpine(plateX + 0.5f, y + 0.8f, 1.8f, block.height() - 1.6f, 1.0f,
                VoyageLedgerArt.withAlpha(block.nodeColor(), 0x8C),
                VoyageLedgerArt.withAlpha(TrainHudChrome_darken(block.nodeColor()), 0x72));
        geo.chamferOutline(plateX, y, plateW, block.height(), 1.8f, 0.55f, 0x2C8A6A35, 0x348A6A35, 0x228A6A35);
        geo.end();

        int clockW = font.width(block.clockText());
        g.drawString(font, block.clockText(), x + (pillW - clockW) / 2, pillY + 2, 0xFFE0D1B3, false);

        // Right column: wrapped vintage-ink event lines, cleanly indented and never colliding with timestamp
        int textX = plateX + 5;
        int ly = y + 3;
        int linePitch = font.lineHeight + 3;
        for (FormattedCharSequence line : block.lines()) {
            g.drawString(font, line, textX, ly, VoyageLedgerArt.TEXT_IVORY, false);
            ly += linePitch;
        }
    }

    private void renderBottomDockHint(GuiGraphics g) {
        int dockX = getActionDockX();
        int dockY = getActionDockY();
        int dockW = getActionDockW();
        int rightUsed = actionDockReservedWidth > 0 ? (actionDockReservedWidth + 8) : 0;
        int availHintW = Math.max(40, dockW - rightUsed - 10);

        VoyageLedgerArt.Batch geo = VoyageLedgerArt.Batch.begin(g);
        geo.diamond(dockX + 3.5f, dockY + dockH * 0.5f, 1.8f, 1.8f, VoyageLedgerArt.BRASS);
        geo.end();

        String fullHint = detailToggleHintInstalled
                ? Component.translatableWithFallback(
                        "screen.sre.records.dock_hint_detail", "↑↓ 切换班次 · D 详述模式 · R 刷新 · Esc 返回").getString()
                : Component.translatableWithFallback(
                        "screen.sre.records.dock_hint_base", "↑↓ 切换班次 · R 刷新 · Esc 返回").getString();
        String midHint = detailToggleHintInstalled
                ? Component.translatableWithFallback(
                        "screen.sre.records.dock_hint_detail_short", "↑↓ 切换 · D 详述 · R 刷新 · Esc 返回").getString()
                : Component.translatableWithFallback(
                        "screen.sre.records.dock_hint_base_short", "↑↓ 切换 · R 刷新 · Esc 返回").getString();
        String miniHint = detailToggleHintInstalled
                ? Component.translatableWithFallback(
                        "screen.sre.records.dock_hint_detail_mini", "↑↓ · D 详述 · R · Esc").getString()
                : Component.translatableWithFallback(
                        "screen.sre.records.dock_hint_base_mini", "↑↓ · R · Esc").getString();

        String chosen;
        if (font.width(fullHint) <= availHintW) {
            chosen = fullHint;
        } else if (font.width(midHint) <= availHintW) {
            chosen = midHint;
        } else {
            chosen = VoyageLedgerArt.truncate(font, miniHint, availHintW);
        }

        drawTwoToneDockHint(g, chosen, dockX + 9, dockY + (dockH - 8) / 2);
    }

    private void drawTwoToneDockHint(GuiGraphics g, String hintText, int x, int y) {
        // Strictly keep operational hint luminance >= #9AA7BE while highlighting hotkeys in warm champagne
        final int keyColor = 0xFFEADAB6;
        final int actionColor = 0xFFAAB8CF;
        final int sepColor = 0xFF9AA7BE;

        String[] parts = hintText.split(" · ");
        int cursorX = x;
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                String sep = " · ";
                g.drawString(font, sep, cursorX, y, sepColor, false);
                cursorX += font.width(sep);
            }
            String seg = parts[i];
            int sp = seg.indexOf(' ');
            if (sp > 0) {
                String keyPart = seg.substring(0, sp);
                String descPart = seg.substring(sp);
                g.drawString(font, keyPart, cursorX, y, keyColor, false);
                cursorX += font.width(keyPart);
                g.drawString(font, descPart, cursorX, y, actionColor, false);
                cursorX += font.width(descPart);
            } else {
                g.drawString(font, seg, cursorX, y, keyColor, false);
                cursorX += font.width(seg);
            }
        }
    }

    private static Component resolveWinnerComponent(
            @Nullable String winningTitleJson,
            @Nullable String winningTeam,
            boolean stubFallback
    ) {
        if (winningTitleJson != null && !winningTitleJson.isBlank()) {
            Component parsed = RecordClientUtil.parseComponent(winningTitleJson);
            if (parsed != null && !parsed.getString().isBlank()) {
                return parsed;
            }
        }
        if (winningTeam != null && !winningTeam.isBlank()) {
            return Component.literal(winningTeam);
        }
        return Component.translatable(stubFallback ? "screen.sre.records.no_winner" : "screen.sre.records.replay.title");
    }

    private static int TrainHudChrome_darken(int argb) {
        int r = Math.round(((argb >>> 16) & 0xFF) * 0.68f);
        int g = Math.round(((argb >>> 8) & 0xFF) * 0.68f);
        int b = Math.round((argb & 0xFF) * 0.68f);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    // ==================== Mouse & Keyboard Input ====================

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            if (closeBtnRect.contains(mx, my)) {
                playUiClick();
                onClose();
                return true;
            }
            if (refreshBtnRect.contains(mx, my)) {
                playUiClick();
                triggerRefresh();
                return true;
            }
            if (guideAction != GuideAction.NONE && guideActionBtnRect.contains(mx, my)) {
                playUiClick();
                if (guideAction == GuideAction.REFRESH) {
                    triggerRefresh();
                } else if (guideAction == GuideAction.RETRY_SELECTED) {
                    retrySelectedRecord();
                }
                return true;
            }

            int areaX = leftX + PANEL_PAD;
            int areaY = panelY + PANEL_PAD;
            int areaH = listAreaH();
            if (maxListScroll > 0) {
                int lsbX = leftX + leftW - PANEL_PAD - SCROLL_RAIL_W + 1;
                SleeperModalChrome.Rect leftRail = new SleeperModalChrome.Rect(lsbX, areaY, SCROLL_RAIL_W, areaH);
                if (listScroll.mouseClickedTrack(mx, my, leftRail, false, areaH, listContentHeight())) {
                    draggingListScroll = true;
                    lastSyncedListOffset = Math.round(listScroll.offset());
                    listScrollOffset = lastSyncedListOffset;
                    return true;
                }
            }

            int cardW = Math.max(60, leftW - PANEL_PAD * 2 - (maxListScroll > 0 ? SCROLL_GUTTER_W : 0));
            if (total() > 0 && isInRect((int) mx, (int) my, areaX, areaY, cardW, areaH)) {
                double relY = my - areaY + listScroll.offset();
                int pitch = stubCardH + CARD_SPACING;
                int index = (int) Math.floor(relY / pitch);
                double inCardY = relY - index * pitch;
                if (index >= 0 && index < total() && inCardY <= stubCardH) {
                    selectIndex(index);
                    playUiClick();
                }
                return true;
            }

            if (maxDetailScroll > 0) {
                int rsbX = rightX + rightW - PANEL_PAD - SCROLL_RAIL_W + 1;
                int vpY = panelY + verdictH + PANEL_PAD;
                int vpH = detailContentH();
                SleeperModalChrome.Rect rightRail = new SleeperModalChrome.Rect(rsbX, vpY, SCROLL_RAIL_W, vpH);
                if (detailScroll.mouseClickedTrack(mx, my, rightRail, false, vpH, dossierTotalHeight)) {
                    draggingDetailScroll = true;
                    lastSyncedDetailOffset = Math.round(detailScroll.offset());
                    detailScrollOffset = lastSyncedDetailOffset;
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (draggingListScroll && maxListScroll > 0) {
            int areaY = panelY + PANEL_PAD;
            int areaH = listAreaH();
            int lsbX = leftX + leftW - PANEL_PAD - SCROLL_RAIL_W + 1;
            SleeperModalChrome.Rect leftRail = new SleeperModalChrome.Rect(lsbX, areaY, SCROLL_RAIL_W, areaH);
            if (listScroll.mouseDraggedTrack(mx, my, leftRail, false, areaH, listContentHeight())) {
                lastSyncedListOffset = Math.round(listScroll.offset());
                listScrollOffset = lastSyncedListOffset;
                return true;
            }
        }
        if (draggingDetailScroll && maxDetailScroll > 0) {
            int vpY = panelY + verdictH + PANEL_PAD;
            int vpH = detailContentH();
            int rsbX = rightX + rightW - PANEL_PAD - SCROLL_RAIL_W + 1;
            SleeperModalChrome.Rect rightRail = new SleeperModalChrome.Rect(rsbX, vpY, SCROLL_RAIL_W, vpH);
            if (detailScroll.mouseDraggedTrack(mx, my, rightRail, false, vpH, dossierTotalHeight)) {
                lastSyncedDetailOffset = Math.round(detailScroll.offset());
                detailScrollOffset = lastSyncedDetailOffset;
                return true;
            }
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        draggingListScroll = false;
        draggingDetailScroll = false;
        listScroll.mouseReleased();
        detailScroll.mouseReleased();
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        long now = Util.getMillis();
        boolean lowMotion = SleeperModalChrome.isLowMotion();
        if (mx >= leftX && mx < leftX + leftW && my >= panelY && my < panelY + panelH) {
            if (listScroll.scrollBy(scrollY, (stubCardH + CARD_SPACING) * 0.9f, maxListScroll, now)) {
                if (lowMotion) {
                    listScroll.update(now, maxListScroll, true, 0.0f);
                }
                lastSyncedListOffset = Math.round(listScroll.offset());
                listScrollOffset = lastSyncedListOffset;
            }
            return true;
        }
        if (mx >= rightX && mx < rightX + rightW && my >= panelY && my < panelY + panelH) {
            if (detailScroll.scrollBy(scrollY, (font.lineHeight + 3) * 3.0f, maxDetailScroll, now)) {
                if (lowMotion) {
                    detailScroll.update(now, maxDetailScroll, true, 0.0f);
                }
                lastSyncedDetailOffset = Math.round(detailScroll.offset());
                detailScrollOffset = lastSyncedDetailOffset;
            }
            return true;
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (SleeperModalChrome.handleGlobalHotkeys(keyCode)) {
            return true;
        }
        if ((keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_DOWN) && total() > 0) {
            int base = selectedIndex < 0 ? 0 : selectedIndex;
            int next = Mth.clamp(base + (keyCode == GLFW.GLFW_KEY_UP ? -1 : 1), 0, total() - 1);
            if (next != selectedIndex) {
                selectIndex(next);
                playUiClick();
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_PAGE_UP || keyCode == GLFW.GLFW_KEY_PAGE_DOWN) {
            if (maxDetailScroll > 0) {
                float delta = (keyCode == GLFW.GLFW_KEY_PAGE_UP ? 1.0f : -1.0f);
                detailScroll.scrollBy(delta, Math.max(40.0f, detailContentH() * 0.8f), maxDetailScroll, Util.getMillis());
                if (SleeperModalChrome.isLowMotion()) {
                    detailScroll.update(Util.getMillis(), maxDetailScroll, true, 0.0f);
                }
                lastSyncedDetailOffset = Math.round(detailScroll.offset());
                detailScrollOffset = lastSyncedDetailOffset;
                return true;
            }
        }
        if (keyCode == GLFW.GLFW_KEY_R) {
            playUiClick();
            triggerRefresh();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void playUiClick() {
        if (this.minecraft != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
        }
    }

    private static boolean isInRect(int px, int py, int x, int y, int w, int h) {
        return px >= x && px < x + w && py >= y && py < y + h;
    }
}

