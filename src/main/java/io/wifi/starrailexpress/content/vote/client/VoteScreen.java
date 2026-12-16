// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.vote.client;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.ScrollController;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.content.vote.ClientPlayerOption;
import io.wifi.starrailexpress.content.vote.VoteOption;
import io.wifi.starrailexpress.content.vote.network.VoteCastC2SPacket;
import io.wifi.starrailexpress.content.vote.network.VoteSyncS2CPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.ToIntFunction;

/**
 * 「列车紧急议事表决台 (Emergency Parlour Ballot Console)」
 *
 * <p>构建于 {@link SleeperModalChrome} 之上：IGN 抖动暗色底幕（零二次高斯模糊）、
 * 双层古董黄铜切角主匣、带 {@code >= 6px} 呼吸间隙的倒计时时计条、双边穿孔检票缺口乘员表决票卡、
 * 底部常驻黄铜弃票按钮（含实时票数铭牌）、{@code >= 4px} 丝绒滚轮隔离槽与 {@code 8px} 高不透明度天鹅绒滚轮边缘遮罩，
 * 完整适配 {@code 480x270}。</p>
 */
public class VoteScreen extends Screen {
    public static final int SCROLLBAR_VELVET_GAP_PX = 5;
    public static final int VELVET_FEATHER_PX = 14;
    public static final int VELVET_FEATHER_LIP_PX = 3;
    public static final int VELVET_FEATHER_GRADIENT_PX = 11;
    public static final int VELVET_FEATHER_SOLID = 0xFF070C16;
    public static final int VELVET_FEATHER_OPAQUE = 0xF6070C16;
    public static final int VELVET_FEATHER_CLEAR = 0x00070C16;
    public static final int CHRONOMETER_DIGIT_GAP_PX = 6;
    public static final int MIN_SCROLLBAR_THUMB_PX = 16;
    public static final int CANDIDATE_TALLY_GAP_PX = 6;
    private static final int ICON_SIZE = 16;

    public record BallotTextFit(
            String fittedName,
            int nameX,
            int nameWidth,
            int rightElementLeftX,
            int tallyX,
            int sealX,
            int gapPx
    ) {
    }

    public record BallotConsoleLayout(
            Rect panel,
            Rect header,
            Rect closeBtn,
            Rect chronoStrip,
            Rect tray,
            Rect viewport,
            Rect scrollbarRail,
            Rect footerDock,
            Rect abstainBtn,
            Rect confirmBtn,
            int columns,
            int cardW,
            int cardH,
            int gapX,
            int gapY,
            boolean compact
    ) {
        public int rowPitch() {
            return cardH + gapY;
        }

        public int contentHeight(int count) {
            if (count <= 0) {
                return 0;
            }
            int rows = (count + columns - 1) / columns;
            return rows * rowPitch() - gapY;
        }
    }

    private final ModalTransition modalTransition = SleeperModalChrome.newModalTransition();
    private final ScrollController scrollController = new ScrollController();
    private BallotConsoleLayout layout;

    private int tickCounter;
    private final List<WidgetButton> buttons = new ArrayList<>();
    private final List<Integer> abstainIndices = new ArrayList<>();
    private boolean hasVoted;
    private final Set<Integer> selectedIndices = new LinkedHashSet<>();
    private boolean multiSelectMode;
    private int maxSelect;
    private int maxSessionSeconds = 60;
    private float pendingAuditScrollFraction = -1.0f;

    public VoteScreen() {
        super(resolveTitle());
    }

    private static Component resolveTitle() {
        Component cached = ClientVoteCache.getTitle();
        if (cached == null || cached.getString().isBlank()) {
            return Component.translatable("screen.sre.vote.default_title");
        }
        return cached;
    }

    /**
     * Identifies abstain / skip / cancel ballot options so they render as a persistent chamfered brass button
     * in the left footer bar rather than occupying a scrollable grid row.
     */
    public static boolean isAbstainOption(@Nullable VoteOption opt) {
        if (opt == null || opt.isPlayer() || opt.isItem()) {
            return false;
        }
        String resId = opt.resultId();
        if (resId != null && !resId.isBlank()) {
            String lower = resId.trim().toLowerCase(Locale.ROOT);
            if ("inner.cancel".equals(lower)
                    || "inner.skip".equals(lower)
                    || "skip".equals(lower)
                    || "skip_ballot".equals(lower)
                    || "abstain".equals(lower)
                    || "cancel".equals(lower)
                    || lower.contains("skip")
                    || lower.contains("abstain")
                    || lower.contains("cancel")) {
                return true;
            }
        }
        if (opt instanceof VoteOption.TextOption && opt.display() != null) {
            String plain = TrainHudChrome.cleanPlainText(opt.display()).toLowerCase(Locale.ROOT);
            return plain.contains("弃票")
                    || plain.contains("跳过")
                    || plain.contains("暂缓表决")
                    || plain.contains("abstain")
                    || plain.contains("skip");
        }
        return false;
    }

