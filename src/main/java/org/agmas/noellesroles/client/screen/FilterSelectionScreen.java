// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import com.mojang.blaze3d.vertex.BufferUploader;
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
import io.wifi.utils.client.betterrender.OptimizedTextRenderer;
import net.exmo.sre.record.client.VoyageLedgerArt;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * 「星夜列车 · 车厢设施与任务信标寻路仪 (Carriage Facility &amp; Task Beacon Wayfinder)」
 *
 * <p>彻底移除旧版 {@code 0xD81A1008} 棕盒、粗黄滚动条、白框黑底 {@code EditBox} 及 {@code parent.render} 双重模糊叠加；
 * 统一于 {@link SleeperModalChrome} 四层午夜摩洛哥皮革与双层拉丝黄铜匣体，支持语义分类胶囊（配 {@link Spring1D} 滑动铜框）、
 * 拼音/首字母即时检索槽（{@code >= 9.5px} 放大镜呼吸间距）、HSL 保色相信标宝石色标、强制常亮古铜挂锁封印铭牌与
 * {@code Spring1D} 切角黄铜拨动开关。</p>
 */
@Environment(EnvType.CLIENT)
public class FilterSelectionScreen extends Screen {

    public static final int DEFAULT_BEACON_ACCENT = 0xFFD0A658;
    public static final int SCROLLBAR_ROW_RIGHT_INSET = 4;
    public static final float CATEGORY_SPRING_OMEGA = 28.0f;
    public static final float CATEGORY_SPRING_ZETA = 0.86f;
    public static final float TOGGLE_SPRING_OMEGA = 30.0f;
    public static final float TOGGLE_SPRING_ZETA = 0.88f;

    public record CategoryTab(String id, Component label, int accentColor) {
        public CategoryTab {
            Objects.requireNonNull(id, "category id cannot be null");
            Objects.requireNonNull(label, "category label cannot be null");
        }
    }

    public record OptionMeta(@Nullable String categoryId, int beaconColorRgb, boolean locked) {
    }

    public record WayfinderLayout(
            Rect panel,
            Rect header,
            Rect closeBtn,
            @Nullable Rect noticeRibbon,
            Rect counterBadge,
            Rect searchWell,
            Rect searchEditBox,
            Rect searchClearHit,
            List<Rect> categoryCapsules,
            Rect tray,
            Rect viewport,
            Rect scrollbarRail,
            @Nullable Rect selectAllBtn,
            @Nullable Rect invertBtn,
            @Nullable Rect deselectAllBtn,
            Rect cancelBtn,
            Rect confirmBtn,
            int rowHeight,
            int rowGap,
            int visibleRowCap,
            boolean compact
    ) {
        public int rowPitch() {
            return rowHeight + rowGap;
        }

        public int contentHeight(int rowCount) {
            return rowCount <= 0 ? 0 : (rowCount * rowPitch() - rowGap);
        }

        public int maxScrollY(int rowCount) {
            return Math.max(0, contentHeight(rowCount) - viewport.h());
        }
    }

    private final Component titleComp;
    private final Component subtitleComp;
    private final @Nullable Component mandatoryNoticeComp;
    private final @Nullable Component customConfirmComp;
    private final @Nullable Screen parent;
    private final LinkedHashMap<String, Component> options;
    private final List<CategoryTab> categories;
    private final Map<String, OptionMeta> optionMetas;
    private final Map<String, CategoryTab> categoryById;
    private final boolean multiSelect;
    private final Consumer<Set<String>> callback;

    private final Set<String> selectedIds = new LinkedHashSet<>();
    private final List<String> filteredIds = new ArrayList<>();
    private final Map<String, Spring1D> toggleSprings = new HashMap<>();

    private final ModalTransition modalTransition = new ModalTransition();
    private final ScrollController scrollController = new ScrollController();
    private final Spring1D categoryIndicatorX = new Spring1D(0.0f);
    private final Spring1D categoryIndicatorW = new Spring1D(0.0f);

    private boolean transitionInitialized = false;
    private boolean categorySpringSnapPending = true;
    private long lastFrameMs = -1L;

    private int activeCategoryIndex = 0;
    private int highlightedIndex = -1;
    private @Nullable String searchContent = null;

    private @Nullable WayfinderLayout layout;
    private @Nullable EditBox searchWidget;
    private @Nullable SleeperButton selectAllButton;
    private @Nullable SleeperButton invertButton;
    private @Nullable SleeperButton deselectAllButton;
    private @Nullable SleeperButton cancelButton;
    private @Nullable SleeperButton confirmButton;

    private FilterSelectionScreen(
            Component title,
            Component subtitle,
            @Nullable Screen parent,
            LinkedHashMap<String, Component> options,
            boolean multiSelect,
            Consumer<Set<String>> callback,
            Set<String> defaultSelections,
            List<CategoryTab> categories,
            Map<String, OptionMeta> optionMetas,
            @Nullable Component mandatoryNotice,
            @Nullable Component customConfirmLabel
    ) {
        super(Objects.requireNonNull(title, "title cannot be null"));
        this.titleComp = title;
        this.subtitleComp = Objects.requireNonNull(subtitle, "subtitle cannot be null");
        this.parent = parent;
        this.options = Objects.requireNonNull(options, "options cannot be null");
        this.multiSelect = multiSelect;
        this.callback = Objects.requireNonNull(callback, "callback cannot be null");
        this.categories = categories != null ? List.copyOf(categories) : Collections.emptyList();
        this.optionMetas = optionMetas != null ? new LinkedHashMap<>(optionMetas) : Collections.emptyMap();
        this.mandatoryNoticeComp = mandatoryNotice;
        this.customConfirmComp = customConfirmLabel;

        this.categoryById = new LinkedHashMap<>();
        for (CategoryTab tab : this.categories) {
            this.categoryById.put(tab.id(), tab);
        }

        if (defaultSelections != null && !defaultSelections.isEmpty()) {
            for (String id : defaultSelections) {
                if (this.options.containsKey(id)) {
                    this.selectedIds.add(id);
                }
            }
        }
        for (String id : this.options.keySet()) {
            OptionMeta meta = this.optionMetas.get(id);
            if (meta != null && meta.locked()) {
                this.selectedIds.add(id);
            }
        }

        if (!multiSelect && this.selectedIds.size() > 1) {
            Iterator<String> it = this.selectedIds.iterator();
            String first = it.next();
            this.selectedIds.clear();
            this.selectedIds.add(first);
        }

        for (String id : this.options.keySet()) {
            this.toggleSprings.put(id, new Spring1D(this.selectedIds.contains(id) ? 1.0f : 0.0f));
        }
    }

    // ==================== 1. 纯函数双分辨率几何求解器与弹簧同步守卫 ====================

