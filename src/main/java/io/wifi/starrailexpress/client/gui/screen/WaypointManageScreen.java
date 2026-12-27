// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.ScrollController;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.SleeperButton;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.gui.screen.WaypointHUD.WaypointMarker;
import io.wifi.starrailexpress.network.packet.WaypointDeleteC2SPayload;
import io.wifi.utils.client.betterrender.OptimizedTextRenderer;
import net.exmo.sre.record.client.VoyageLedgerArt;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * 「车厢巡检路径信标台账 (Carriage Inspection Waypoint Ledger)」
 *
 * <p>100% 本地化键值驱动（零硬编码中文字面量），统一于 {@link SleeperModalChrome} 午夜摩洛哥皮革与双层拉丝黄铜主匣体；
 * 支持可折叠车厢路线分组标题栏（配整组清理微钮，滚动条可见时自动内缩 {@code -4px} 留出 {@code 6px} 深色绒布呼吸沟槽）、
 * HSL 保色相信标宝石色标、固定宽等宽数字坐标 {@code (x, y, z)}、实时欧氏距离徽签 {@code 14m}，以及空状态程序化八芒古铜罗盘玫瑰暗纹。</p>
 */
@Environment(EnvType.CLIENT)
public class WaypointManageScreen extends Screen {

    public static final int GROUP_DELETE_BTN_W = 76;
    public static final int POINT_DELETE_BTN_W = 54;
    /** Extra right inset applied whenever {@code maxScroll > 0} so rows leave a 6px (>= 4px) velvet channel to the scrollbar. */
    public static final int SCROLLBAR_ROW_RIGHT_INSET = 4;

    public record WaypointLedgerLayout(
            Rect panel,
            Rect header,
            Rect closeBtn,
            Rect subtitleBar,
            Rect summaryBadge,
            Rect tray,
            Rect viewport,
            Rect scrollbarRail,
            Rect bottomCloseBtn,
            int rowHeight,
            int rowGap,
            int groupDeleteBtnW,
            int pointDeleteBtnW,
            boolean compact
    ) {
        public int rowPitch() {
            return rowHeight + rowGap;
        }

        public int contentHeight(int visibleEntryCount) {
            return visibleEntryCount <= 0 ? 0 : (visibleEntryCount * rowPitch() - rowGap);
        }

        public int maxScrollY(int visibleEntryCount) {
            return Math.max(0, contentHeight(visibleEntryCount) - viewport.h());
        }
    }

    private static final class LedgerEntry {
        final boolean groupHeader;
        final String path;
        final @Nullable String name;
        final @Nullable WaypointMarker marker;
        final int groupCount;
        final boolean collapsed;

        private LedgerEntry(
                boolean groupHeader,
                String path,
                @Nullable String name,
                @Nullable WaypointMarker marker,
                int groupCount,
                boolean collapsed
        ) {
            this.groupHeader = groupHeader;
            this.path = path;
            this.name = name;
            this.marker = marker;
            this.groupCount = groupCount;
            this.collapsed = collapsed;
        }

        static LedgerEntry forGroup(String path, int count, boolean collapsed) {
            return new LedgerEntry(true, path, null, null, count, collapsed);
        }

        static LedgerEntry forWaypoint(WaypointMarker marker) {
            return new LedgerEntry(false, marker.path, marker.name, marker, 0, false);
        }
    }

    private final List<LedgerEntry> entries = new ArrayList<>();
    private final Set<String> collapsedPaths = new HashSet<>();
    private final ModalTransition modalTransition = new ModalTransition();
    private final ScrollController scrollController = new ScrollController();

    private boolean transitionInitialized = false;
    private int totalRouteGroups = 0;
    private int totalWaypoints = 0;
    private int highlightedIndex = -1;

    private @Nullable WaypointLedgerLayout layout;
    private @Nullable SleeperButton closeLedgerButton;

    public WaypointManageScreen() {
        super(Component.translatable("screen.starrailexpress.waypoint_ledger.title"));
    }

    // ==================== 1. 纯函数双分辨率几何求解器与审计钩子 ====================