    public static BallotConsoleLayout solveBallotLayout(int screenW, int screenH) {
        boolean compact = screenH <= 285 || screenW <= 500;
        int safeTop = compact ? 8 : 16;
        int safeBottom = Math.max(safeTop + 170, screenH - 28);

        int maxW = compact ? 436 : 472;
        int panelW = Math.max(280, Math.min(maxW, screenW - 20));
        int targetH = compact ? 228 : 284;
        int panelH = Math.max(182, Math.min(targetH, safeBottom - safeTop));

        int panelX = (screenW - panelW) / 2;
        int panelY = safeTop + Math.max(0, (safeBottom - safeTop - panelH) / 2);

        Rect panel = new Rect(panelX, panelY, panelW, panelH);
        Rect header = new Rect(panelX, panelY, panelW, SleeperModalChrome.HEADER_HEIGHT);
        Rect closeBtn = new Rect(panelX + panelW - 22, panelY + 5, 16, 16);

        int padX = compact ? 10 : 14;
        int chronoY = panelY + SleeperModalChrome.HEADER_HEIGHT + (compact ? 4 : 5);
        int chronoH = compact ? 16 : 18;
        Rect chronoStrip = new Rect(panelX + padX, chronoY, panelW - padX * 2, chronoH);

        int footerH = compact ? 20 : 22;
        int bottomPad = compact ? 6 : 8;
        int footerY = panelY + panelH - bottomPad - footerH;
        Rect footerDock = new Rect(panelX + padX, footerY, panelW - padX * 2, footerH);

        int trayY = chronoStrip.bottom() + (compact ? 4 : 5);
        int trayH = Math.max(64, footerY - (compact ? 5 : 6) - trayY);
        Rect tray = new Rect(panelX + padX, trayY, panelW - padX * 2, trayH);

        int railW = 3;
        Rect scrollbarRail = new Rect(tray.right() - 4 - railW, tray.y() + 4, railW, Math.max(20, tray.h() - 8));
        int vpX = tray.x() + 5;
        int vpW = Math.max(120, scrollbarRail.x() - SCROLLBAR_VELVET_GAP_PX - vpX);
        Rect viewport = new Rect(vpX, tray.y() + 4, vpW, Math.max(40, tray.h() - 8));

        int cols = vpW >= 340 ? 2 : 1;
        int gapX = compact ? 6 : 8;
        int gapY = compact ? 4 : 5;
        int cardW = cols == 2 ? ((vpW - gapX) / 2) : vpW;
        int cardH = compact ? 28 : 32;

        int confirmW = Math.min(126, (footerDock.w() - 12) / 2);
        int abstainW = Math.min(compact ? 174 : 196, Math.max(126, footerDock.w() - confirmW - 14));
        Rect abstainBtn = new Rect(footerDock.x(), footerDock.y(), abstainW, footerH);
        Rect confirmBtn = new Rect(footerDock.right() - confirmW, footerDock.y(), confirmW, footerH);

        return new BallotConsoleLayout(
                panel, header, closeBtn, chronoStrip, tray, viewport, scrollbarRail,
                footerDock, abstainBtn, confirmBtn, cols, cardW, cardH, gapX, gapY, compact
        );
    }

    public int gridCandidateCountForTest() {
        if (buttons.isEmpty() && abstainIndices.isEmpty() && !ClientVoteCache.getOptions().isEmpty()) {
            rebuildWidgets(false);
        }
        return buttons.size();
    }

    public boolean hasPersistentFooterAbstainForTest() {
        if (buttons.isEmpty() && abstainIndices.isEmpty() && !ClientVoteCache.getOptions().isEmpty()) {
            rebuildWidgets(false);
        }
        return !abstainIndices.isEmpty();
    }

    public void setAuditInitialScrollFraction(float fraction) {
        this.pendingAuditScrollFraction = Mth.clamp(fraction, 0.0f, 1.0f);
        if (this.layout != null) {
            int contentH = layout.contentHeight(buttons.size());
            float maxScroll = Math.max(0.0f, contentH - layout.viewport().h());
            if (maxScroll > 0.5f) {
                scrollController.snapTo(maxScroll * this.pendingAuditScrollFraction, maxScroll);
            }
        }
    }

    public float scrollOffsetForTest() {
        return scrollController.offset();
    }

    public float maxScrollForTest() {
        if (this.layout == null) {
            updateLayout();
        }
        if (buttons.isEmpty() && abstainIndices.isEmpty() && !ClientVoteCache.getOptions().isEmpty()) {
            rebuildWidgets(false);
        }
        return Math.max(0.0f, layout.contentHeight(buttons.size()) - layout.viewport().h());
    }

    public void simulateLayoutAndBuildForTest(int screenW, int screenH) {
        this.width = screenW;
        this.height = screenH;
        updateLayout();
        restoreStateFromCache();
        rebuildWidgets(true);
    }

    /**
     * Pure scrollbar thumb height solver guaranteeing {@code >= 14px} ({@code 16px}) minimum draggable height
     * even under 40+ candidate stress.
     */
    public static int computeScrollbarThumbHeight(int railHeight, int viewportHeight, int contentHeight) {
        if (railHeight <= 0) {
            return 0;
        }
        int minThumb = Math.min(railHeight, MIN_SCROLLBAR_THUMB_PX);
        int proportional = Math.round(railHeight * (viewportHeight / (float) Math.max(1, contentHeight)));
        return Math.min(railHeight, Math.max(minThumb, proportional));
    }