    public static WayfinderLayout solveWayfinderLayout(
            int screenW,
            int screenH,
            int categoryCount,
            boolean hasNotice,
            boolean multiSelect
    ) {
        boolean compact = screenH <= 290;
        boolean ultraCompact = screenH <= 250;
        boolean hasCategories = categoryCount > 1;

        int sideMargin = screenW <= 440 ? 10 : 12;
        int panelW = Math.min(screenW - sideMargin * 2, 416);
        int padX = panelW < 388 ? 10 : 12;
        int innerW = panelW - padX * 2;

        int headerH = SleeperModalChrome.HEADER_HEIGHT;
        int topGap = compact ? 3 : 5;
        int noticeH = hasNotice ? (compact ? 13 : 15) : 0;
        int noticeGap = hasNotice ? (compact ? 2 : 4) : 0;
        int searchH = compact ? 16 : SleeperModalChrome.SEARCH_HEIGHT;
        int searchGap = compact ? 3 : 4;
        int catH = hasCategories ? (compact ? 14 : 16) : 0;
        int catGap = hasCategories ? (compact ? 3 : 5) : 0;

        int rowH = compact ? 18 : 20;
        int rowGap = 2;
        int pitch = rowH + rowGap;
        int trayPadV = compact ? 6 : 8;
        int footerGap = compact ? 4 : 5;
        int btnH = compact ? 17 : 18;
        int bottomPad = compact ? 5 : 6;

        int chromeOverhead = headerH + topGap + noticeH + noticeGap + searchH + searchGap
                + catH + catGap + trayPadV + footerGap + btnH + bottomPad;

        int safeTop = ultraCompact ? 10 : 18;
        int safeBottom = Math.max(safeTop + 120, screenH - 28);
        int availModalH = safeBottom - safeTop;
        int availViewportH = Math.max(pitch * 3 - rowGap, availModalH - chromeOverhead);
        int maxFitRows = Mth.clamp((availViewportH + rowGap) / pitch, 3, compact ? 5 : 7);

        int viewportH = maxFitRows * pitch - rowGap;
        int trayH = viewportH + trayPadV;
        int panelH = chromeOverhead + viewportH;

        int panelX = (screenW - panelW) / 2;
        int panelY = safeTop + Math.max(0, (availModalH - panelH) / 2);
        if (panelY + panelH > safeBottom) {
            panelY = Math.max(6, safeBottom - panelH);
        }

        Rect panel = new Rect(panelX, panelY, panelW, panelH);
        Rect header = new Rect(panelX, panelY, panelW, headerH);
        Rect closeBtn = new Rect(panelX + panelW - 22, panelY + 5, 16, 16);

        int cursorY = panelY + headerH + topGap;
        int counterW = compact ? 86 : 94;

        Rect noticeRibbon = null;
        Rect counterBadge;
        Rect searchWell;
        if (hasNotice) {
            int noticeW = Math.max(120, innerW - counterW - 6);
            noticeRibbon = new Rect(panelX + padX, cursorY, noticeW, noticeH);
            counterBadge = new Rect(panelX + panelW - padX - counterW, cursorY, counterW, noticeH);
            cursorY += noticeH + noticeGap;
            searchWell = new Rect(panelX + padX, cursorY, innerW, searchH);
        } else {
            int searchW = Math.max(140, innerW - counterW - 6);
            searchWell = new Rect(panelX + padX, cursorY, searchW, searchH);
            counterBadge = new Rect(panelX + panelW - padX - counterW, cursorY, counterW, searchH);
        }
        // [R05-D4a] +23px left inset keeps >= 9.5px breathing gap after the brass magnifying glass handle (well.x + 13.43)
        int editLeftInset = SleeperModalChrome.SEARCH_TEXT_LEFT_INSET;
        Rect searchEdit = new Rect(
                searchWell.x() + editLeftInset,
                searchWell.y() + (searchH - 8) / 2,
                Math.max(40, searchWell.w() - (editLeftInset + 18)),
                10
        );
        Rect searchClear = new Rect(searchWell.right() - 16, searchWell.y() + (searchH - 14) / 2, 14, 14);
        cursorY += searchH + searchGap;

        List<Rect> capsules = new ArrayList<>(Math.max(0, categoryCount));
        if (hasCategories) {
            int capGap = 4;
            int eachW = (innerW - capGap * (categoryCount - 1)) / categoryCount;
            for (int i = 0; i < categoryCount; i++) {
                int cx = panelX + padX + i * (eachW + capGap);
                int cw = (i == categoryCount - 1) ? (panelX + panelW - padX - cx) : eachW;
                capsules.add(new Rect(cx, cursorY, cw, catH));
            }
            cursorY += catH + catGap;
        }

        Rect tray = new Rect(panelX + padX, cursorY, innerW, trayH);
        int trayInsetY = trayPadV / 2;
        Rect viewport = new Rect(tray.x() + 4, tray.y() + trayInsetY, tray.w() - 11, viewportH);
        Rect scrollbarRail = new Rect(tray.right() - 5, viewport.y() + 1, 3, Math.max(16, viewport.h() - 2));
        cursorY += trayH + footerGap;

        Rect selectAllBtn = null;
        Rect invertBtn = null;
        Rect deselectAllBtn = null;
        Rect cancelBtn;
        Rect confirmBtn;

        if (multiSelect) {
            int btnGap = 4;
            int groupGap = innerW >= 388 ? 8 : 5;
            int availBtnW = Math.max(200, innerW - (btnGap * 3 + groupGap));
            int wSelAll = (availBtnW * 17) / 93;
            int wInvert = (availBtnW * 15) / 93;
            int wDesel = (availBtnW * 20) / 93;
            int wCancel = (availBtnW * 17) / 93;

            int bx = panelX + padX;
            selectAllBtn = new Rect(bx, cursorY, wSelAll, btnH);
            bx += wSelAll + btnGap;
            invertBtn = new Rect(bx, cursorY, wInvert, btnH);
            bx += wInvert + btnGap;
            deselectAllBtn = new Rect(bx, cursorY, wDesel, btnH);
            bx += wDesel + groupGap;
            cancelBtn = new Rect(bx, cursorY, wCancel, btnH);
            bx += wCancel + btnGap;
            int wConfirm = Math.max(64, (panelX + panelW - padX) - bx);
            confirmBtn = new Rect(bx, cursorY, wConfirm, btnH);
        } else {
            int singleBtnW = Math.min(116, (innerW - 8) / 2);
            confirmBtn = new Rect(panelX + panelW - padX - singleBtnW, cursorY, singleBtnW, btnH);
            cancelBtn = new Rect(confirmBtn.x() - 8 - singleBtnW, cursorY, singleBtnW, btnH);
        }

        return new WayfinderLayout(
                panel, header, closeBtn, noticeRibbon, counterBadge,
                searchWell, searchEdit, searchClear, capsules,
                tray, viewport, scrollbarRail,
                selectAllBtn, invertBtn, deselectAllBtn, cancelBtn, confirmBtn,
                rowH, rowGap, maxFitRows, compact
        );
    }

    public static int computeWayfinderRowWidth(WayfinderLayout wl, int maxScroll) {
        return maxScroll > 0
                ? Math.max(120, wl.viewport().w() - SCROLLBAR_ROW_RIGHT_INSET)
                : wl.viewport().w();
    }

    /**
     * Unconditionally synchronizes the sliding brass category-capsule indicator on frame 0,
     * under {@code F6} low-motion, under {@code ModalTransition.isAuditFrozen()}, or whenever
     * springs lie outside the capsule rail so no indicator is ever stranded at {@code (0, 0)}.
     */
    public static boolean syncCategoryIndicatorSprings(
            WayfinderLayout wl,
            int activeCategoryIndex,
            Spring1D xSpring,
            Spring1D wSpring,
            boolean snapImmediate,
            float dtSec
    ) {
        List<Rect> caps = wl.categoryCapsules();
        if (caps.isEmpty()) {
            return false;
        }
        int safeIdx = Mth.clamp(activeCategoryIndex, 0, caps.size() - 1);
        Rect target = caps.get(safeIdx);
        Rect first = caps.get(0);
        Rect last = caps.get(caps.size() - 1);
        boolean outsideRail = xSpring.pos() < first.x() - 2.0f
                || xSpring.pos() > last.right() + 2.0f
                || wSpring.pos() < 12.0f;

        if (snapImmediate || outsideRail) {
            xSpring.snap(target.x());
            wSpring.snap(target.w());
        } else {
            xSpring.step(target.x(), dtSec, CATEGORY_SPRING_OMEGA, CATEGORY_SPRING_ZETA, false);
            wSpring.step(target.w(), dtSec, CATEGORY_SPRING_OMEGA, CATEGORY_SPRING_ZETA, false);
        }
        return true;
    }

    // ==================== 2. 审计与测试钩子（完整对齐 UiMasterAuditSelfTest 反射约定） ====================

    public ModalTransition modalTransition() {
        return modalTransition;
    }