    public static WaypointLedgerLayout solveWaypointLedgerLayout(int screenW, int screenH) {
        boolean compact = screenH <= 290;
        boolean ultraCompact = screenH <= 250;

        int sideMargin = screenW <= 440 ? 10 : 12;
        int panelW = Math.min(screenW - sideMargin * 2, 408);
        int padX = 12;
        int innerW = panelW - padX * 2;

        int headerH = SleeperModalChrome.HEADER_HEIGHT;
        int topGap = compact ? 3 : 5;
        int subH = compact ? 13 : 15;
        int subGap = compact ? 3 : 4;
        int rowH = compact ? 19 : 22;
        int rowGap = compact ? 2 : 3;
        int pitch = rowH + rowGap;
        int trayPadV = compact ? 6 : 8;
        int footerGap = compact ? 4 : 5;
        int btnH = compact ? 17 : 18;
        int bottomPad = compact ? 5 : 6;

        int overhead = headerH + topGap + subH + subGap + trayPadV + footerGap + btnH + bottomPad;
        int safeTop = ultraCompact ? 10 : 18;
        int safeBottom = Math.max(safeTop + 120, screenH - 28);
        int availModalH = safeBottom - safeTop;
        int availViewportH = Math.max(pitch * 4 - rowGap, availModalH - overhead);
        int visibleRowCap = Mth.clamp((availViewportH + rowGap) / pitch, 4, compact ? 6 : 8);

        int viewportH = visibleRowCap * pitch - rowGap;
        int trayH = viewportH + trayPadV;
        int panelH = overhead + viewportH;

        int panelX = (screenW - panelW) / 2;
        int panelY = safeTop + Math.max(0, (availModalH - panelH) / 2);
        if (panelY + panelH > safeBottom) {
            panelY = Math.max(6, safeBottom - panelH);
        }

        Rect panel = new Rect(panelX, panelY, panelW, panelH);
        Rect header = new Rect(panelX, panelY, panelW, headerH);
        Rect closeBtn = new Rect(panelX + panelW - 22, panelY + 5, 16, 16);

        int cursorY = panelY + headerH + topGap;
        int summaryW = compact ? 114 : 124;
        Rect subtitleBar = new Rect(panelX + padX, cursorY, Math.max(120, innerW - summaryW - 6), subH);
        Rect summaryBadge = new Rect(panelX + panelW - padX - summaryW, cursorY, summaryW, subH);
        cursorY += subH + subGap;

        Rect tray = new Rect(panelX + padX, cursorY, innerW, trayH);
        int trayInsetY = trayPadV / 2;
        Rect viewport = new Rect(tray.x() + 4, tray.y() + trayInsetY, tray.w() - 11, viewportH);
        Rect scrollbarRail = new Rect(tray.right() - 5, viewport.y() + 1, 3, Math.max(16, viewport.h() - 2));
        cursorY += trayH + footerGap;

        int closeBtnW = 114;
        Rect bottomCloseBtn = new Rect(panelX + (panelW - closeBtnW) / 2, cursorY, closeBtnW, btnH);

        return new WaypointLedgerLayout(
                panel, header, closeBtn, subtitleBar, summaryBadge,
                tray, viewport, scrollbarRail, bottomCloseBtn,
                rowH, rowGap, GROUP_DELETE_BTN_W, POINT_DELETE_BTN_W, compact
        );
    }

    /**
     * [R05-D4c] Computes the active row width for group headers and waypoint items:
     * whenever {@code maxScroll > 0} (vertical fine-brass scrollbar visible), insets the right edge
     * by {@code -4px} so {@code scrollbarRail.x() - rowRight == 6px >= 4px} dark velvet breathing channel.
     */
    public static int computeLedgerRowWidth(WaypointLedgerLayout ll, int maxScroll) {
        return maxScroll > 0
                ? Math.max(120, ll.viewport().w() - SCROLLBAR_ROW_RIGHT_INSET)
                : ll.viewport().w();
    }

    public ModalTransition modalTransition() {
        return modalTransition;
    }

    public void seekModalTransitionForAudit(float normalizedPhase, boolean exiting) {
        SleeperModalChrome.registerActiveTransition(modalTransition);
        modalTransition.seekForAudit(normalizedPhase, exiting);
    }

    public static void clearAuditSeek() {
        SleeperModalChrome.clearAuditSeek();
    }

    public static void clearModalAuditSeek() {
        SleeperModalChrome.clearAuditSeek();
    }

    public static void clearAuditOverrides() {
        SleeperModalChrome.clearAuditSeek();
    }

    // ==================== 2. Screen 生命周期与数据构建 ====================

    @Override
    protected void init() {
        super.init();
        OptimizedTextRenderer.INSTANCE.markTickDirty();
        if (!transitionInitialized) {
            transitionInitialized = true;
            if (!modalTransition.isAuditFrozen()) {
                modalTransition.open(SleeperModalChrome.isLowMotion());
            }
        }
        SleeperModalChrome.registerActiveTransition(modalTransition);

        this.clearWidgets();
        this.layout = solveWaypointLedgerLayout(this.width, this.height);
        rebuildEntries();

        Rect cb = this.layout.bottomCloseBtn();
        this.closeLedgerButton = new SleeperButton(
                cb.x(), cb.y(), cb.w(), cb.h(),
                Component.translatable("screen.starrailexpress.waypoint_ledger.close"),
                true,
                btn -> {
                    playClickSound();
                    requestClose();
                }
        );
        this.addWidget(this.closeLedgerButton);
    }