    /**
     * Pure ballot candidate row text solver guaranteeing {@code "..." } truncation and {@code >= 6px}
     * horizontal clearance before 2-digit vote tallies ({@code 18}) and wax-seal checkmarks ({@code ✓}).
     */
    public static BallotTextFit fitBallotCandidateText(
            @Nullable String rawName,
            int cardX,
            int cardW,
            boolean hasIcon,
            boolean showResults,
            int voteCount,
            boolean selected,
            ToIntFunction<String> widthFn,
            BiFunction<String, Integer, String> substrFn
    ) {
        int nameX = hasIcon ? (cardX + 8 + ICON_SIZE + 6) : (cardX + 10);
        int rightEdge = cardX + cardW - 8;
        int sealX = -1;
        int tallyX = -1;
        int rightLimit = rightEdge;

        if (selected) {
            int sw = widthFn.applyAsInt("✓");
            sealX = rightEdge - sw;
            rightLimit = sealX;
        }
        if (showResults) {
            String vStr = String.valueOf(voteCount);
            int vw = widthFn.applyAsInt(vStr);
            tallyX = (selected ? (sealX - 6) : rightEdge) - vw;
            rightLimit = tallyX;
        }

        int maxNameW = Math.max(0, rightLimit - CANDIDATE_TALLY_GAP_PX - nameX);
        String fitted = NocturnalUiMotion.ellipsizeThreeDots(rawName, maxNameW, widthFn, substrFn);
        int nw = widthFn.applyAsInt(fitted);
        int gap = rightLimit - (nameX + nw);
        return new BallotTextFit(fitted, nameX, nw, rightLimit, tallyX, sealX, gap);
    }

    @Override
    protected void init() {
        this.multiSelectMode = ClientVoteCache.getMaxSelectCount() > 1;
        this.maxSelect = Math.max(1, ClientVoteCache.getMaxSelectCount());
        int rem = ClientVoteCache.getRemainingSeconds();
        if (rem > 0) {
            this.maxSessionSeconds = Math.max(this.maxSessionSeconds, rem);
        }
        if (!ClientVoteCache.isAllowReVote() || !hasVoted) {
            selectedIndices.clear();
            hasVoted = false;
        }
        updateLayout();
        restoreStateFromCache();
        rebuildWidgets(true);
    }