    public void seekModalTransitionForAudit(float normalizedPhase, boolean exiting) {
        SleeperModalChrome.registerActiveTransition(modalTransition);
        modalTransition.seekForAudit(normalizedPhase, exiting);
        categorySpringSnapPending = true;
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

    public int activeCategoryIndex() {
        return activeCategoryIndex;
    }

    public List<String> filteredOptionIdsView() {
        return Collections.unmodifiableList(filteredIds);
    }

    public void setAuditCategoryIndex(int categoryIndex) {
        if (!categories.isEmpty()) {
            this.activeCategoryIndex = Mth.clamp(categoryIndex, 0, categories.size() - 1);
            this.categorySpringSnapPending = true;
            this.scrollController.reset();
            refreshFilteredList();
            if (this.layout != null) {
                syncCategoryIndicatorSprings(
                        this.layout, this.activeCategoryIndex,
                        this.categoryIndicatorX, this.categoryIndicatorW, true, 0.0f
                );
            }
        }
    }

    public void selectCategoryForAudit(int categoryIndex) {
        setAuditCategoryIndex(categoryIndex);
    }

    public void setCategoryForAudit(int categoryIndex) {
        setAuditCategoryIndex(categoryIndex);
    }

    public void setCategoryIndex(int categoryIndex) {
        setAuditCategoryIndex(categoryIndex);
    }

    public void selectCategoryTab(int categoryIndex) {
        setAuditCategoryIndex(categoryIndex);
    }

    public void setAuditSearchQuery(@Nullable String query) {
        String normalized = (query == null || query.isEmpty()) ? null : query;
        this.searchContent = normalized;
        if (this.searchWidget != null) {
            if (!Objects.equals(this.searchWidget.getValue(), normalized != null ? normalized : "")) {
                this.searchWidget.setValue(normalized != null ? normalized : "");
            }
        }
        this.scrollController.reset();
        refreshFilteredList();
    }

    public void setAuditCategoryAndSearch(int categoryIndex, @Nullable String query) {
        setAuditCategoryIndex(categoryIndex);
        setAuditSearchQuery(query);
    }

    public void applyAuditSearchAndCategory(int categoryIndex, @Nullable String query) {
        setAuditCategoryAndSearch(categoryIndex, query);
    }

    public void setAuditFilterState(int categoryIndex, @Nullable String query) {
        setAuditCategoryAndSearch(categoryIndex, query);
    }

    // ==================== 3. Screen 生命周期与控件装配 ====================

    @Override
    public void resize(Minecraft minecraft, int w, int h) {
        String preservedSearch = this.searchWidget != null ? this.searchWidget.getValue() : this.searchContent;
        this.categorySpringSnapPending = true;
        super.resize(minecraft, w, h);
        if (preservedSearch != null && this.searchWidget != null && !preservedSearch.equals(this.searchWidget.getValue())) {
            this.searchWidget.setValue(preservedSearch);
        }
        if (this.parent != null) {
            this.parent.resize(minecraft, w, h);
        }
    }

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

        clearWidgets();
        boolean hasNotice = resolveNoticeComponent() != null;
        this.layout = solveWayfinderLayout(this.width, this.height, this.categories.size(), hasNotice, this.multiSelect);
        this.categorySpringSnapPending = true;

        syncCategoryIndicatorSprings(
                this.layout,
                this.activeCategoryIndex,
                this.categoryIndicatorX,
                this.categoryIndicatorW,
                true,
                0.0f
        );

        initSearchBox(this.layout);
        initActionButtons(this.layout);
        refreshFilteredList();

        for (Map.Entry<String, Spring1D> entry : this.toggleSprings.entrySet()) {
            entry.getValue().snap(this.selectedIds.contains(entry.getKey()) ? 1.0f : 0.0f);
        }
    }

    private @Nullable Component resolveNoticeComponent() {
        if (this.mandatoryNoticeComp != null && !TrainHudChrome.cleanPlainText(this.mandatoryNoticeComp).isBlank()) {
            return this.mandatoryNoticeComp;
        }
        if (!TrainHudChrome.cleanPlainText(this.subtitleComp).isBlank()) {
            return this.subtitleComp;
        }
        return null;
    }

    private void initSearchBox(WayfinderLayout wl) {
        String existing = this.searchContent != null ? this.searchContent : "";
        EditBox box = SleeperModalChrome.createSearchEditBox(
                this.font,
                wl.searchEditBox(),
                Component.translatable("screen.noellesroles.search.placeholder")
        );
        box.setValue(existing);
        box.setResponder(text -> {
            this.searchContent = (text == null || text.isEmpty()) ? null : text;
            this.scrollController.reset();
            refreshFilteredList();
        });
        this.searchWidget = box;
        this.addWidget(box);
    }

    private void initActionButtons(WayfinderLayout wl) {
        this.selectAllButton = null;
        this.invertButton = null;
        this.deselectAllButton = null;

        if (this.multiSelect) {
            Rect rAll = Objects.requireNonNull(wl.selectAllBtn());
            Rect rInv = Objects.requireNonNull(wl.invertBtn());
            Rect rNone = Objects.requireNonNull(wl.deselectAllBtn());

            this.selectAllButton = new SleeperButton(
                    rAll.x(), rAll.y(), rAll.w(), rAll.h(),
                    Component.translatable("screen.filter_selection.select_all"),
                    false,
                    btn -> {
                        if (modalTransition.isClosing()) {
                            return;
                        }
                        playClickSound();
                        for (String id : filteredIds) {
                            if (!isOptionLocked(id)) {
                                selectedIds.add(id);
                            }
                        }
                        snapTogglesIfInstant();
                    }
            );
            this.invertButton = new SleeperButton(
                    rInv.x(), rInv.y(), rInv.w(), rInv.h(),
                    Component.translatable("screen.starrailexpress.wayfinder.invert"),
                    false,
                    btn -> {
                        if (modalTransition.isClosing()) {
                            return;
                        }
                        playClickSound();
                        for (String id : filteredIds) {
                            if (isOptionLocked(id)) {
                                continue;
                            }
                            if (selectedIds.contains(id)) {
                                selectedIds.remove(id);
                            } else {
                                selectedIds.add(id);
                            }
                        }
                        snapTogglesIfInstant();
                    }
            );
            this.deselectAllButton = new SleeperButton(
                    rNone.x(), rNone.y(), rNone.w(), rNone.h(),
                    Component.translatable("screen.filter_selection.deselect_all"),
                    false,
                    btn -> {
                        if (modalTransition.isClosing()) {
                            return;
                        }
                        playClickSound();
                        for (String id : filteredIds) {
                            if (!isOptionLocked(id)) {
                                selectedIds.remove(id);
                            }
                        }
                        snapTogglesIfInstant();
                    }
            );

            this.addWidget(this.selectAllButton);
            this.addWidget(this.invertButton);
            this.addWidget(this.deselectAllButton);
        }

        Rect rCancel = wl.cancelBtn();
        Rect rConfirm = wl.confirmBtn();

        this.cancelButton = new SleeperButton(
                rCancel.x(), rCancel.y(), rCancel.w(), rCancel.h(),
                CommonComponents.GUI_CANCEL,
                false,
                btn -> {
                    playClickSound();
                    requestClose();
                }
        );

        Component confirmLabel = this.customConfirmComp != null
                ? this.customConfirmComp
                : Component.translatable(this.multiSelect
                        ? "screen.starrailexpress.wayfinder.save_apply"
                        : "screen.starrailexpress.wayfinder.confirm");

        this.confirmButton = new SleeperButton(
                rConfirm.x(), rConfirm.y(), rConfirm.w(), rConfirm.h(),
                confirmLabel,
                true,
                btn -> {
                    if (modalTransition.isClosing()) {
                        return;
                    }
                    playClickSound();
                    callback.accept(new LinkedHashSet<>(selectedIds));
                    requestClose();
                }
        );

        this.addWidget(this.cancelButton);
        this.addWidget(this.confirmButton);
    }

    private boolean isOptionLocked(String id) {
        OptionMeta meta = this.optionMetas.get(id);
        return meta != null && meta.locked();
    }

    private int resolveOptionBeaconColor(String id) {
        OptionMeta meta = this.optionMetas.get(id);
        int raw = meta != null && meta.beaconColorRgb() != 0 ? meta.beaconColorRgb() : DEFAULT_BEACON_ACCENT;
        return NocturnalUiMotion.liftColorHsl(raw, 0.56f, 0.60f, 0.88f);
    }