    private void rebuildEntries() {
        this.entries.clear();
        Map<String, List<WaypointMarker>> byPath = new TreeMap<>();
        for (WaypointMarker m : WaypointHUD.getWaypoints()) {
            String pathKey = m.path != null ? m.path : "default";
            byPath.computeIfAbsent(pathKey, k -> new ArrayList<>()).add(m);
        }
        this.totalRouteGroups = byPath.size();
        int wpTotal = 0;
        for (Map.Entry<String, List<WaypointMarker>> group : byPath.entrySet()) {
            String path = group.getKey();
            List<WaypointMarker> list = group.getValue();
            wpTotal += list.size();
            boolean isCollapsed = this.collapsedPaths.contains(path);
            this.entries.add(LedgerEntry.forGroup(path, list.size(), isCollapsed));
            if (!isCollapsed) {
                list.sort(Comparator.comparing(m -> m.name != null ? m.name : ""));
                for (WaypointMarker m : list) {
                    this.entries.add(LedgerEntry.forWaypoint(m));
                }
            }
        }
        this.totalWaypoints = wpTotal;
        if (this.entries.isEmpty()) {
            this.highlightedIndex = -1;
        } else if (this.highlightedIndex >= this.entries.size()) {
            this.highlightedIndex = this.entries.size() - 1;
        }
        if (this.layout != null) {
            this.scrollController.clampToMax(this.layout.maxScrollY(this.entries.size()));
        }
    }

    private void deleteEntireGroup(String path) {
        playClickSound();
        dispatchDeletePayload(new WaypointDeleteC2SPayload(path, "", true));
        WaypointHUD.removePath(path);
        this.collapsedPaths.remove(path);
        rebuildEntries();
    }

    private void deleteSingleWaypoint(String path, String name) {
        playClickSound();
        dispatchDeletePayload(new WaypointDeleteC2SPayload(path, name, false));
        WaypointHUD.removeWaypoint(path, name);
        rebuildEntries();
    }