    private void restoreStateFromCache() {
        this.hasVoted = ClientVoteCache.hasVoted();
        this.selectedIndices.clear();
        List<VoteOption> options = ClientVoteCache.getOptions();
        for (int idx : ClientVoteCache.getSelectedIndices()) {
            if (idx >= 0 && idx < options.size()) {
                this.selectedIndices.add(idx);
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        tickCounter++;
    }

    @Override
    public void resize(Minecraft minecraft, int width, int height) {
        super.resize(minecraft, width, height);
        updateLayout();
        rebuildWidgets(false);
    }

    private void updateLayout() {
        this.layout = solveBallotLayout(this.width > 0 ? this.width : 640, this.height > 0 ? this.height : 360);
    }

    public void updateData(VoteSyncS2CPacket packet) {
        restoreStateFromCache();
        rebuildWidgets(false);
    }

    public void rebuildWidgets() {
        rebuildWidgets(false);
    }

    public void rebuildWidgets(boolean init) {
        if (this.layout == null) {
            updateLayout();
        }
        buttons.clear();
        abstainIndices.clear();
        List<VoteOption> options = ClientVoteCache.getOptions();
        for (int i = 0; i < options.size(); i++) {
            VoteOption opt = options.get(i);
            if (abstainIndices.isEmpty() && isAbstainOption(opt)) {
                abstainIndices.add(i);
            } else {
                buttons.add(new WidgetButton(i));
            }
        }
        try {
            if (SREClientConfig.instance().autoSortVotes) {
                sortButtons();
            }
        } catch (Throwable ignored) {
        }
        int contentH = layout.contentHeight(buttons.size());
        float maxScroll = Math.max(0, contentH - layout.viewport().h());
        if (this.pendingAuditScrollFraction >= 0.0f && maxScroll > 0.5f) {
            scrollController.snapTo(maxScroll * this.pendingAuditScrollFraction, maxScroll);
        } else {
            scrollController.clampToMax(maxScroll);
        }
    }

    private void sortButtons() {
        Map<Integer, Integer> results = ClientVoteCache.getResults();
        boolean showResults = ClientVoteCache.isShowResults();
        if (!showResults) {
            return;
        }
        buttons.sort(Comparator.comparing((WidgetButton btn) -> !selectedIndices.contains(btn.optionIndex))
                .thenComparing((WidgetButton btn) -> -results.getOrDefault(btn.optionIndex, 0))
                .thenComparingInt(btn -> btn.optionIndex));
    }

    private int getRemainingSeconds() {
        return ClientVoteCache.getRemainingSeconds();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Strict no-op to eliminate 1.21 Gaussian double-blur.
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (this.layout == null) {
            updateLayout();
        }
        long nowMs = Util.getMillis();
        modalTransition.update(nowMs, SleeperModalChrome.isLowMotion());
        int contentH = layout.contentHeight(buttons.size());
        float maxScroll = Math.max(0.0f, contentH - layout.viewport().h());
        scrollController.update(nowMs, maxScroll, SleeperModalChrome.isLowMotion(), layout.rowPitch());

        SleeperModalChrome.drawBackdrop(g, this.width, this.height, modalTransition);
        SleeperModalChrome.beginModalContent(g, modalTransition);
        try {
            SleeperModalChrome.drawModalFrame(
                    g, this.font, layout.panel(), layout.closeBtn(), resolveTitle(), false, mouseX, mouseY
            );
            drawChronometerStrip(g);
            drawBallotTray(g, mouseX, mouseY, contentH, maxScroll);
            drawFooterDock(g, mouseX, mouseY);
            super.render(g, mouseX, mouseY, partialTick);
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
        renderOptionTooltip(g, mouseX, mouseY);
    }

    private void drawChronometerStrip(GuiGraphics g) {
        Rect strip = layout.chronoStrip();
        int sec = getRemainingSeconds();
        if (sec > maxSessionSeconds) {
            maxSessionSeconds = sec;
        }
        String digits = sec >= 0 ? formatTime(sec) : "--:--";
        int timerAccent = sec < 0
                ? SleeperModalChrome.BRASS_DIM
                : (sec <= 10 ? 0xFFE26666 : (sec <= 25 ? 0xFFE6BE6A : SleeperModalChrome.BRASS_HI));

        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(strip.x(), strip.y(), strip.w(), strip.h(), 2.5f, 0xCC070C18, 0xD80A1122);
        geo.strokeChamferOctagonRing(strip.x(), strip.y(), strip.w(), strip.h(), 2.5f, 0.8f,
                0x888A6A35, 0x668A6A35, SleeperModalChrome.BRASS_DARK);
        geo.end();

        // Left status summary
        String leftInfo;
        if (multiSelectMode) {
            leftInfo = TrainHudChrome.cleanPlainText(
                    Component.translatable("vote.multi_select_hint", maxSelect, selectedIndices.size()));
        } else if (hasVoted) {
            leftInfo = TrainHudChrome.cleanPlainText(Component.translatable("screen.sre.vote.cast_sealed"));
        } else {
            leftInfo = TrainHudChrome.cleanPlainText(Component.translatable("screen.sre.vote.select_prompt"));
        }

        int digitsW = this.font.width(digits);
        int digitsX = strip.right() - 8 - digitsW;
        int trackW = layout.compact() ? 58 : 84;
        int trackRight = digitsX - CHRONOMETER_DIGIT_GAP_PX;
        int trackLeft = Math.max(strip.x() + 90, trackRight - trackW);

        String fitInfo = SleeperModalChrome.truncatePlain(this.font, leftInfo, Math.max(36, trackLeft - strip.x() - 16));
        TrainHudChrome.drawMicroDiamond(g, strip.x() + 7, strip.y() + strip.h() / 2,
                hasVoted ? 0xFFD9645A : SleeperModalChrome.BRASS);
        NocturnalUiMotion.drawSafeString(
                g, this.font, fitInfo,
                strip.x() + 13, strip.y() + (strip.h() - 8) / 2,
                hasVoted ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_SECONDARY,
                false
        );

        // Chronometer track (strict >= 6px gap before monospace digits!)
        if (trackRight - trackLeft >= 24) {
            float ratio = sec < 0 ? 1.0f : Mth.clamp(sec / (float) Math.max(1, maxSessionSeconds), 0.0f, 1.0f);
            int th = 5;
            int ty = strip.y() + (strip.h() - th) / 2;
            int tw = trackRight - trackLeft;
            VectorBatch bar = VectorBatch.begin(g);
            bar.fillChamferOctagon(trackLeft, ty, tw, th, 1.5f, 0xEE04070F);
            int fillW = Math.round(tw * ratio);
            if (fillW >= 2) {
                bar.fillChamferGradientOctagon(trackLeft, ty, fillW, th, 1.5f, timerAccent, 0xFF7A5A28);
            }
            bar.strokeChamferOctagonRing(trackLeft, ty, tw, th, 1.5f, 0.7f, 0x888A6A35, 0x668A6A35, 0x4447371F);
            bar.end();
        }

        NocturnalUiMotion.drawSafeString(
                g, this.font, digits,
                digitsX, strip.y() + (strip.h() - 8) / 2,
                timerAccent, true
        );
    }

    private void drawBallotTray(GuiGraphics g, int mouseX, int mouseY, int contentH, float maxScroll) {
        Rect tray = layout.tray();
        Rect vp = layout.viewport();
        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(
                tray.x(), tray.y(), tray.w(), tray.h(), 3.0f,
                SleeperModalChrome.TRAY_BG_TOP, SleeperModalChrome.TRAY_BG_BOTTOM
        );
        geo.strokeChamferOctagonRing(
                tray.x(), tray.y(), tray.w(), tray.h(), 3.0f, 0.85f,
                0x44372B18, SleeperModalChrome.TRAY_BORDER, 0x66D0A658
        );
        geo.end();

        if (buttons.isEmpty()) {
            String empty = TrainHudChrome.cleanPlainText(Component.translatable("screen.sre.vote.empty"));
            NocturnalUiMotion.drawSafeString(
                    g, this.font, empty,
                    vp.x() + (vp.w() - this.font.width(empty)) / 2,
                    vp.y() + (vp.h() - 8) / 2,
                    SleeperModalChrome.TEXT_MUTED, false
            );
            return;
        }

        int scrollPx = Math.round(scrollController.offset());
        SleeperModalChrome.enableModalScissor(g, vp.x(), vp.y(), vp.right(), vp.bottom());
        try {
            for (int i = 0; i < buttons.size(); i++) {
                int col = i % layout.columns();
                int row = i / layout.columns();
                int cx = vp.x() + col * (layout.cardW() + layout.gapX());
                int cy = vp.y() + row * layout.rowPitch() - scrollPx;
                if (cy + layout.cardH() < vp.y() || cy > vp.bottom()) {
                    continue;
                }
                WidgetButton btn = buttons.get(i);
                boolean selected = selectedIndices.contains(btn.optionIndex);
                boolean hovered = vp.contains(mouseX, mouseY)
                        && mouseX >= cx && mouseX < cx + layout.cardW()
                        && mouseY >= cy && mouseY < cy + layout.cardH();
                final int drawOrder = i;
                SleeperModalChrome.renderStaggeredCard(
                        g, modalTransition, Math.min(drawOrder, 10),
                        () -> btn.renderTicket(g, cx, cy, layout.cardW(), layout.cardH(), selected, hovered)
                );
            }

            // 14px recessed velvet edge mask (3px solid 0xFF070C16 rim lip + 11px 0xF6070C16 -> 0x00070C16 feather)
            if (maxScroll > 0.5f) {
                g.flush();
                if (scrollController.offset() > 0.5f) {
                    g.fill(vp.x(), vp.y(), vp.right(), vp.y() + VELVET_FEATHER_LIP_PX, VELVET_FEATHER_SOLID);
                    g.fillGradient(
                            vp.x(), vp.y() + VELVET_FEATHER_LIP_PX,
                            vp.right(), vp.y() + VELVET_FEATHER_PX,
                            VELVET_FEATHER_OPAQUE, VELVET_FEATHER_CLEAR
                    );
                }
                if (scrollController.offset() < maxScroll - 0.5f) {
                    g.fillGradient(
                            vp.x(), vp.bottom() - VELVET_FEATHER_PX,
                            vp.right(), vp.bottom() - VELVET_FEATHER_LIP_PX,
                            VELVET_FEATHER_CLEAR, VELVET_FEATHER_OPAQUE
                    );
                    g.fill(vp.x(), vp.bottom() - VELVET_FEATHER_LIP_PX, vp.right(), vp.bottom(), VELVET_FEATHER_SOLID);
                }
                g.flush();
            }
        } finally {
            g.disableScissor();
        }

        if (maxScroll > 0.5f) {
            drawBrassScrollbar(g, layout.scrollbarRail(), vp.h(), contentH, scrollController.offset(), maxScroll);
        }
    }

    private void drawBrassScrollbar(GuiGraphics g, Rect rail, int vpH, int contentH, float offset, float maxScroll) {
        g.fill(rail.x(), rail.y(), rail.right(), rail.bottom(), 0x88050811);
        int thumbH = computeScrollbarThumbHeight(rail.h(), vpH, contentH);
        int travel = Math.max(1, rail.h() - thumbH);
        int thumbY = rail.y() + Math.round((offset / Math.max(1.0f, maxScroll)) * travel);
        g.fillGradient(rail.x(), thumbY, rail.right(), thumbY + thumbH,
                SleeperModalChrome.BRASS_HI, SleeperModalChrome.BRASS_DIM);
    }

    private void drawFooterDock(GuiGraphics g, int mouseX, int mouseY) {
        if (!abstainIndices.isEmpty()) {
            Rect ab = layout.abstainBtn();
            int idx = abstainIndices.get(0);
            boolean selected = selectedIndices.contains(idx);
            boolean hovered = ab.contains(mouseX, mouseY);
            VoteOption opt = ClientVoteCache.getOptions().get(idx);
            String rawLabel = TrainHudChrome.cleanPlainText(opt.display());
            boolean showRes = ClientVoteCache.isShowResults();
            int votes = showRes ? ClientVoteCache.getResults().getOrDefault(idx, 0) : 0;
            drawAbstainFooterButton(g, ab, rawLabel, votes, showRes, selected, hovered);
        }

        if (showConfirmButton()) {
            Rect cb = layout.confirmBtn();
            boolean canConfirm = !selectedIndices.isEmpty();
            boolean hovered = canConfirm && cb.contains(mouseX, mouseY);
            String label = TrainHudChrome.cleanPlainText(Component.translatable("vote.confirm"));
            drawChamferActionPill(g, cb, label, canConfirm, hovered, canConfirm);
        } else if (hasVoted && ClientVoteCache.isAllowReVote()) {
            Rect fd = layout.footerDock();
            String revote = TrainHudChrome.cleanPlainText(Component.translatable("vote.can_revote"));
            int rw = this.font.width(revote);
            NocturnalUiMotion.drawSafeString(
                    g, this.font, revote,
                    fd.right() - rw - 4, fd.y() + (fd.h() - 8) / 2,
                    SleeperModalChrome.BRASS, false
            );
        } else {
            Rect fd = layout.footerDock();
            int totalVotes = resolveTotalVotes();
            if (ClientVoteCache.isShowResults()) {
                String totalStr = TrainHudChrome.cleanPlainText(
                        Component.translatable("screen.sre.vote.total_ballots", totalVotes));
                NocturnalUiMotion.drawSafeString(
                        g, this.font, totalStr,
                        fd.right() - this.font.width(totalStr) - 4, fd.y() + (fd.h() - 8) / 2,
                        SleeperModalChrome.TEXT_MUTED, false
                );
            }
        }
    }

    private void drawAbstainFooterButton(
            GuiGraphics g, Rect r, String rawLabel, int voteCount, boolean showResults, boolean selected, boolean hovered
    ) {
        int top = selected ? (hovered ? 0xF42B4272 : 0xEE22365F) : (hovered ? 0xEE1D2D50 : 0xE6121D34);
        int bot = selected ? (hovered ? 0xF81B2C50 : 0xF214213E) : (hovered ? 0xF2121C34 : 0xEC0A1120);
        int bdrHi = selected || hovered ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.BRASS;
        int bdrMid = selected ? SleeperModalChrome.BRASS_HI : (hovered ? SleeperModalChrome.BRASS : SleeperModalChrome.BRASS_DIM);

        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(r.x(), r.y(), r.w(), r.h(), 3.0f, top, bot);
        geo.leftSpine(r.x() + 0.9f, r.y() + 0.9f, 2.6f, r.h() - 1.8f, 2.0f,
                selected ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.BRASS,
                SleeperModalChrome.BRASS_DARK);
        geo.strokeChamferOctagonRing(r.x(), r.y(), r.w(), r.h(), 3.0f, selected || hovered ? 1.05f : 0.85f,
                bdrHi, bdrMid, SleeperModalChrome.BRASS_DARK);
        if (selected) {
            geo.strokeChamferOctagonRing(r.x() + 1.8f, r.y() + 1.8f, r.w() - 3.6f, r.h() - 3.6f,
                    1.6f, 0.60f, SleeperModalChrome.BRASS_INNER, SleeperModalChrome.BRASS_INNER, 0x4C47371F);
        }
        geo.end();

        int rightEnd = r.right() - 6;
        if (showResults) {
            String countStr = String.valueOf(voteCount);
            int badgeW = Math.max(14, this.font.width(countStr) + 8);
            int badgeH = r.h() - 6;
            int badgeX = rightEnd - badgeW;
            int badgeY = r.y() + 3;

            VectorBatch badge = VectorBatch.begin(g);
            badge.fillChamferOctagon(badgeX, badgeY, badgeW, badgeH, 1.8f,
                    selected ? 0xEE18284A : 0xD8060A14);
            badge.strokeChamferOctagonRing(badgeX, badgeY, badgeW, badgeH, 1.8f, 0.75f,
                    voteCount > 0 || selected ? SleeperModalChrome.BRASS : 0x778A6A35,
                    0x668A6A35, SleeperModalChrome.BRASS_DARK);
            badge.end();

            NocturnalUiMotion.drawSafeString(
                    g, this.font, countStr,
                    badgeX + (badgeW - this.font.width(countStr)) / 2,
                    badgeY + (badgeH - 8) / 2,
                    voteCount > 0 || selected ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_MUTED,
                    voteCount > 0 || selected
            );
            rightEnd = badgeX - 5;
        }

        int leftX = r.x() + 8;
        if (selected) {
            String check = "\u2713";
            NocturnalUiMotion.drawSafeString(g, this.font, check, leftX, r.y() + (r.h() - 8) / 2,
                    SleeperModalChrome.BRASS_HI, true);
            leftX += this.font.width(check) + 4;
        } else {
            TrainHudChrome.drawMicroDiamond(g, leftX + 2, r.y() + r.h() / 2,
                    hovered ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.BRASS);
            leftX += 8;
        }

        int maxTextW = Math.max(36, rightEnd - leftX);
        String fit = SleeperModalChrome.truncatePlain(this.font, rawLabel, maxTextW);
        int txtCol = selected || hovered ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_CHAMPAGNE;
        NocturnalUiMotion.drawSafeString(
                g, this.font, fit,
                leftX,
                r.y() + (r.h() - 8) / 2,
                txtCol, true
        );
    }

    private void drawChamferActionPill(
            GuiGraphics g, Rect r, String label, boolean emphasized, boolean hovered, boolean enabled
    ) {
        int top = !enabled ? 0x880C1220 : (emphasized ? (hovered ? 0xF22B4170 : 0xEA1F3157) : (hovered ? 0xEA1C2B4B : 0xDC121C32));
        int bot = !enabled ? 0x94070B14 : (emphasized ? (hovered ? 0xF61B2B4E : 0xF0131F3A) : (hovered ? 0xF0111A30 : 0xE60A101E));
        int bdr = !enabled ? 0x446E6452 : (emphasized || hovered ? SleeperModalChrome.BRASS_HI : 0xAA8A6A35);
        int txt = !enabled ? 0xFF5F6472 : (emphasized || hovered ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_CHAMPAGNE);

        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(r.x(), r.y(), r.w(), r.h(), 3.0f, top, bot);
        geo.strokeChamferOctagonRing(r.x(), r.y(), r.w(), r.h(), 3.0f, hovered || emphasized ? 1.0f : 0.85f,
                bdr, emphasized ? SleeperModalChrome.BRASS : bdr, SleeperModalChrome.BRASS_DARK);
        geo.end();

        String fit = SleeperModalChrome.truncatePlain(this.font, label, r.w() - 12);
        NocturnalUiMotion.drawSafeString(
                g, this.font, fit,
                r.x() + (r.w() - this.font.width(fit)) / 2,
                r.y() + (r.h() - 8) / 2,
                txt, enabled
        );
    }

    private int resolveTotalVotes() {
        Map<Integer, Integer> results = ClientVoteCache.getResults();
        int totalVotes = Math.max(0, ClientVoteCache.getTotalVotes());
        if (totalVotes <= 0) {
            totalVotes = results.values().stream().mapToInt(Integer::intValue).sum();
        }
        return totalVotes;
    }

    private void renderOptionTooltip(GuiGraphics g, int mouseX, int mouseY) {
        if (!abstainIndices.isEmpty() && layout.abstainBtn().contains(mouseX, mouseY)) {
            VoteOption opt = ClientVoteCache.getOptions().get(abstainIndices.get(0));
            if (opt.description() != null && !opt.description().getString().isBlank()) {
                g.renderTooltip(font, font.split(opt.description(), 240), mouseX, mouseY);
            }
            return;
        }
        Rect vp = layout.viewport();
        if (!vp.contains(mouseX, mouseY)) {
            return;
        }
        int scrollPx = Math.round(scrollController.offset());
        for (int i = 0; i < buttons.size(); i++) {
            int col = i % layout.columns();
            int row = i / layout.columns();
            int cx = vp.x() + col * (layout.cardW() + layout.gapX());
            int cy = vp.y() + row * layout.rowPitch() - scrollPx;
            if (mouseX >= cx && mouseX < cx + layout.cardW() && mouseY >= cy && mouseY < cy + layout.cardH()) {
                VoteOption opt = ClientVoteCache.getOptions().get(buttons.get(i).optionIndex);
                if (opt instanceof VoteOption.ItemOption itemOpt && this.minecraft != null) {
                    var itemStack = itemOpt.stack();
                    List<Component> tooltipList = new ArrayList<>(Screen.getTooltipFromItem(this.minecraft, itemStack));
                    if (opt.description() != null && !opt.description().getString().isBlank()) {
                        tooltipList.addFirst(opt.description());
                    }
                    g.renderTooltip(font, tooltipList, itemStack.getTooltipImage(), mouseX, mouseY);
                } else if (opt.description() != null && !opt.description().getString().isBlank()) {
                    g.renderTooltip(font, font.split(opt.description(), 260), mouseX, mouseY);
                }
                break;
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (layout == null) {
            updateLayout();
        }
        if (button == 0 && layout.closeBtn().contains(mouseX, mouseY)) {
            onClose();
            return true;
        }
        int contentH = layout.contentHeight(buttons.size());
        if (button == 0 && scrollController.mouseClickedTrack(
                mouseX, mouseY, layout.scrollbarRail(), false, layout.viewport().h(), contentH)) {
            this.pendingAuditScrollFraction = -1.0f;
            return true;
        }
        if (button == 0 && !abstainIndices.isEmpty() && layout.abstainBtn().contains(mouseX, mouseY)) {
            handleOptionClick(abstainIndices.get(0));
            return true;
        }
        if (button == 0 && showConfirmButton() && layout.confirmBtn().contains(mouseX, mouseY)) {
            if (!selectedIndices.isEmpty()) {
                playClickSound();
                castMultiVote();
            }
            return true;
        }
        Rect vp = layout.viewport();
        if (button == 0 && vp.contains(mouseX, mouseY)) {
            int scrollPx = Math.round(scrollController.offset());
            for (int i = 0; i < buttons.size(); i++) {
                int col = i % layout.columns();
                int row = i / layout.columns();
                int cx = vp.x() + col * (layout.cardW() + layout.gapX());
                int cy = vp.y() + row * layout.rowPitch() - scrollPx;
                if (mouseX >= cx && mouseX < cx + layout.cardW() && mouseY >= cy && mouseY < cy + layout.cardH()) {
                    handleOptionClick(buttons.get(i).optionIndex);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (layout != null && scrollController.mouseDraggedTrack(
                mouseX, mouseY, layout.scrollbarRail(), false, layout.viewport().h(), layout.contentHeight(buttons.size()))) {
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        scrollController.mouseReleased();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        this.pendingAuditScrollFraction = -1.0f;
        if (layout != null) {
            float maxScroll = Math.max(0.0f, layout.contentHeight(buttons.size()) - layout.viewport().h());
            scrollController.scrollBy(scrollY, layout.rowPitch(), maxScroll, Util.getMillis());
        }
        return true;
    }

    private void handleOptionClick(int optionIndex) {
        playClickSound();
        if (multiSelectMode) {
            if (hasVoted && !ClientVoteCache.isAllowReVote()) {
                return;
            }
            if (selectedIndices.contains(optionIndex)) {
                selectedIndices.remove(optionIndex);
            } else if (selectedIndices.size() < maxSelect) {
                selectedIndices.add(optionIndex);
            } else {
                if (minecraft != null) {
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.VILLAGER_NO, 1.0f));
                }
                return;
            }
            try {
                if (SREClientConfig.instance().autoSortVotes) {
                    sortButtons();
                }
            } catch (Throwable ignored) {
            }
            if (ClientVoteCache.isAllowReVote()) {
                castMultiVote();
            }
            return;
        }
        if (hasVoted && !ClientVoteCache.isAllowReVote()) {
            return;
        }
        selectedIndices.clear();
        selectedIndices.add(optionIndex);
        castVote(optionIndex);
    }

    private void castVote(int optionIndex) {
        if (hasVoted && !ClientVoteCache.isAllowReVote()) {
            return;
        }
        try {
            if (minecraft != null && minecraft.getConnection() != null) {
                ClientPlayNetworking.send(new VoteCastC2SPacket(List.of(optionIndex)));
            }
        } catch (Throwable ignored) {
        }
        ClientVoteCache.onVoteSubmitted(List.of(optionIndex));
        afterVote();
    }

    private void castMultiVote() {
        if (hasVoted && !ClientVoteCache.isAllowReVote()) {
            return;
        }
        if (selectedIndices.isEmpty()) {
            return;
        }
        List<Integer> vote = new ArrayList<>(selectedIndices);
        try {
            if (minecraft != null && minecraft.getConnection() != null) {
                ClientPlayNetworking.send(new VoteCastC2SPacket(vote));
            }
        } catch (Throwable ignored) {
        }
        ClientVoteCache.onVoteSubmitted(vote);
        afterVote();
    }

    private void afterVote() {
        hasVoted = true;
        if (!ClientVoteCache.isAllowReVote()) {
            onClose();
        }
    }

    private void playClickSound() {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
        }
    }

    @Override
    public void onClose() {
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private String formatTime(int totalSeconds) {
        return String.format(Locale.ROOT, "%d:%02d", totalSeconds / 60, totalSeconds % 60);
    }

    private boolean showConfirmButton() {
        return multiSelectMode && !hasVoted && !ClientVoteCache.isAllowReVote();
    }

    private class WidgetButton {
        final int optionIndex;

        WidgetButton(int index) {
            this.optionIndex = index;
        }

        void renderTicket(GuiGraphics g, int x, int y, int w, int h, boolean selected, boolean hovered) {
            int bgTop = selected ? 0xFF243A69 : (hovered ? SleeperModalChrome.ROLE_HOVER_TOP : SleeperModalChrome.ROLE_PAPER_TOP);
            int bgBot = selected ? 0xFF152344 : (hovered ? SleeperModalChrome.ROLE_HOVER_BOTTOM : SleeperModalChrome.ROLE_PAPER_BOTTOM);
            int border = selected ? SleeperModalChrome.BRASS_HI : (hovered ? SleeperModalChrome.BRASS : 0x888A6A35);
            int spine = selected ? SleeperModalChrome.BRASS_HI : (hovered ? SleeperModalChrome.BRASS : SleeperModalChrome.BRASS_DIM);
            float notchR = 2.8f;
            float notchCy = y + h * 0.5f;

            VectorBatch geo = VectorBatch.begin(g);
            geo.fillTicketGradientDualNotch(x, y, w, h, 2.6f, notchR, bgTop, bgBot);
            geo.leftSpineSplitAroundNotch(x + 0.9f, y + 0.9f, 3.0f, h - 1.8f, 1.8f, notchCy, notchR + 0.8f, spine, SleeperModalChrome.BRASS_DARK);
            geo.ticketOutlineDualNotch(x, y, w, h, 2.6f, notchR, selected ? 1.15f : 0.85f, border, border, SleeperModalChrome.BRASS_DARK);
            if (selected) {
                geo.ticketOutlineDualNotch(x + 1.8f, y + 1.8f, w - 3.6f, h - 3.6f, 1.6f, Math.max(1.2f, notchR - 1.2f),
                        0.60f, SleeperModalChrome.BRASS_INNER, SleeperModalChrome.BRASS_INNER, 0x4C47371F);
            }
            geo.end();

            VoteOption option = ClientVoteCache.getOptions().get(optionIndex);
            int iconX = x + 8;
            int iconY = y + (h - ICON_SIZE) / 2;
            boolean drewIcon = drawOptionIcon(g, option, iconX, iconY, selected);

            boolean showRes = ClientVoteCache.isShowResults();
            int votes = showRes ? ClientVoteCache.getResults().getOrDefault(optionIndex, 0) : 0;
            String rawLabel = TrainHudChrome.cleanPlainText(option.display());
            BallotTextFit fit = fitBallotCandidateText(
                    rawLabel, x, w, drewIcon, showRes, votes, selected,
                    font::width, font::plainSubstrByWidth
            );

            if (selected && fit.sealX() >= 0) {
                NocturnalUiMotion.drawSafeString(g, font, "\u2713", fit.sealX(), y + (showRes ? 5 : (h - 8) / 2),
                        SleeperModalChrome.BRASS_HI, true);
            }
            if (showRes && fit.tallyX() >= 0) {
                String vStr = String.valueOf(votes);
                NocturnalUiMotion.drawSafeString(
                        g, font, vStr, fit.tallyX(), y + 5,
                        votes > 0 ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_MUTED, votes > 0
                );
                int maxVotes = ClientVoteCache.getResults().values().stream().mapToInt(Integer::intValue).max().orElse(0);
                int denom = Math.max(1, maxVotes);
                float pct = votes > 0 ? Mth.clamp(votes / (float) denom, 0.0f, 1.0f) : 0.0f;
                int barX = fit.nameX();
                int barW = Math.max(24, w - (barX - x) - 10);
                int barY = y + h - 6;
                g.fill(barX, barY, barX + barW, barY + 2, 0xAA060A14);
                int fillW = Math.round(barW * pct);
                if (fillW > 0) {
                    g.fillGradient(barX, barY, barX + fillW, barY + 2,
                            selected ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.BRASS,
                            SleeperModalChrome.BRASS_DIM);
                }
            }

            int textY = showRes ? (y + 5) : (y + (h - 8) / 2);
            int txtCol = selected ? SleeperModalChrome.BRASS_HI : (hovered ? 0xFFFFFFFF : SleeperModalChrome.TEXT_CHAMPAGNE);
            if (!fit.fittedName().isEmpty()) {
                NocturnalUiMotion.drawSafeString(g, font, fit.fittedName(), fit.nameX(), textY, txtCol, true);
            }
        }

        private boolean drawOptionIcon(GuiGraphics g, VoteOption option, int iconX, int iconY, boolean selected) {
            if (option instanceof VoteOption.ItemOption itemOpt) {
                g.renderFakeItem(itemOpt.stack(), iconX, iconY);
                return true;
            }
            UUID uuid = extractPlayerUuid(option);
            if (uuid != null) {
                g.fill(iconX - 1, iconY - 1, iconX + ICON_SIZE + 1, iconY + ICON_SIZE + 1,
                        selected ? SleeperModalChrome.BRASS_HI : 0xAA8A6A35);
                PlayerInfo info = (minecraft != null && minecraft.getConnection() != null)
                        ? minecraft.getConnection().getPlayerInfo(uuid)
                        : null;
                if (info != null) {
                    PlayerFaceRenderer.draw(g, info.getSkin(), iconX, iconY, ICON_SIZE);
                } else {
                    g.fill(iconX, iconY, iconX + ICON_SIZE, iconY + ICON_SIZE, 0xFF141F36);
                    g.fill(iconX + 5, iconY + 3, iconX + 11, iconY + 8, SleeperModalChrome.TEXT_CHAMPAGNE);
                    g.fill(iconX + 3, iconY + 9, iconX + 13, iconY + 15,
                            selected ? SleeperModalChrome.BRASS : 0xFF395382);
                }
                return true;
            }
            return false;
        }

        private @Nullable UUID extractPlayerUuid(VoteOption option) {
            if (option instanceof ClientPlayerOption cpo) {
                return cpo.uuid();
            }
            if (option instanceof VoteOption.PlayerOption po) {
                return po.uuid();
            }
            return null;
        }
    }
}