    private boolean matchesActiveCategory(String id) {
        if (this.categories.isEmpty() || this.activeCategoryIndex <= 0 || this.activeCategoryIndex >= this.categories.size()) {
            return true;
        }
        String targetCatId = this.categories.get(this.activeCategoryIndex).id();
        OptionMeta meta = this.optionMetas.get(id);
        return meta != null && targetCatId.equals(meta.categoryId());
    }

    private boolean matchesSearchQuery(String id) {
        if (this.searchContent == null || this.searchContent.isBlank()) {
            return true;
        }
        String q = this.searchContent.trim();
        String qLower = q.toLowerCase(Locale.ROOT);
        Component nameComp = this.options.get(id);
        String name = nameComp != null ? TrainHudChrome.cleanPlainText(nameComp) : "";
        return name.toLowerCase(Locale.ROOT).contains(qLower)
                || id.toLowerCase(Locale.ROOT).contains(qLower)
                || PinYinUtils.contains(q, name);
    }

    private void refreshFilteredList() {
        this.filteredIds.clear();
        for (String id : this.options.keySet()) {
            if (matchesActiveCategory(id) && matchesSearchQuery(id)) {
                this.filteredIds.add(id);
            }
        }
        if (!this.multiSelect && this.selectedIds.size() > 1) {
            String keep = this.selectedIds.iterator().next();
            this.selectedIds.clear();
            this.selectedIds.add(keep);
        }
        if (this.filteredIds.isEmpty()) {
            this.highlightedIndex = -1;
        } else if (this.highlightedIndex >= this.filteredIds.size()) {
            this.highlightedIndex = this.filteredIds.size() - 1;
        }
        if (this.layout != null) {
            this.scrollController.clampToMax(this.layout.maxScrollY(this.filteredIds.size()));
        }
        updateActionButtonStates();
    }

    private void updateActionButtonStates() {
        boolean hasFilteredEditable = false;
        for (String id : this.filteredIds) {
            if (!isOptionLocked(id)) {
                hasFilteredEditable = true;
                break;
            }
        }
        if (this.selectAllButton != null) {
            this.selectAllButton.active = this.multiSelect && hasFilteredEditable;
        }
        if (this.invertButton != null) {
            this.invertButton.active = this.multiSelect && hasFilteredEditable;
        }
        if (this.deselectAllButton != null) {
            this.deselectAllButton.active = this.multiSelect && hasFilteredEditable;
        }
    }

    private int countMatchingCategory(int categoryIdx) {
        if (categoryIdx <= 0 || categoryIdx >= this.categories.size()) {
            int total = 0;
            for (String id : this.options.keySet()) {
                if (matchesSearchQuery(id)) {
                    total++;
                }
            }
            return total;
        }
        String catId = this.categories.get(categoryIdx).id();
        int count = 0;
        for (String id : this.options.keySet()) {
            OptionMeta meta = this.optionMetas.get(id);
            if (meta != null && catId.equals(meta.categoryId()) && matchesSearchQuery(id)) {
                count++;
            }
        }
        return count;
    }

    private void snapTogglesIfInstant() {
        if (SleeperModalChrome.isLowMotion() || modalTransition.isAuditFrozen()) {
            for (Map.Entry<String, Spring1D> entry : this.toggleSprings.entrySet()) {
                entry.getValue().snap(this.selectedIds.contains(entry.getKey()) ? 1.0f : 0.0f);
            }
        }
    }