    private void dispatchDeletePayload(WaypointDeleteC2SPayload payload) {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getConnection() != null && ClientPlayNetworking.canSend(WaypointDeleteC2SPayload.ID)) {
                ClientPlayNetworking.send(payload);
            }
        } catch (Throwable ignored) {
        }
    }

    private void toggleGroupCollapsed(String path) {
        playClickSound();
        if (this.collapsedPaths.contains(path)) {
            this.collapsedPaths.remove(path);
        } else {
            this.collapsedPaths.add(path);
        }
        rebuildEntries();
    }

    private void playClickSound() {
        if (this.minecraft != null && this.minecraft.getSoundManager() != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
        }
    }

    private void requestClose() {
        setFocused(null);
        if (SleeperModalChrome.isMotionDisabled() || this.minecraft == null) {
            onClose();
            return;
        }
        if (modalTransition.isClosing()) {
            modalTransition.forceFinishClose();
            return;
        }
        modalTransition.beginClose(this::onClose, false);
    }

    @Override
    public void onClose() {
        OptimizedTextRenderer.INSTANCE.markTickDirty();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ==================== 3. 渲染管线（零 1.21 高斯模糊，零硬编码文字） ====================

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // 严格留空：使用 SleeperModalChrome.drawBackdrop 防色带暗幕替代 1.21 高斯模糊
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        WaypointLedgerLayout ll = this.layout;
        if (ll == null) {
            return;
        }

        long nowMs = Util.getMillis();
        boolean lowMotion = SleeperModalChrome.isLowMotion();
        modalTransition.update(nowMs, lowMotion);
        int maxScroll = ll.maxScrollY(this.entries.size());
        scrollController.update(nowMs, maxScroll, lowMotion || modalTransition.isAuditFrozen(), 0.0f);

        SleeperModalChrome.drawBackdrop(g, this.width, this.height, modalTransition);
        if (modalTransition.alpha() <= 0.004f) {
            return;
        }

        SleeperModalChrome.beginModalContent(g, modalTransition);
        try {
            SleeperModalChrome.drawModalFrame(
                    g, this.font, ll.panel(), ll.closeBtn(), this.title, false, mouseX, mouseY
            );

            drawTopSummaryRibbon(g, ll);
            drawLedgerTray(g, ll, maxScroll, mouseX, mouseY);

            if (this.closeLedgerButton != null) {
                this.closeLedgerButton.render(g, mouseX, mouseY, partialTick);
            }
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }

    private void drawTopSummaryRibbon(GuiGraphics g, WaypointLedgerLayout ll) {
        Rect sub = ll.subtitleBar();
        TrainHudChrome.drawMicroDiamond(
                g, sub.x() + 5, sub.y() + sub.h() / 2,
                NocturnalUiMotion.modulateArgb(SleeperModalChrome.BRASS)
        );
        String subtitle = SleeperModalChrome.truncatePlain(
                this.font,
                TrainHudChrome.cleanPlainText(Component.translatable("screen.starrailexpress.waypoint_ledger.subtitle")),
                Math.max(40, sub.w() - 14)
        );
        NocturnalUiMotion.drawSafeString(
                g, this.font, subtitle,
                sub.x() + 12,
                sub.y() + (sub.h() - 8) / 2,
                SleeperModalChrome.TEXT_SECONDARY,
                false
        );

        Rect badge = ll.summaryBadge();
        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(badge.x(), badge.y(), badge.w(), badge.h(), 2.2f, 0xE0131F3A, 0xEC0B1325);
        geo.strokeChamferOctagonRing(
                badge.x(), badge.y(), badge.w(), badge.h(),
                2.2f, 0.78f, 0x88D0A658, 0x728A6A35, 0x5547371F
        );
        geo.end();

        String summary = SleeperModalChrome.truncatePlain(
                this.font,
                TrainHudChrome.cleanPlainText(Component.translatable(
                        "screen.starrailexpress.waypoint_ledger.summary",
                        String.valueOf(this.totalRouteGroups),
                        String.valueOf(this.totalWaypoints)
                )),
                Math.max(24, badge.w() - 10)
        );
        NocturnalUiMotion.drawSafeString(
                g, this.font, summary,
                badge.x() + (badge.w() - this.font.width(summary)) / 2,
                badge.y() + (badge.h() - 8) / 2,
                SleeperModalChrome.BRASS_HI,
                false
        );
    }

    private void drawLedgerTray(GuiGraphics g, WaypointLedgerLayout ll, int maxScroll, int mouseX, int mouseY) {
        SleeperModalChrome.drawRecessedTray(g, ll.tray());
        Rect vp = ll.viewport();

        if (this.entries.isEmpty()) {
            drawEmptyCompassRoseWatermark(g, vp);
            return;
        }

        float scrollY = this.scrollController.offset();
        int pitch = ll.rowPitch();
        int rowW = computeLedgerRowWidth(ll, maxScroll);
        int firstVis = Math.max(0, (int) Math.floor(scrollY / pitch));
        Vec3 playerPos = (this.minecraft != null && this.minecraft.player != null)
                ? this.minecraft.player.position()
                : null;

        SleeperModalChrome.enableModalScissor(g, vp.x(), vp.y(), vp.right(), vp.bottom());
        try {
            int staggerOrder = 0;
            for (int i = firstVis; i < this.entries.size(); i++) {
                int rowY = Math.round(vp.y() + i * pitch - scrollY);
                if (rowY >= vp.bottom()) {
                    break;
                }
                if (rowY + ll.rowHeight() <= vp.y()) {
                    continue;
                }
                LedgerEntry entry = this.entries.get(i);
                Rect rowRect = new Rect(vp.x(), rowY, rowW, ll.rowHeight());
                boolean inVpMouse = vp.contains(mouseX, mouseY) && !modalTransition.isClosing();
                boolean rowHov = inVpMouse && rowRect.contains(mouseX, mouseY);
                boolean kbFocus = i == this.highlightedIndex;
                int order = Math.min(8, staggerOrder++);

                if (entry.groupHeader) {
                    SleeperModalChrome.renderStaggeredCard(g, modalTransition, order, () ->
                            drawGroupHeaderRow(g, ll, rowRect, entry, rowHov, kbFocus, mouseX, mouseY));
                } else if (entry.marker != null) {
                    SleeperModalChrome.renderStaggeredCard(g, modalTransition, order, () ->
                            drawWaypointItemRow(g, ll, rowRect, entry.marker, playerPos, rowHov, kbFocus, mouseX, mouseY));
                }
            }
        } finally {
            g.disableScissor();
        }

        if (maxScroll > 0) {
            Rect rail = ll.scrollbarRail();
            boolean railHov = !modalTransition.isClosing()
                    && (mouseX >= rail.x() - 4 && mouseX <= rail.right() + 4
                    && mouseY >= rail.y() && mouseY <= rail.bottom());
            VoyageLedgerArt.drawFineBrassScrollbar(
                    g, rail.x(), rail.y(), rail.h(),
                    scrollY, maxScroll, ll.contentHeight(this.entries.size()), railHov
            );
        }
    }

    private Rect groupDeleteRect(WaypointLedgerLayout ll, Rect rowRect) {
        int btnH = Math.max(14, rowRect.h() - 4);
        return new Rect(
                rowRect.right() - 4 - ll.groupDeleteBtnW(),
                rowRect.y() + (rowRect.h() - btnH) / 2,
                ll.groupDeleteBtnW(),
                btnH
        );
    }

    private Rect pointDeleteRect(WaypointLedgerLayout ll, Rect rowRect) {
        int btnH = Math.max(14, rowRect.h() - 4);
        return new Rect(
                rowRect.right() - 4 - ll.pointDeleteBtnW(),
                rowRect.y() + (rowRect.h() - btnH) / 2,
                ll.pointDeleteBtnW(),
                btnH
        );
    }

    private void drawGroupHeaderRow(
            GuiGraphics g,
            WaypointLedgerLayout ll,
            Rect rowRect,
            LedgerEntry entry,
            boolean rowHov,
            boolean kbFocus,
            int mouseX,
            int mouseY
    ) {
        Rect delBtn = groupDeleteRect(ll, rowRect);
        boolean delHov = rowHov && delBtn.contains(mouseX, mouseY);
        boolean barHov = (rowHov && !delHov) || kbFocus;

        int rx = rowRect.x();
        int ry = rowRect.y();
        int rw = rowRect.w();
        int rh = rowRect.h();

        VectorBatch geo = VectorBatch.begin(g);
        int bgTop = barHov ? 0xEE22355E : 0xE2182646;
        int bgBot = barHov ? 0xF415223F : 0xEC0F1930;
        int bdrTop = barHov ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.BRASS;
        int bdrBot = barHov ? SleeperModalChrome.BRASS : SleeperModalChrome.BRASS_DIM;
        geo.fillChamferGradientOctagon(rx, ry, rw, rh, 2.5f, bgTop, bgBot);
        geo.rect(rx + 3.0f, ry + 0.9f, rx + rw - 3.0f, ry + 1.65f, 0x36F4D894);
        geo.strokeChamferOctagonRing(rx, ry, rw, rh, 2.5f, barHov ? 1.0f : 0.85f, bdrTop, bdrTop, bdrBot);

        // Vector collapse/expand chevron
        float chX = rx + 9.0f;
        float chY = ry + rh * 0.5f;
        int chCol = barHov ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.BRASS;
        if (entry.collapsed) {
            geo.line(chX - 1.6f, chY - 2.6f, chX + 1.6f, chY, 1.10f, chCol);
            geo.line(chX + 1.6f, chY, chX - 1.6f, chY + 2.6f, 1.10f, chCol);
        } else {
            geo.line(chX - 2.6f, chY - 1.3f, chX, chY + 1.6f, 1.10f, chCol);
            geo.line(chX, chY + 1.6f, chX + 2.6f, chY - 1.3f, 1.10f, chCol);
        }

        // Brass route diamond emblem
        float dmX = rx + 19.5f;
        geo.hollowDiamond(dmX, chY, 3.4f, 3.4f, 0.78f, SleeperModalChrome.BRASS_HI);
        geo.diamond(dmX, chY, 1.4f, 1.4f, SleeperModalChrome.BRASS);

        // Chamfered Garnet-Brass [删整组] button
        appendGarnetDeleteButton(geo, delBtn, delHov);

        // Beacon count pill ("2 处信标")
        String countStr = TrainHudChrome.cleanPlainText(Component.translatable(
                "screen.starrailexpress.waypoint_ledger.group_count",
                String.valueOf(entry.groupCount)
        ));
        int countTextW = this.font.width(countStr);
        int pillW = countTextW + 12;
        int pillH = Math.max(12, rh - 7);
        int pillX = delBtn.x() - 7 - pillW;
        int pillY = ry + (rh - pillH) / 2;
        boolean showCountPill = pillX >= rx + 110;
        if (showCountPill) {
            geo.fillChamferOctagon(pillX, pillY, pillW, pillH, 1.8f, 0xCC091020);
            geo.strokeChamferOctagonRing(pillX, pillY, pillW, pillH, 1.8f, 0.70f, 0x778A6A35, 0x668A6A35, 0x4447371F);
        }
        geo.end();

        int maxRouteW = Math.max(48, (showCountPill ? pillX : delBtn.x()) - 8 - (rx + 27));
        String routeTitle = SleeperModalChrome.truncatePlain(this.font, entry.path + "/", maxRouteW);
        NocturnalUiMotion.drawSafeString(
                g, this.font, routeTitle,
                rx + 27,
                ry + (rh - 8) / 2,
                SleeperModalChrome.BRASS_HI,
                true
        );

        if (showCountPill) {
            NocturnalUiMotion.drawSafeString(
                    g, this.font, countStr,
                    pillX + (pillW - countTextW) / 2,
                    pillY + (pillH - 8) / 2,
                    SleeperModalChrome.TEXT_SECONDARY,
                    false
            );
        }

        drawGarnetButtonLabel(
                g, delBtn,
                Component.translatable("screen.starrailexpress.waypoint_ledger.delete_group"),
                delHov
        );
    }

    private void drawWaypointItemRow(
            GuiGraphics g,
            WaypointLedgerLayout ll,
            Rect rowRect,
            WaypointMarker marker,
            @Nullable Vec3 playerPos,
            boolean rowHov,
            boolean kbFocus,
            int mouseX,
            int mouseY
    ) {
        Rect delBtn = pointDeleteRect(ll, rowRect);
        boolean delHov = rowHov && delBtn.contains(mouseX, mouseY);
        boolean cardHov = (rowHov && !delHov) || kbFocus;

        int indent = 8;
        int rx = rowRect.x() + indent;
        int ry = rowRect.y();
        int rw = rowRect.w() - indent;
        int rh = rowRect.h();

        int rawRgb = marker.color != null ? marker.color.getRGB() : 0xFFE0A445;
        int liftedJewel = NocturnalUiMotion.liftColorHsl(rawRgb, 0.56f, 0.60f, 0.88f);

        VectorBatch geo = VectorBatch.begin(g);
        float threadX = rowRect.x() + 3.5f;
        geo.line(threadX, ry - 1.0f, threadX, ry + rh + 1.0f, 0.85f, 0x558A6A35);
        geo.line(threadX, ry + rh * 0.5f, rx, ry + rh * 0.5f, 0.75f, 0x668A6A35);

        int bgTop = cardHov ? 0xE2182849 : 0xC80C1426;
        int bgBot = cardHov ? 0xEC0F1A33 : 0xD6070C18;
        int bdr = cardHov ? SleeperModalChrome.BRASS_HI : 0x5C8A6A35;
        geo.fillChamferGradientOctagon(rx, ry, rw, rh, 2.2f, bgTop, bgBot);
        geo.strokeChamferOctagonRing(rx, ry, rw, rh, 2.2f, cardHov ? 0.92f : 0.75f, bdr, bdr, 0x4447371F);

        float swSize = ll.compact() ? 10.0f : 11.0f;
        float swX = rx + 6.0f;
        float swY = ry + (rh - swSize) * 0.5f;
        int jewelDark = TrainHudChrome.lerpColor(liftedJewel, 0xFF050811, 0.36f);
        geo.fillChamferOctagon(swX - 1.0f, swY - 1.0f, swSize + 2.0f, swSize + 2.0f, 2.0f, 0xD8050811);
        geo.fillChamferGradientOctagon(swX, swY, swSize, swSize, 1.8f, liftedJewel, jewelDark);
        geo.strokeChamferOctagonRing(
                swX, swY, swSize, swSize,
                1.8f, 0.78f,
                SleeperModalChrome.BRASS_HI, SleeperModalChrome.BRASS, 0x6647371F
        );
        geo.diamond(swX + swSize * 0.36f, swY + swSize * 0.36f, 1.3f, 1.3f, 0xCCFFFFFF);

        appendGarnetDeleteButton(geo, delBtn, delHov);

        int telemetryRight = delBtn.x() - 7;
        String distText = null;
        int distPillX = telemetryRight;
        int distPillW = 0;
        int distPillH = Math.max(12, rh - 7);
        int distPillY = ry + (rh - distPillH) / 2;
        if (playerPos != null && marker.pos != null) {
            long meters = Math.round(playerPos.distanceTo(Vec3.atCenterOf(marker.pos)));
            distText = meters + "m";
            int distMonoW = NocturnalUiMotion.monospaceWidth(this.font, distText);
            distPillW = distMonoW + 10;
            distPillX = telemetryRight - distPillW;
            geo.fillChamferOctagon(distPillX, distPillY, distPillW, distPillH, 1.8f, 0xD8080F1E);
            geo.strokeChamferOctagonRing(
                    distPillX, distPillY, distPillW, distPillH,
                    1.8f, 0.70f,
                    TrainHudChrome.withFixedAlpha(liftedJewel, 0x88),
                    0x668A6A35,
                    0x4447371F
            );
            telemetryRight = distPillX - 6;
        }
        geo.end();

        if (distText != null) {
            int distMonoW = NocturnalUiMotion.monospaceWidth(this.font, distText);
            NocturnalUiMotion.drawMonospaceString(
                    g, this.font, distText,
                    distPillX + (distPillW - distMonoW) / 2,
                    distPillY + (distPillH - 8) / 2,
                    SleeperModalChrome.TEXT_CHAMPAGNE,
                    false
            );
        }

        String coordStr = marker.pos != null
                ? ("(" + marker.pos.getX() + ", " + marker.pos.getY() + ", " + marker.pos.getZ() + ")")
                : "(0, 0, 0)";
        int coordW = NocturnalUiMotion.monospaceWidth(this.font, coordStr);
        int coordX = telemetryRight - coordW;
        int nameX = rx + 22;
        int textY = ry + (rh - 8) / 2;

        if (coordX >= nameX + 54) {
            NocturnalUiMotion.drawMonospaceString(
                    g, this.font, coordStr,
                    coordX, textY,
                    VoyageLedgerArt.TEXT_SILVER_BLUE,
                    false
            );
            telemetryRight = coordX - 8;
        }

        String rawName = marker.name != null ? TrainHudChrome.cleanPlainText(Component.literal(marker.name)) : "";
        String shownName = SleeperModalChrome.truncatePlain(this.font, rawName, Math.max(36, telemetryRight - nameX));
        NocturnalUiMotion.drawSafeString(
                g, this.font, shownName,
                nameX, textY,
                cardHov ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_CHAMPAGNE,
                true
        );

        drawGarnetButtonLabel(
                g, delBtn,
                Component.translatable("screen.starrailexpress.waypoint_ledger.delete_point"),
                delHov
        );
    }

    private static void appendGarnetDeleteButton(VectorBatch geo, Rect btn, boolean hovered) {
        int top = hovered ? 0xF0541E28 : 0xE22A1219;
        int bot = hovered ? 0xF6361118 : 0xEA190A10;
        int bdrTop = hovered ? 0xFFFFB2A8 : 0xCCBA4E58;
        int bdrBot = hovered ? 0xCC8F353F : 0x88682028;
        geo.fillChamferGradientOctagon(btn.x(), btn.y(), btn.w(), btn.h(), 2.2f, top, bot);
        geo.strokeChamferOctagonRing(btn.x(), btn.y(), btn.w(), btn.h(), 2.2f,
                hovered ? 0.95f : 0.78f, bdrTop, bdrTop, bdrBot);
    }

    private void drawGarnetButtonLabel(GuiGraphics g, Rect btn, Component comp, boolean hovered) {
        String label = SleeperModalChrome.truncatePlain(
                this.font,
                TrainHudChrome.cleanPlainText(comp),
                Math.max(16, btn.w() - 8)
        );
        NocturnalUiMotion.drawSafeString(
                g, this.font, label,
                btn.x() + (btn.w() - this.font.width(label)) / 2,
                btn.y() + (btn.h() - 8) / 2,
                hovered ? SleeperModalChrome.TEXT_CHAMPAGNE : 0xFFF2C2C6,
                false
        );
    }

    /**
     * Draws a centered procedural 8-point antique-brass compass rose watermark + localized empty message.
     */
    private void drawEmptyCompassRoseWatermark(GuiGraphics g, Rect vp) {
        float cx = vp.x() + vp.w() * 0.5f;
        float cy = vp.y() + vp.h() * 0.5f - 14.0f;

        VectorBatch geo = VectorBatch.begin(g);
        int outerBrass = 0x728A6A35;
        int brightBrass = 0xB8D0A658;
        int hiBrass = 0xDCF4D894;
        int shadeBrass = 0x6647371F;

        geo.ring(cx, cy, 18.0f, 19.2f, 28, outerBrass);
        geo.ring(cx, cy, 12.8f, 13.6f, 24, 0x488A6A35);
        for (int deg = 0; deg < 360; deg += 30) {
            float rad = deg * Mth.DEG_TO_RAD;
            float c = Mth.cos(rad);
            float s = Mth.sin(rad);
            float r0 = (deg % 90 == 0) ? 19.6f : 18.6f;
            float r1 = (deg % 90 == 0) ? 23.0f : 21.0f;
            geo.line(cx + c * r0, cy + s * r0, cx + c * r1, cy + s * r1, 0.75f, outerBrass);
        }

        for (int i = 0; i < 4; i++) {
            float rad = (45.0f + i * 90.0f) * Mth.DEG_TO_RAD;
            float ux = Mth.cos(rad);
            float uy = Mth.sin(rad);
            float px = -uy;
            float py = ux;
            float len = 13.5f;
            float hw = 2.1f;
            geo.tri(cx, cy, brightBrass, cx + px * hw, cy + py * hw, brightBrass, cx + ux * len, cy + uy * len, brightBrass);
            geo.tri(cx, cy, shadeBrass, cx + ux * len, cy + uy * len, shadeBrass, cx - px * hw, cy - py * hw, shadeBrass);
        }

        for (int i = 0; i < 4; i++) {
            float rad = (i * 90.0f - 90.0f) * Mth.DEG_TO_RAD;
            float ux = Mth.cos(rad);
            float uy = Mth.sin(rad);
            float px = -uy;
            float py = ux;
            float len = (i == 0) ? 21.5f : 19.0f;
            float hw = 3.0f;
            int sunCol = (i == 0) ? hiBrass : brightBrass;
            geo.tri(cx, cy, sunCol, cx + px * hw, cy + py * hw, sunCol, cx + ux * len, cy + uy * len, sunCol);
            geo.tri(cx, cy, shadeBrass, cx + ux * len, cy + uy * len, shadeBrass, cx - px * hw, cy - py * hw, shadeBrass);
        }

        geo.disc(cx, cy, 3.6f, 12, 0xEE080D1A);
        geo.ring(cx, cy, 2.8f, 3.8f, 12, hiBrass);
        geo.diamond(cx, cy, 1.5f, 1.5f, hiBrass);
        geo.end();

        String emptyTitle = SleeperModalChrome.truncatePlain(
                this.font,
                TrainHudChrome.cleanPlainText(Component.translatable("screen.starrailexpress.waypoint_ledger.empty_title")),
                Math.max(80, vp.w() - 16)
        );
        String emptyHint = SleeperModalChrome.truncatePlain(
                this.font,
                TrainHudChrome.cleanPlainText(Component.translatable("screen.starrailexpress.waypoint_ledger.empty_hint")),
                Math.max(80, vp.w() - 16)
        );

        int titleY = Math.round(cy + 28.0f);
        NocturnalUiMotion.drawSafeString(
                g, this.font, emptyTitle,
                Math.round(cx - this.font.width(emptyTitle) * 0.5f),
                titleY,
                SleeperModalChrome.TEXT_CHAMPAGNE,
                false
        );
        NocturnalUiMotion.drawSafeString(
                g, this.font, emptyHint,
                Math.round(cx - this.font.width(emptyHint) * 0.5f),
                titleY + 12,
                SleeperModalChrome.TEXT_MUTED,
                false
        );
    }

    // ==================== 4. 鼠标、滚轮与键盘导航交互 ====================

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (modalTransition.isClosing()) {
            return true;
        }
        WaypointLedgerLayout ll = this.layout;
        if (ll != null && button == 0) {
            if (ll.closeBtn().contains(mx, my)) {
                playClickSound();
                requestClose();
                return true;
            }

            int maxScroll = ll.maxScrollY(this.entries.size());
            if (maxScroll > 0 && this.scrollController.mouseClickedTrack(
                    mx, my, ll.scrollbarRail(), false, ll.viewport().h(), ll.contentHeight(this.entries.size()))) {
                return true;
            }

            if (ll.viewport().contains(mx, my) && !this.entries.isEmpty()) {
                float scrollY = this.scrollController.offset();
                int pitch = ll.rowPitch();
                int rowW = computeLedgerRowWidth(ll, maxScroll);
                int idx = (int) Math.floor((my - ll.viewport().y() + scrollY) / pitch);
                if (idx >= 0 && idx < this.entries.size()) {
                    int rowTop = Math.round(ll.viewport().y() + idx * pitch - scrollY);
                    Rect rowRect = new Rect(ll.viewport().x(), rowTop, rowW, ll.rowHeight());
                    if (rowRect.contains(mx, my)) {
                        this.highlightedIndex = idx;
                        LedgerEntry entry = this.entries.get(idx);
                        if (entry.groupHeader) {
                            if (groupDeleteRect(ll, rowRect).contains(mx, my)) {
                                deleteEntireGroup(entry.path);
                            } else {
                                toggleGroupCollapsed(entry.path);
                            }
                            return true;
                        } else if (entry.name != null) {
                            if (pointDeleteRect(ll, rowRect).contains(mx, my)) {
                                deleteSingleWaypoint(entry.path, entry.name);
                                return true;
                            }
                        }
                    }
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        WaypointLedgerLayout ll = this.layout;
        if (ll != null && this.scrollController.mouseDraggedTrack(
                mx, my, ll.scrollbarRail(), false, ll.viewport().h(), ll.contentHeight(this.entries.size()))) {
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        this.scrollController.mouseReleased();
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        WaypointLedgerLayout ll = this.layout;
        if (ll != null && ll.tray().contains(mx, my)) {
            int maxScroll = ll.maxScrollY(this.entries.size());
            if (this.scrollController.scrollBy(scrollY, ll.rowPitch() * 1.35f, maxScroll, Util.getMillis())) {
                return true;
            }
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (SleeperModalChrome.handleGlobalHotkeys(keyCode)) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            requestClose();
            return true;
        }
        if (!(getFocused() instanceof SleeperButton) && !this.entries.isEmpty()) {
            if (keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_DOWN) {
                if (this.highlightedIndex < 0) {
                    this.highlightedIndex = 0;
                } else {
                    this.highlightedIndex = keyCode == GLFW.GLFW_KEY_UP
                            ? Math.max(0, this.highlightedIndex - 1)
                            : Math.min(this.entries.size() - 1, this.highlightedIndex + 1);
                }
                WaypointLedgerLayout ll = this.layout;
                if (ll != null) {
                    float start = this.highlightedIndex * ll.rowPitch();
                    this.scrollController.ensureVisible(
                            start, start + ll.rowHeight(), ll.viewport().h(), ll.maxScrollY(this.entries.size()));
                }
                return true;
            }
            if ((keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)
                    && this.highlightedIndex >= 0 && this.highlightedIndex < this.entries.size()) {
                LedgerEntry entry = this.entries.get(this.highlightedIndex);
                if (entry.groupHeader) {
                    toggleGroupCollapsed(entry.path);
                    return true;
                }
            }
            if ((keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_BACKSPACE)
                    && this.highlightedIndex >= 0 && this.highlightedIndex < this.entries.size()) {
                LedgerEntry entry = this.entries.get(this.highlightedIndex);
                if (entry.groupHeader) {
                    deleteEntireGroup(entry.path);
                } else if (entry.name != null) {
                    deleteSingleWaypoint(entry.path, entry.name);
                }
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