    private void toggleOptionById(String id) {
        if (isOptionLocked(id)) {
            if (this.minecraft != null && this.minecraft.getSoundManager() != null) {
                this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 0.72f));
            }
            return;
        }
        playClickSound();
        if (this.multiSelect) {
            if (this.selectedIds.contains(id)) {
                this.selectedIds.remove(id);
            } else {
                this.selectedIds.add(id);
            }
        } else {
            this.selectedIds.clear();
            this.selectedIds.add(id);
        }
        snapTogglesIfInstant();
    }

    private void playClickSound() {
        if (this.minecraft != null && this.minecraft.getSoundManager() != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
        }
    }

    private void requestClose() {
        if (this.searchWidget != null) {
            this.searchWidget.setFocused(false);
        }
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
        if (this.minecraft == null) {
            return;
        }
        this.minecraft.screen = this.parent;
        this.removed();
        if (this.minecraft.screen != null) {
            this.minecraft.screen.added();
        }
        BufferUploader.reset();
        if (this.minecraft.screen != null) {
            this.minecraft.mouseHandler.releaseMouse();
            KeyMapping.releaseAll();
            this.minecraft.noRender = false;
        } else {
            this.minecraft.getSoundManager().resume();
            this.minecraft.mouseHandler.grabMouse();
        }
        this.minecraft.updateTitle();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ==================== 4. 渲染管线（零 1.21 高斯模糊，零双层压暗） ====================

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // 严格留空：杜绝 1.21 高斯模糊与原版泥土/压暗叠加
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        WayfinderLayout wl = this.layout;
        if (wl == null) {
            return;
        }

        long nowMs = Util.getMillis();
        boolean lowMotion = SleeperModalChrome.isLowMotion();
        float dtSec;
        if (lastFrameMs < 0L) {
            lastFrameMs = nowMs;
            dtSec = 0.016f;
        } else {
            dtSec = Mth.clamp((nowMs - lastFrameMs) / 1000.0f, 0.0f, Spring1D.MAX_DT_SEC);
            lastFrameMs = nowMs;
        }

        modalTransition.update(nowMs, lowMotion);
        int maxScroll = wl.maxScrollY(this.filteredIds.size());
        scrollController.update(nowMs, maxScroll, lowMotion || modalTransition.isAuditFrozen(), 0.0f);

        boolean snapSprings = categorySpringSnapPending || lowMotion || modalTransition.isAuditFrozen();
        syncCategoryIndicatorSprings(
                wl,
                this.activeCategoryIndex,
                this.categoryIndicatorX,
                this.categoryIndicatorW,
                snapSprings,
                dtSec
        );
        categorySpringSnapPending = false;

        for (String id : this.options.keySet()) {
            Spring1D sp = this.toggleSprings.computeIfAbsent(id, k -> new Spring1D(0.0f));
            float target = this.selectedIds.contains(id) ? 1.0f : 0.0f;
            if (lowMotion || modalTransition.isAuditFrozen()) {
                sp.snap(target);
            } else {
                sp.step(target, dtSec, TOGGLE_SPRING_OMEGA, TOGGLE_SPRING_ZETA, false);
            }
        }

        SleeperModalChrome.drawBackdrop(g, this.width, this.height, modalTransition);
        if (modalTransition.alpha() <= 0.004f) {
            return;
        }

        SleeperModalChrome.beginModalContent(g, modalTransition);
        try {
            SleeperModalChrome.drawModalFrame(
                    g, this.font, wl.panel(), wl.closeBtn(), this.titleComp,
                    this.parent != null, mouseX, mouseY
            );

            drawNoticeAndCounterBar(g, wl);
            drawSearchSection(g, wl, mouseX, mouseY, partialTick);
            if (!wl.categoryCapsules().isEmpty()) {
                drawCategoryCapsuleBar(g, wl, mouseX, mouseY);
            }
            drawFacilityTray(g, wl, maxScroll, mouseX, mouseY);
            drawActionToolbar(g, mouseX, mouseY, partialTick);
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }

    private void drawNoticeAndCounterBar(GuiGraphics g, WayfinderLayout wl) {
        Component noticeComp = resolveNoticeComponent();
        Rect noticeRect = wl.noticeRibbon();
        if (noticeComp != null && noticeRect != null) {
            VectorBatch geo = VectorBatch.begin(g);
            geo.fillChamferGradientOctagon(
                    noticeRect.x(), noticeRect.y(), noticeRect.w(), noticeRect.h(),
                    2.0f, 0x9409101E, 0xA8060B15
            );
            geo.strokeChamferOctagonRing(
                    noticeRect.x(), noticeRect.y(), noticeRect.w(), noticeRect.h(),
                    2.0f, 0.72f, 0x488A6A35, 0x3C8A6A35, 0x3047371F
            );
            appendMiniAntiquePadlock(
                    geo,
                    noticeRect.x() + 8.5f,
                    noticeRect.y() + noticeRect.h() * 0.5f,
                    SleeperModalChrome.BRASS_HI,
                    SleeperModalChrome.BRASS
            );
            geo.end();

            String cleanNotice = SleeperModalChrome.truncatePlain(
                    this.font,
                    TrainHudChrome.cleanPlainText(noticeComp),
                    Math.max(40, noticeRect.w() - 21)
            );
            NocturnalUiMotion.drawSafeString(
                    g, this.font, cleanNotice,
                    noticeRect.x() + 16,
                    noticeRect.y() + (noticeRect.h() - 8) / 2,
                    SleeperModalChrome.TEXT_SECONDARY,
                    false
            );
        }

        // Live Counter Badge ("已开启 22 / 22")
        Rect badge = wl.counterBadge();
        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(
                badge.x(), badge.y(), badge.w(), badge.h(),
                2.2f, 0xE0131F3A, 0xEC0B1325
        );
        geo.strokeChamferOctagonRing(
                badge.x(), badge.y(), badge.w(), badge.h(),
                2.2f, 0.80f, 0x88D0A658, 0x728A6A35, 0x5547371F
        );
        geo.diamond(badge.x() + 6.5f, badge.y() + badge.h() * 0.5f, 1.8f, 1.8f, SleeperModalChrome.BRASS_HI);
        geo.end();

        String countLabel = TrainHudChrome.cleanPlainText(Component.translatable(
                "screen.starrailexpress.wayfinder.counter",
                String.valueOf(this.selectedIds.size()),
                String.valueOf(this.options.size())
        ));
        String shown = SleeperModalChrome.truncatePlain(this.font, countLabel, Math.max(24, badge.w() - 14));
        int tx = badge.x() + 11 + Math.max(0, (badge.w() - 13 - this.font.width(shown)) / 2);
        NocturnalUiMotion.drawSafeString(
                g, this.font, shown,
                tx,
                badge.y() + (badge.h() - 8) / 2,
                SleeperModalChrome.BRASS_HI,
                false
        );
    }

    private void drawSearchSection(GuiGraphics g, WayfinderLayout wl, int mouseX, int mouseY, float partialTick) {
        boolean hasQuery = this.searchContent != null && !this.searchContent.isBlank();
        boolean noMatch = hasQuery && this.filteredIds.isEmpty();
        SleeperModalChrome.drawSearchWell(
                g, this.font, wl.searchWell(), wl.searchClearHit(),
                this.searchWidget, noMatch, mouseX, mouseY
        );
        if (this.searchWidget != null && NocturnalUiMotion.currentUiAlpha() >= 0.08f) {
            this.searchWidget.render(g, mouseX, mouseY, partialTick);
        }
    }

    private void drawCategoryCapsuleBar(GuiGraphics g, WayfinderLayout wl, int mouseX, int mouseY) {
        List<Rect> caps = wl.categoryCapsules();
        int n = Math.min(this.categories.size(), caps.size());

        VectorBatch geo = VectorBatch.begin(g);
        for (int i = 0; i < n; i++) {
            Rect r = caps.get(i);
            boolean active = i == this.activeCategoryIndex;
            boolean hov = !modalTransition.isClosing() && r.contains(mouseX, mouseY);
            int top = active ? 0x99162442 : (hov ? 0xC4162442 : 0x8C0A1120);
            int bot = active ? 0xAA0E182E : (hov ? 0xD00E182E : 0x99060B15);
            int bdr = hov ? SleeperModalChrome.BRASS : 0x4E8A6A35;
            geo.fillChamferGradientOctagon(r.x(), r.y(), r.w(), r.h(), 2.2f, top, bot);
            geo.strokeChamferOctagonRing(r.x(), r.y(), r.w(), r.h(), 2.2f, 0.75f, bdr, bdr, 0x3A47371F);
        }

        // Spring1D sliding active antique-brass capsule frame
        CategoryTab activeTab = this.categories.get(Mth.clamp(this.activeCategoryIndex, 0, n - 1));
        int activeAccent = NocturnalUiMotion.liftColorHsl(activeTab.accentColor(), 0.56f, 0.50f, 0.88f);
        float indX = this.categoryIndicatorX.pos();
        float indW = Math.max(16.0f, this.categoryIndicatorW.pos());
        Rect refCap = caps.get(0);
        geo.fillChamferGradientOctagon(indX, refCap.y(), indW, refCap.h(), 2.2f, 0xE621355E, 0xF014213D);
        geo.rect(indX + 3.0f, refCap.y() + 0.9f, indX + indW - 3.0f, refCap.y() + 1.65f, 0x44F4D894);
        geo.strokeChamferOctagonRing(
                indX, refCap.y(), indW, refCap.h(),
                2.2f, 1.0f,
                SleeperModalChrome.BRASS_HI, activeAccent, SleeperModalChrome.BRASS_DIM
        );
        geo.end();

        for (int i = 0; i < n; i++) {
            Rect r = caps.get(i);
            CategoryTab tab = this.categories.get(i);
            boolean active = i == this.activeCategoryIndex;
            boolean hov = !modalTransition.isClosing() && r.contains(mouseX, mouseY);
            int accent = NocturnalUiMotion.liftColorHsl(tab.accentColor(), 0.56f, 0.50f, 0.88f);
            int count = countMatchingCategory(i);

            String label = TrainHudChrome.cleanPlainText(tab.label());
            String full = label + " " + count;
            if (this.font.width(full) > r.w() - 14) {
                full = SleeperModalChrome.truncatePlain(this.font, label, Math.max(18, r.w() - 12));
            }
            int tw = this.font.width(full);
            int totalW = 7 + tw;
            int sx = r.x() + Math.max(3, (r.w() - totalW) / 2);
            TrainHudChrome.drawMicroDiamond(
                    g, sx + 2, r.y() + r.h() / 2,
                    NocturnalUiMotion.modulateArgb(active ? SleeperModalChrome.BRASS_HI : accent)
            );
            int txtColor = active
                    ? SleeperModalChrome.TEXT_CHAMPAGNE
                    : (hov ? 0xFFDAD2BE : SleeperModalChrome.TEXT_SECONDARY);
            NocturnalUiMotion.drawSafeString(
                    g, this.font, full,
                    sx + 7, r.y() + (r.h() - 8) / 2,
                    txtColor, active
            );
        }
    }

    private void drawFacilityTray(GuiGraphics g, WayfinderLayout wl, int maxScroll, int mouseX, int mouseY) {
        SleeperModalChrome.drawRecessedTray(g, wl.tray());
        Rect vp = wl.viewport();

        if (this.filteredIds.isEmpty()) {
            drawEmptyWayfinderState(g, vp);
            return;
        }

        float scrollY = this.scrollController.offset();
        int pitch = wl.rowPitch();
        int rowW = computeWayfinderRowWidth(wl, maxScroll);
        int firstVis = Math.max(0, (int) Math.floor(scrollY / pitch));

        SleeperModalChrome.enableModalScissor(g, vp.x(), vp.y(), vp.right(), vp.bottom());
        try {
            int staggerOrder = 0;
            for (int i = firstVis; i < this.filteredIds.size(); i++) {
                int rowY = Math.round(vp.y() + i * pitch - scrollY);
                if (rowY >= vp.bottom()) {
                    break;
                }
                if (rowY + wl.rowHeight() <= vp.y()) {
                    continue;
                }
                String id = this.filteredIds.get(i);
                Rect rowRect = new Rect(vp.x(), rowY, rowW, wl.rowHeight());
                boolean inViewportMouse = vp.contains(mouseX, mouseY) && !modalTransition.isClosing();
                boolean hovered = inViewportMouse && rowRect.contains(mouseX, mouseY);
                boolean selected = this.selectedIds.contains(id);
                boolean kbFocus = (i == this.highlightedIndex)
                        && (this.searchWidget == null || !this.searchWidget.isFocused());
                int order = Math.min(8, staggerOrder++);

                SleeperModalChrome.renderStaggeredCard(g, modalTransition, order, () ->
                        drawFacilityRow(g, wl, rowRect, id, selected, hovered, kbFocus));
            }
        } finally {
            g.disableScissor();
        }

        if (maxScroll > 0) {
            Rect rail = wl.scrollbarRail();
            boolean railHov = !modalTransition.isClosing()
                    && (mouseX >= rail.x() - 4 && mouseX <= rail.right() + 4
                    && mouseY >= rail.y() && mouseY <= rail.bottom());
            VoyageLedgerArt.drawFineBrassScrollbar(
                    g, rail.x(), rail.y(), rail.h(),
                    scrollY, maxScroll, wl.contentHeight(this.filteredIds.size()), railHov
            );
        }
    }

    private void drawFacilityRow(
            GuiGraphics g,
            WayfinderLayout wl,
            Rect rowRect,
            String id,
            boolean selected,
            boolean hovered,
            boolean kbFocus
    ) {
        boolean locked = isOptionLocked(id);
        int liftedJewel = resolveOptionBeaconColor(id);
        Spring1D toggleSp = this.toggleSprings.get(id);
        float switchT = toggleSp != null ? Mth.clamp(toggleSp.pos(), 0.0f, 1.0f) : (selected ? 1.0f : 0.0f);

        int rx = rowRect.x();
        int ry = rowRect.y();
        int rw = rowRect.w();
        int rh = rowRect.h();

        int rowTop;
        int rowBot;
        int rowBdr;
        if (locked) {
            // Subdue rule-locked rows below editable rows so interactive toggles hold primary visual hierarchy
            rowTop = (hovered || kbFocus) ? 0xDC192032 : 0xCC121725;
            rowBot = (hovered || kbFocus) ? 0xE6111624 : 0xD80A0E18;
            rowBdr = (hovered || kbFocus) ? 0x99B4914E : 0x5C7A6338;
        } else if (selected) {
            rowTop = (hovered || kbFocus) ? 0xEA20335B : 0xDC162544;
            rowBot = (hovered || kbFocus) ? 0xF214223F : 0xE80E182E;
            rowBdr = (hovered || kbFocus) ? SleeperModalChrome.BRASS_HI : 0xAA9E8248;
        } else {
            rowTop = (hovered || kbFocus) ? 0xD414203A : 0xB4090F1D;
            rowBot = (hovered || kbFocus) ? 0xE00D1528 : 0xC4060A14;
            rowBdr = (hovered || kbFocus) ? 0x998A6A35 : 0x468A6A35;
        }

        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(rx, ry, rw, rh, 2.4f, rowTop, rowBot);

        // Left subtle jewel spine matching facility beacon tint
        int spineArgb = selected
                ? liftedJewel
                : TrainHudChrome.lerpColor(0xFF283248, liftedJewel, 0.30f);
        float spineC = NocturnalUiMotion.innerChamfer(2.4f, 0.8f);
        geo.quad(
                rx + 0.8f + spineC, ry + 0.8f, spineArgb,
                rx + 3.2f, ry + 0.8f, spineArgb,
                rx + 3.2f, ry + rh - 0.8f, spineArgb,
                rx + 0.8f + spineC, ry + rh - 0.8f, spineArgb
        );

        geo.strokeChamferOctagonRing(
                rx, ry, rw, rh, 2.4f,
                (hovered || kbFocus) ? 0.92f : 0.78f,
                rowBdr, rowBdr, 0x4847371F
        );

        // (a) Live HSL-calibrated Beacon Jewel Color Chip (11x11 chamfered octagonal jewel setting)
        float chipSize = wl.compact() ? 10.0f : 11.0f;
        float chipX = rx + 7.0f;
        float chipY = ry + (rh - chipSize) * 0.5f;
        int jewelTop = selected ? liftedJewel : TrainHudChrome.lerpColor(0xFF1A2234, liftedJewel, 0.38f);
        int jewelBot = TrainHudChrome.lerpColor(jewelTop, 0xFF050811, 0.38f);
        int bezelCol = selected ? SleeperModalChrome.BRASS_HI : 0x888A6A35;

        geo.fillChamferOctagon(chipX - 1.0f, chipY - 1.0f, chipSize + 2.0f, chipSize + 2.0f, 2.2f, 0xD8050811);
        geo.fillChamferGradientOctagon(chipX, chipY, chipSize, chipSize, 1.8f, jewelTop, jewelBot);
        geo.strokeChamferOctagonRing(chipX, chipY, chipSize, chipSize, 1.8f, 0.78f, bezelCol, bezelCol, 0x6647371F);
        geo.diamond(
                chipX + chipSize * 0.36f,
                chipY + chipSize * 0.36f,
                1.35f, 1.35f,
                selected ? 0xCCFFFFFF : 0x55FFFFFF
        );

        // (c) Right Control: Engraved Antique-Brass Padlock Seal | Spring1D Brass Toggle Switch | Single-Select Chevron
        int rightControlLeft;
        if (locked) {
            String rawLockTxt = TrainHudChrome.cleanPlainText(
                    Component.translatable("screen.starrailexpress.wayfinder.locked_tag"));
            int lockTxtW = this.font.width(rawLockTxt);
            int lockPillW = Math.max(50, lockTxtW + 20);
            int lockPillH = wl.compact() ? 12 : 13;
            int lockPillX = rx + rw - 7 - lockPillW;
            int lockPillY = ry + (rh - lockPillH) / 2;
            rightControlLeft = lockPillX;

            geo.fillChamferGradientOctagon(
                    lockPillX, lockPillY, lockPillW, lockPillH,
                    2.0f, 0xF02B2113, 0xF618120A
            );
            geo.rect(
                    lockPillX + 2.4f, lockPillY + 0.85f,
                    lockPillX + lockPillW - 2.4f, lockPillY + 1.55f,
                    0x40F4D894
            );
            geo.strokeChamferOctagonRing(
                    lockPillX, lockPillY, lockPillW, lockPillH,
                    2.0f, 0.85f,
                    SleeperModalChrome.BRASS_HI, SleeperModalChrome.BRASS, 0x9947371F
            );
            appendMiniAntiquePadlock(
                    geo,
                    lockPillX + 8.0f,
                    lockPillY + lockPillH * 0.5f,
                    SleeperModalChrome.BRASS_HI,
                    SleeperModalChrome.BRASS
            );
            geo.end();

            int textRegionX = lockPillX + 14;
            int textRegionW = Math.max(20, lockPillW - 17);
            String lockTxt = SleeperModalChrome.truncatePlain(this.font, rawLockTxt, textRegionW);
            NocturnalUiMotion.drawSafeString(
                    g, this.font, lockTxt,
                    textRegionX + Math.max(0, (textRegionW - this.font.width(lockTxt)) / 2),
                    lockPillY + (lockPillH - 8) / 2,
                    SleeperModalChrome.BRASS_HI,
                    false
            );
        } else if (this.multiSelect) {
            int swW = 26;
            int swH = wl.compact() ? 11 : 12;
            int swX = rx + rw - 8 - swW;
            int swY = ry + (rh - swH) / 2;
            rightControlLeft = swX;

            int trackFill = TrainHudChrome.lerpColor(0xEE070B15, 0xEE183C33, switchT);
            int trackBdr = TrainHudChrome.lerpColor(0x886A6E7D, SleeperModalChrome.BRASS_HI, switchT);
            geo.fillChamferOctagon(swX, swY, swW, swH, 2.2f, trackFill);
            geo.strokeChamferOctagonRing(swX, swY, swW, swH, 2.2f, 0.82f, trackBdr, trackBdr, trackBdr);

            float thumbPad = 1.6f;
            float thumbH = swH - thumbPad * 2.0f;
            float thumbW = 10.6f;
            float thumbX = Mth.lerp(switchT, swX + thumbPad, swX + swW - thumbPad - thumbW);
            float thumbY = swY + thumbPad;
            int thumbTop = TrainHudChrome.lerpColor(0xFF7D8599, SleeperModalChrome.BRASS_HI, switchT);
            int thumbBot = TrainHudChrome.lerpColor(0xFF4F5668, SleeperModalChrome.BRASS, switchT);
            geo.fillChamferGradientOctagon(thumbX, thumbY, thumbW, thumbH, 1.5f, thumbTop, thumbBot);
            geo.diamond(
                    thumbX + thumbW * 0.5f,
                    thumbY + thumbH * 0.5f,
                    1.15f, 1.15f,
                    switchT > 0.5f ? 0xFF281D0C : 0xFF1F2430
            );
            geo.end();
        } else {
            rightControlLeft = rx + rw - 22;
            float cx = rx + rw - 12.0f;
            float cy = ry + rh * 0.5f;
            if (selected) {
                geo.diamond(cx, cy, 4.0f, 4.0f, 0x40F4D894);
                geo.diamond(cx, cy, 2.5f, 2.5f, SleeperModalChrome.BRASS_HI);
            } else {
                geo.hollowDiamond(cx, cy, 2.6f, 2.6f, 0.78f, hovered ? SleeperModalChrome.BRASS : 0x778A6A35);
            }
            geo.end();
        }

        // Optional Category Micro-Tag (shown on "ALL" tab when sufficient horizontal space exists)
        int tagRightLimit = rightControlLeft - 6;
        OptionMeta meta = this.optionMetas.get(id);
        CategoryTab rowCat = (meta != null && meta.categoryId() != null) ? this.categoryById.get(meta.categoryId()) : null;
        if (rowCat != null && this.activeCategoryIndex == 0) {
            String catText = TrainHudChrome.cleanPlainText(rowCat.label());
            int catTextW = this.font.width(catText);
            int pillW = catTextW + 10;
            if (tagRightLimit - pillW >= rx + 118) {
                int pillH = wl.compact() ? 11 : 12;
                int pillX = tagRightLimit - pillW;
                int pillY = ry + (rh - pillH) / 2;
                int catAccent = NocturnalUiMotion.liftColorHsl(rowCat.accentColor(), 0.56f, 0.45f, 0.85f);

                VectorBatch tagGeo = VectorBatch.begin(g);
                tagGeo.fillChamferOctagon(pillX, pillY, pillW, pillH, 1.8f, 0xAA080E1C);
                tagGeo.strokeChamferOctagonRing(
                        pillX, pillY, pillW, pillH,
                        1.8f, 0.68f,
                        TrainHudChrome.withFixedAlpha(catAccent, 0x78),
                        TrainHudChrome.withFixedAlpha(catAccent, 0x62),
                        0x4447371F
                );
                tagGeo.end();

                NocturnalUiMotion.drawSafeString(
                        g, this.font, catText,
                        pillX + (pillW - catTextW) / 2,
                        pillY + (pillH - 8) / 2,
                        selected ? catAccent : SleeperModalChrome.TEXT_MUTED,
                        false
                );
                tagRightLimit = pillX - 6;
            }
        }

        // (b) 1.0f Integer-Pixel Facility Display Title
        int titleX = rx + 23;
        int maxTitleW = Math.max(40, tagRightLimit - titleX);
        Component nameComp = this.options.get(id);
        String cleanName = nameComp != null ? TrainHudChrome.cleanPlainText(nameComp) : id;
        String shownTitle = SleeperModalChrome.truncatePlain(this.font, cleanName, maxTitleW);
        int titleColor = locked
                ? SleeperModalChrome.BRASS_HI
                : (selected
                        ? ((hovered || kbFocus) ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_CHAMPAGNE)
                        : ((hovered || kbFocus) ? SleeperModalChrome.TEXT_CHAMPAGNE : 0xFF93A1BC));
        NocturnalUiMotion.drawSafeString(
                g, this.font, shownTitle,
                titleX,
                ry + (rh - 8) / 2,
                titleColor,
                selected || locked
        );
    }

    private void drawEmptyWayfinderState(GuiGraphics g, Rect vp) {
        int cx = vp.x() + vp.w() / 2;
        int cy = vp.y() + vp.h() / 2 - 8;

        VectorBatch geo = VectorBatch.begin(g);
        geo.ring(cx, cy, 10.5f, 11.8f, 20, 0x668A6A35);
        geo.hollowDiamond(cx, cy, 6.5f, 6.5f, 0.85f, 0x99D0A658);
        geo.diamond(cx, cy, 2.0f, 2.0f, SleeperModalChrome.BRASS_HI);
        geo.end();

        String emptyText = SleeperModalChrome.truncatePlain(
                this.font,
                TrainHudChrome.cleanPlainText(Component.translatable("screen.starrailexpress.wayfinder.empty")),
                Math.max(60, vp.w() - 16)
        );
        NocturnalUiMotion.drawSafeString(
                g, this.font, emptyText,
                cx - this.font.width(emptyText) / 2,
                cy + 16,
                SleeperModalChrome.TEXT_MUTED,
                false
        );
    }

    private void drawActionToolbar(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (this.selectAllButton != null) {
            this.selectAllButton.render(g, mouseX, mouseY, partialTick);
        }
        if (this.invertButton != null) {
            this.invertButton.render(g, mouseX, mouseY, partialTick);
        }
        if (this.deselectAllButton != null) {
            this.deselectAllButton.render(g, mouseX, mouseY, partialTick);
        }
        if (this.cancelButton != null) {
            this.cancelButton.render(g, mouseX, mouseY, partialTick);
        }
        if (this.confirmButton != null) {
            this.confirmButton.render(g, mouseX, mouseY, partialTick);
        }
    }

    /**
     * Appends a crisp procedural miniature antique-brass padlock emblem (shackle arc + beveled lock body + keyhole).
     */
    public static void appendMiniAntiquePadlock(
            VectorBatch geo, float cx, float cy, int shackleArgb, int bodyArgb) {
        geo.ring(cx, cy - 1.7f, 1.55f, 2.45f, 10, shackleArgb);
        geo.fillChamferGradientOctagon(cx - 3.2f, cy - 1.1f, 6.4f, 5.2f, 1.1f, shackleArgb, bodyArgb);
        geo.strokeChamferOctagonRing(cx - 3.2f, cy - 1.1f, 6.4f, 5.2f, 1.1f, 0.55f, shackleArgb, bodyArgb, 0xFF47371F);
        geo.diamond(cx, cy + 1.0f, 0.85f, 0.85f, 0xFF0A0E1A);
        geo.rect(cx - 0.38f, cy + 1.1f, cx + 0.38f, cy + 2.8f, 0xFF0A0E1A);
    }

    // ==================== 5. 鼠标、滚轮与全键盘无障碍交互 ====================

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (modalTransition.isClosing()) {
            return true;
        }
        WayfinderLayout wl = this.layout;
        if (wl != null && button == 0) {
            if (wl.closeBtn().contains(mx, my)) {
                playClickSound();
                requestClose();
                return true;
            }

            if (this.searchWidget != null && !this.searchWidget.getValue().isEmpty()
                    && wl.searchClearHit().contains(mx, my)) {
                playClickSound();
                this.searchWidget.setValue("");
                this.searchWidget.setFocused(true);
                setFocused(this.searchWidget);
                return true;
            }

            if (wl.searchWell().contains(mx, my) && this.searchWidget != null) {
                this.searchWidget.setFocused(true);
                setFocused(this.searchWidget);
                this.searchWidget.mouseClicked(mx, my, button);
                return true;
            }

            List<Rect> caps = wl.categoryCapsules();
            for (int i = 0; i < caps.size() && i < this.categories.size(); i++) {
                if (caps.get(i).contains(mx, my)) {
                    if (this.activeCategoryIndex != i) {
                        playClickSound();
                        this.activeCategoryIndex = i;
                        this.scrollController.reset();
                        refreshFilteredList();
                    }
                    if (this.searchWidget != null) {
                        this.searchWidget.setFocused(false);
                    }
                    setFocused(null);
                    return true;
                }
            }

            int maxScroll = wl.maxScrollY(this.filteredIds.size());
            if (maxScroll > 0 && this.scrollController.mouseClickedTrack(
                    mx, my, wl.scrollbarRail(), false, wl.viewport().h(), wl.contentHeight(this.filteredIds.size()))) {
                return true;
            }

            if (wl.viewport().contains(mx, my) && !this.filteredIds.isEmpty()) {
                float scrollY = this.scrollController.offset();
                int pitch = wl.rowPitch();
                int rowW = computeWayfinderRowWidth(wl, maxScroll);
                int relIdx = (int) Math.floor((my - wl.viewport().y() + scrollY) / pitch);
                if (relIdx >= 0 && relIdx < this.filteredIds.size()) {
                    int rowTop = Math.round(wl.viewport().y() + relIdx * pitch - scrollY);
                    Rect rowRect = new Rect(wl.viewport().x(), rowTop, rowW, wl.rowHeight());
                    if (rowRect.contains(mx, my)) {
                        this.highlightedIndex = relIdx;
                        toggleOptionById(this.filteredIds.get(relIdx));
                        if (this.searchWidget != null) {
                            this.searchWidget.setFocused(false);
                        }
                        setFocused(null);
                        return true;
                    }
                }
            }
        }

        boolean handled = super.mouseClicked(mx, my, button);
        if (this.searchWidget != null && getFocused() != this.searchWidget) {
            this.searchWidget.setFocused(false);
        }
        return handled;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        WayfinderLayout wl = this.layout;
        if (wl != null && this.scrollController.mouseDraggedTrack(
                mx, my, wl.scrollbarRail(), false, wl.viewport().h(), wl.contentHeight(this.filteredIds.size()))) {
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
        WayfinderLayout wl = this.layout;
        if (wl != null && wl.tray().contains(mx, my)) {
            int maxScroll = wl.maxScrollY(this.filteredIds.size());
            if (this.scrollController.scrollBy(scrollY, wl.rowPitch() * 1.35f, maxScroll, Util.getMillis())) {
                return true;
            }
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (modalTransition.isClosing()) {
            return true;
        }
        if (this.searchWidget != null && !this.searchWidget.isFocused() && !Character.isISOControl(codePoint)) {
            this.searchWidget.setFocused(true);
            setFocused(this.searchWidget);
            return this.searchWidget.charTyped(codePoint, modifiers);
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (SleeperModalChrome.handleGlobalHotkeys(keyCode)) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (this.searchWidget != null && !this.searchWidget.getValue().isEmpty()) {
                this.searchWidget.setValue("");
                return true;
            }
            requestClose();
            return true;
        }

        if (this.searchWidget != null && this.searchWidget.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_UP
                    || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                this.searchWidget.setFocused(false);
                setFocused(null);
                if (this.highlightedIndex < 0 && !this.filteredIds.isEmpty()) {
                    this.highlightedIndex = 0;
                }
                if (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_UP) {
                    return true;
                }
            } else {
                return this.searchWidget.keyPressed(keyCode, scanCode, modifiers);
            }
        }

        if (!(getFocused() instanceof SleeperButton)) {
            if ((keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_RIGHT) && this.categories.size() > 1) {
                int delta = keyCode == GLFW.GLFW_KEY_LEFT ? -1 : 1;
                this.activeCategoryIndex = (this.activeCategoryIndex + delta + this.categories.size()) % this.categories.size();
                playClickSound();
                this.scrollController.reset();
                refreshFilteredList();
                return true;
            }
            if ((keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_DOWN) && !this.filteredIds.isEmpty()) {
                if (this.highlightedIndex < 0) {
                    this.highlightedIndex = 0;
                } else {
                    this.highlightedIndex = keyCode == GLFW.GLFW_KEY_UP
                            ? Math.max(0, this.highlightedIndex - 1)
                            : Math.min(this.filteredIds.size() - 1, this.highlightedIndex + 1);
                }
                ensureHighlightedRowVisible();
                return true;
            }
            if ((keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)
                    && this.highlightedIndex >= 0 && this.highlightedIndex < this.filteredIds.size()) {
                toggleOptionById(this.filteredIds.get(this.highlightedIndex));
                return true;
            }
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void ensureHighlightedRowVisible() {
        WayfinderLayout wl = this.layout;
        if (wl == null || this.highlightedIndex < 0 || this.highlightedIndex >= this.filteredIds.size()) {
            return;
        }
        int pitch = wl.rowPitch();
        float start = this.highlightedIndex * pitch;
        float end = start + wl.rowHeight();
        this.scrollController.ensureVisible(start, end, wl.viewport().h(), wl.maxScrollY(this.filteredIds.size()));
    }

    // ==================== 6. 100% 向后兼容 Builder 与 .show(Minecraft) ====================

    public static Builder builder(@Nullable Screen parent) {
        return new Builder(parent);
    }

    public static class Builder {
        private final @Nullable Screen parent;
        private Component title = Component.empty();
        private Component subtitle = Component.empty();
        private LinkedHashMap<String, Component> options = new LinkedHashMap<>();
        private boolean multiSelect = false;
        private Consumer<Set<String>> callback = ids -> {
        };
        private Set<String> defaultSelections = new LinkedHashSet<>();
        private final List<CategoryTab> categories = new ArrayList<>();
        private final Map<String, OptionMeta> optionMetas = new LinkedHashMap<>();
        private @Nullable Component mandatoryNotice = null;
        private @Nullable Component confirmLabel = null;

        public Builder(@Nullable Screen parent) {
            this.parent = parent;
        }

        public Builder title(Component title) {
            this.title = title != null ? title : Component.empty();
            return this;
        }

        public Builder subtitle(Component subtitle) {
            this.subtitle = subtitle != null ? subtitle : Component.empty();
            return this;
        }

        public Builder options(Map<String, Component> options) {
            this.options = options != null ? new LinkedHashMap<>(options) : new LinkedHashMap<>();
            return this;
        }

        public Builder addOption(String id, Component displayName) {
            this.options.put(id, displayName);
            return this;
        }

        public Builder multiSelect(boolean multiSelect) {
            this.multiSelect = multiSelect;
            return this;
        }

        public Builder callback(Consumer<Set<String>> callback) {
            this.callback = Objects.requireNonNull(callback, "callback cannot be null");
            return this;
        }

        public Builder defaultSelections(Set<String> selections) {
            this.defaultSelections = selections != null ? new LinkedHashSet<>(selections) : new LinkedHashSet<>();
            return this;
        }

        public Builder addDefaultSelection(String id) {
            this.defaultSelections.add(id);
            return this;
        }

        public Builder categories(List<CategoryTab> categories) {
            this.categories.clear();
            if (categories != null) {
                this.categories.addAll(categories);
            }
            return this;
        }

        public Builder addCategory(String id, Component label, int accentColor) {
            this.categories.add(new CategoryTab(id, label, accentColor));
            return this;
        }

        public Builder optionMeta(String optionId, @Nullable String categoryId, int beaconColorRgb, boolean locked) {
            this.optionMetas.put(optionId, new OptionMeta(categoryId, beaconColorRgb, locked));
            return this;
        }

        public Builder optionMetas(Map<String, OptionMeta> metas) {
            this.optionMetas.clear();
            if (metas != null) {
                this.optionMetas.putAll(metas);
            }
            return this;
        }

        public Builder mandatoryNotice(@Nullable Component notice) {
            this.mandatoryNotice = notice;
            return this;
        }

        public Builder confirmLabel(@Nullable Component confirmLabel) {
            this.confirmLabel = confirmLabel;
            return this;
        }

        public FilterSelectionScreen build() {
            return new FilterSelectionScreen(
                    title, subtitle, parent, options, multiSelect, callback,
                    defaultSelections, categories, optionMetas, mandatoryNotice, confirmLabel
            );
        }
    }

    public void show(Minecraft minecraft) {
        Objects.requireNonNull(minecraft, "minecraft cannot be null");
        OptimizedTextRenderer.INSTANCE.markTickDirty();
        minecraft.screen = this;
        this.added();
        BufferUploader.reset();
        minecraft.mouseHandler.releaseMouse();
        KeyMapping.releaseAll();
        this.init(minecraft, minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight());
        minecraft.noRender = false;
    }
}
