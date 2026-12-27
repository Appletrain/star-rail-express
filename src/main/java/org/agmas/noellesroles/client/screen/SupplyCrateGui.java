// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.Spring1D;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.SleeperButton;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.utils.client.betterrender.OptimizedTextRenderer;
import net.exmo.sre.record.client.VoyageLedgerArt;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.agmas.noellesroles.content.block_entity.SupplyCrateBlockEntity;
import org.agmas.noellesroles.packet.SupplyCrateSaveConfigC2SPacket;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * 「车厢军需物资配给台账 (Carriage Munitions & Supply Ledger)」
 *
 * <p>零原版黑框 {@code EditBox} / {@code Checkbox} / 粗黄滚动条，100% 统一于
 * {@link SleeperModalChrome} 午夜摩洛哥皮革与双层拉丝黄铜主匣体；支持实时注册表物品图标预览、
 * 内凹吉洛施暗纹输入槽、无碰撞右侧单位徽章、{@link Spring1D} 切角黄铜拨动开关及
 * {@link VoyageLedgerArt#drawFineBrassScrollbar} 3px 拉丝黄铜细轨。</p>
 */
@Environment(EnvType.CLIENT)
public class SupplyCrateGui extends Screen {

    public static final int VISIBLE_ROWS = 4;
    public static final int MAX_SUPPLY_ENTRIES = 64;
    public static final int MAX_ITEM_ID_LENGTH = 256;

    private final BlockPos blockPos;
    private final List<ItemConfigRow> itemRows = new ArrayList<>();

    private String intervalSecondsText;
    private boolean refreshAllSimultaneously;
    private boolean sharedSupplies;
    private boolean worldEntitySyncedOnce = false;

    private int scrollOffset = 0;
    private int maxScroll = 0;
    private boolean isDraggingScroll = false;
    private double dragStartY = 0.0;
    private int dragStartOffset = 0;

    private final ModalTransition modalTransition = new ModalTransition();
    private final Spring1D refreshAllToggleSpring = new Spring1D(0.0f);
    private final Spring1D sharedToggleSpring = new Spring1D(0.0f);
    private boolean transitionInitialized = false;
    private long lastFrameMs = -1L;

    private @Nullable LedgerLayout layout;
    private @Nullable EditBox intervalInput;
    private @Nullable SleeperButton addRowButton;
    private @Nullable SleeperButton saveButton;

    public SupplyCrateGui(BlockPos blockPos, SupplyCrateBlockEntity crate) {
        super(Component.translatable("gui.noellesroles.supply_crate.title"));
        this.blockPos = blockPos;
        if (crate != null) {
            for (var entry : crate.getConfigItems()) {
                if (this.itemRows.size() >= MAX_SUPPLY_ENTRIES) {
                    break;
                }
                this.itemRows.add(new ItemConfigRow(entry.itemId(), entry.count(), entry.probability()));
            }
            int secs = Math.max(1, crate.getRefreshIntervalTicks() / 20);
            this.intervalSecondsText = String.valueOf(secs);
            this.refreshAllSimultaneously = crate.isRefreshAllSimultaneously();
            this.sharedSupplies = crate.isSharedSupplies();
        } else {
            this.intervalSecondsText = "10";
            this.refreshAllSimultaneously = false;
            this.sharedSupplies = false;
        }
        if (this.itemRows.isEmpty()) {
            this.itemRows.add(new ItemConfigRow("minecraft:apple", 1, 1.0));
        }
        this.refreshAllToggleSpring.snap(this.refreshAllSimultaneously ? 1.0f : 0.0f);
        this.sharedToggleSpring.snap(this.sharedSupplies ? 1.0f : 0.0f);
    }

    // ==================== 1. 审计与纯函数双分辨率台账几何求解器 ====================

    public ModalTransition modalTransition() {
        return modalTransition;
    }

    public void seekModalTransitionForAudit(float normalizedPhase, boolean exiting) {
        SleeperModalChrome.registerActiveTransition(modalTransition);
        modalTransition.seekForAudit(normalizedPhase, exiting);
    }

    public record RowSlotLayout(
            Rect rowBounds,
            Rect iconSlot,
            Rect idWell,
            Rect idEdit,
            Rect qtyWell,
            Rect qtyEdit,
            Rect probWell,
            Rect probEdit,
            Rect deleteBtn
    ) {
    }

    public record LedgerLayout(
            Rect panel,
            Rect header,
            Rect closeBtn,
            Rect leftHeaderBar,
            Rect listTray,
            List<RowSlotLayout> visibleRows,
            Rect scrollbarRail,
            Rect addRowBtn,
            Rect countBadge,
            Rect rightPane,
            Rect intervalLabelBounds,
            Rect intervalWell,
            Rect intervalEdit,
            Rect intervalUnitBadge,
            Rect refreshAllRow,
            Rect refreshAllSwitch,
            Rect sharedRow,
            Rect sharedSwitch,
            Rect saveBtn,
            int idColX,
            int qtyColX,
            int probColX,
            boolean compact
    ) {
    }

    /**
     * Solves responsive two-pane munitions ledger bounds across {@code 960x540}, {@code 854x480},
     * {@code 640x360}, {@code 480x270}, and {@code 427x240}, guaranteeing
     * {@code panel.bottom() <= screenH - 28}, wide borderless ID input wells (so {@code minecraft:golden_apple}
     * is readable without truncation), and a dedicated non-overlapping right unit-suffix badge inside
     * the refresh interval well.
     */
    public static LedgerLayout solveLedgerLayout(int screenW, int screenH) {
        boolean compact = screenH <= 295 || screenW < 525;
        boolean ultraCompact = screenH < 252 || screenW < 455;

        int targetPanelW = ultraCompact ? 411 : (compact ? 454 : 506);
        int panelW = Math.min(Math.max(360, screenW - 16), targetPanelW);
        int padX = compact ? 9 : 12;
        int paneGap = compact ? 8 : 10;

        int headerH = SleeperModalChrome.HEADER_HEIGHT; // 26px
        int gapAfterHeader = ultraCompact ? 2 : (compact ? 3 : 5);
        int colHeaderH = compact ? 12 : 14;
        int gapAfterColHeader = compact ? 2 : 3;

        int rowH = ultraCompact ? 19 : (compact ? 20 : 24);
        int rowGap = compact ? 3 : 4;
        int trayPadV = compact ? 4 : 6;
        int listTrayH = trayPadV * 2 + VISIBLE_ROWS * rowH + (VISIBLE_ROWS - 1) * rowGap;

        int gapBelowTray = compact ? 4 : 5;
        int addBtnH = compact ? 17 : 19;
        int bottomPad = ultraCompact ? 4 : (compact ? 5 : 7);

        int panelH = headerH + gapAfterHeader
                + colHeaderH + gapAfterColHeader
                + listTrayH + gapBelowTray
                + addBtnH + bottomPad;

        int safeTop = ultraCompact ? 10 : (compact ? 14 : 18);
        int maxBottom = Math.max(safeTop + 150, screenH - 28);
        int panelX = (screenW - panelW) / 2;
        int panelY;
        if (panelH <= maxBottom - safeTop) {
            panelY = safeTop + (maxBottom - safeTop - panelH) / 2;
        } else {
            panelY = Math.max(4, maxBottom - panelH);
        }

        Rect panel = new Rect(panelX, panelY, panelW, panelH);
        Rect header = new Rect(panelX, panelY, panelW, headerH);
        Rect closeBtn = new Rect(panelX + panelW - 22, panelY + 5, 16, 16);

        int innerW = panelW - padX * 2;
        int rightPaneW = ultraCompact ? 132 : (compact ? 148 : 168);
        int leftPaneW = innerW - rightPaneW - paneGap;

        int contentTopY = panelY + headerH + gapAfterHeader;
        int leftX = panelX + padX;
        int rightX = leftX + leftPaneW + paneGap;

        Rect leftHeaderBar = new Rect(leftX, contentTopY, leftPaneW, colHeaderH);
        int trayY = leftHeaderBar.bottom() + gapAfterColHeader;
        Rect listTray = new Rect(leftX, trayY, leftPaneW, listTrayH);

        // Inside listTray: [iconSlot] [idWell] [qtyWell] [probWell] [deleteBtn] + [3px fine scrollbar]
        int trayPadL = compact ? 5 : 7;
        int trayPadR = compact ? 8 : 10; // reserves right lane for 3px fine brass scrollbar
        int rowUsableW = listTray.w() - trayPadL - trayPadR;

        int iconSize = compact ? 18 : 20;
        int cellGap = compact ? 3 : 4;
        int qtyWellW = ultraCompact ? 30 : (compact ? 34 : 38);
        int probWellW = ultraCompact ? 40 : (compact ? 45 : 50);
        int delSize = compact ? 17 : 18;
        int wellH = compact ? 18 : 20;

        int fixedW = iconSize + qtyWellW + probWellW + delSize + cellGap * 4;
        int idWellW = Math.max(88, rowUsableW - fixedW);

        int rowStartX = listTray.x() + trayPadL;
        int idColX = rowStartX + iconSize + cellGap;
        int qtyColX = idColX + idWellW + cellGap;
        int probColX = qtyColX + qtyWellW + cellGap;
        int delColX = probColX + probWellW + cellGap;

        List<RowSlotLayout> rows = new ArrayList<>(VISIBLE_ROWS);
        for (int i = 0; i < VISIBLE_ROWS; i++) {
            int ry = listTray.y() + trayPadV + i * (rowH + rowGap);
            Rect rowBounds = new Rect(rowStartX, ry, rowUsableW, rowH);
            int iconY = ry + (rowH - iconSize) / 2;
            int wellY = ry + (rowH - wellH) / 2;
            int editY = wellY + (wellH - 8) / 2;
            int delY = ry + (rowH - delSize) / 2;

            Rect iconSlot = new Rect(rowStartX, iconY, iconSize, iconSize);
            Rect idWell = new Rect(idColX, wellY, idWellW, wellH);
            Rect idEdit = new Rect(idColX + 4, editY, idWellW - 8, 10);

            Rect qtyWell = new Rect(qtyColX, wellY, qtyWellW, wellH);
            Rect qtyEdit = new Rect(qtyColX + 4, editY, qtyWellW - 8, 10);

            Rect probWell = new Rect(probColX, wellY, probWellW, wellH);
            Rect probEdit = new Rect(probColX + 4, editY, probWellW - 8, 10);

            Rect deleteBtn = new Rect(delColX, delY, delSize, delSize);
            rows.add(new RowSlotLayout(
                    rowBounds, iconSlot, idWell, idEdit, qtyWell, qtyEdit, probWell, probEdit, deleteBtn));
        }

        Rect scrollbarRail = new Rect(listTray.right() - 5, listTray.y() + trayPadV, 3, listTrayH - trayPadV * 2);

        int bottomBarY = listTray.bottom() + gapBelowTray;
        int countBadgeW = compact ? 48 : 54;
        int addBtnW = Math.min(leftPaneW - countBadgeW - 6, compact ? 124 : 142);
        Rect addRowBtn = new Rect(leftX, bottomBarY, addBtnW, addBtnH);
        Rect countBadge = new Rect(leftX + leftPaneW - countBadgeW, bottomBarY, countBadgeW, addBtnH);

        // Right Inspector Pane spanning from contentTopY down to bottomBarY + addBtnH
        int rightPaneH = (bottomBarY + addBtnH) - contentTopY;
        Rect rightPane = new Rect(rightX, contentTopY, rightPaneW, rightPaneH);

        int rPad = compact ? 7 : 9;
        int rInnerX = rightPane.x() + rPad;
        int rInnerW = rightPane.w() - rPad * 2;

        int rCursorY = rightPane.y() + (compact ? 18 : 22);
        Rect intervalLabelBounds = new Rect(rInnerX, rCursorY, rInnerW, 10);
        rCursorY += (compact ? 11 : 13);

        int intervalWellH = compact ? 18 : 20;
        Rect intervalWell = new Rect(rInnerX, rCursorY, rInnerW, intervalWellH);
        int unitBadgeW = compact ? 28 : 34;
        Rect intervalUnitBadge = new Rect(
                intervalWell.right() - unitBadgeW - 2,
                intervalWell.y() + 2,
                unitBadgeW,
                intervalWell.h() - 4);
        Rect intervalEdit = new Rect(
                intervalWell.x() + 5,
                intervalWell.y() + (intervalWellH - 8) / 2,
                Math.max(32, intervalUnitBadge.x() - 5 - (intervalWell.x() + 5)),
                10);

        rCursorY = intervalWell.bottom() + (compact ? 6 : 9);
        int toggleRowH = compact ? 20 : 23;
        int switchW = compact ? 26 : 28;
        int switchH = compact ? 13 : 14;

        Rect refreshAllRow = new Rect(rInnerX, rCursorY, rInnerW, toggleRowH);
        Rect refreshAllSwitch = new Rect(
                refreshAllRow.right() - switchW - 4,
                refreshAllRow.y() + (toggleRowH - switchH) / 2,
                switchW, switchH);

        rCursorY = refreshAllRow.bottom() + (compact ? 4 : 6);
        Rect sharedRow = new Rect(rInnerX, rCursorY, rInnerW, toggleRowH);
        Rect sharedSwitch = new Rect(
                sharedRow.right() - switchW - 4,
                sharedRow.y() + (toggleRowH - switchH) / 2,
                switchW, switchH);

        int saveBtnH = compact ? 18 : 20;
        Rect saveBtn = new Rect(rInnerX, rightPane.bottom() - rPad - saveBtnH, rInnerW, saveBtnH);

        return new LedgerLayout(
                panel, header, closeBtn, leftHeaderBar, listTray,
                Collections.unmodifiableList(rows), scrollbarRail, addRowBtn, countBadge,
                rightPane, intervalLabelBounds, intervalWell, intervalEdit, intervalUnitBadge,
                refreshAllRow, refreshAllSwitch, sharedRow, sharedSwitch, saveBtn,
                idColX, qtyColX, probColX, compact
        );
    }

    // ==================== 2. 生命周期与控件构建 ====================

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

        loadExistingConfigFromWorldOnce();
        this.layout = solveLedgerLayout(this.width, this.height);
        recalcMaxScroll();
        this.scrollOffset = Mth.clamp(this.scrollOffset, 0, this.maxScroll);

        clearWidgets();
        LedgerLayout ll = this.layout;

        this.intervalInput = createBorderlessWellEditBox(
                ll.intervalEdit(),
                Component.translatable("gui.noellesroles.supply_crate.interval"),
                this.intervalSecondsText,
                8);
        this.intervalInput.setResponder(val -> this.intervalSecondsText = val);
        addWidget(this.intervalInput);

        this.addRowButton = new SleeperButton(
                ll.addRowBtn().x(), ll.addRowBtn().y(), ll.addRowBtn().w(), ll.addRowBtn().h(),
                Component.translatable("gui.noellesroles.supply_crate.add_row"),
                false,
                btn -> addNewRow());
        this.addRowButton.active = this.itemRows.size() < MAX_SUPPLY_ENTRIES;
        addWidget(this.addRowButton);

        this.saveButton = new SleeperButton(
                ll.saveBtn().x(), ll.saveBtn().y(), ll.saveBtn().w(), ll.saveBtn().h(),
                Component.translatable("gui.noellesroles.supply_crate.save"),
                true,
                btn -> saveConfig());
        addWidget(this.saveButton);

        rebuildItemRowWidgets();
    }

    private EditBox createBorderlessWellEditBox(Rect bounds, Component narrationTitle, String initialVal, int maxLen) {
        EditBox box = new EditBox(this.font, bounds.x(), bounds.y(), bounds.w(), bounds.h(), narrationTitle);
        box.setBordered(false);
        box.setMaxLength(maxLen);
        box.setTextColor(SleeperModalChrome.TEXT_CHAMPAGNE);
        box.setTextColorUneditable(SleeperModalChrome.TEXT_MUTED);
        box.setValue(initialVal != null ? initialVal : "");
        return box;
    }

    private void loadExistingConfigFromWorldOnce() {
        if (worldEntitySyncedOnce) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || this.blockPos == null) {
            return;
        }
        BlockEntity be = mc.level.getBlockEntity(this.blockPos);
        if (be instanceof SupplyCrateBlockEntity crate) {
            worldEntitySyncedOnce = true;
            this.intervalSecondsText = String.valueOf(Math.max(1, crate.getRefreshIntervalTicks() / 20));
            this.refreshAllSimultaneously = crate.isRefreshAllSimultaneously();
            this.sharedSupplies = crate.isSharedSupplies();
            this.refreshAllToggleSpring.snap(this.refreshAllSimultaneously ? 1.0f : 0.0f);
            this.sharedToggleSpring.snap(this.sharedSupplies ? 1.0f : 0.0f);
            this.itemRows.clear();
            for (var entry : crate.getConfigItems()) {
                if (this.itemRows.size() >= MAX_SUPPLY_ENTRIES) {
                    break;
                }
                this.itemRows.add(new ItemConfigRow(entry.itemId(), entry.count(), entry.probability()));
            }
            if (this.itemRows.isEmpty()) {
                this.itemRows.add(new ItemConfigRow("minecraft:apple", 1, 1.0));
            }
            this.scrollOffset = 0;
        }
    }

    private void recalcMaxScroll() {
        this.maxScroll = Math.max(0, this.itemRows.size() - VISIBLE_ROWS);
    }

    @SuppressWarnings("unchecked")
    private <T extends GuiEventListener> void safeRemoveListener(Object widget) {
        removeWidget((T) widget);
    }

    private void rebuildItemRowWidgets() {
        if (this.layout == null) {
            return;
        }
        List<Object> stale = new ArrayList<>();
        for (var child : new ArrayList<>(children())) {
            if (child instanceof EditBox && child != this.intervalInput) {
                stale.add(child);
            }
        }
        for (Object w : stale) {
            safeRemoveListener(w);
        }
        for (ItemConfigRow r : this.itemRows) {
            r.idWidget = null;
            r.countWidget = null;
            r.probWidget = null;
        }

        int startIdx = this.scrollOffset;
        int endIdx = Math.min(startIdx + VISIBLE_ROWS, this.itemRows.size());
        for (int i = startIdx; i < endIdx; i++) {
            ItemConfigRow row = this.itemRows.get(i);
            RowSlotLayout slot = this.layout.visibleRows().get(i - startIdx);

            EditBox idBox = createBorderlessWellEditBox(
                    slot.idEdit(),
                    Component.translatable("gui.noellesroles.supply_crate.item_id"),
                    row.itemId,
                    MAX_ITEM_ID_LENGTH);
            // Force scroll position to 0 so the start of "minecraft:golden_apple" is always visible on open!
            idBox.moveCursorToStart(false);
            idBox.setResponder(val -> row.itemId = val);
            addWidget(idBox);
            row.idWidget = idBox;

            EditBox countBox = createBorderlessWellEditBox(
                    slot.qtyEdit(),
                    Component.translatable("gui.noellesroles.supply_crate.count"),
                    row.countText,
                    6);
            countBox.moveCursorToStart(false);
            countBox.setResponder(val -> {
                row.countText = val;
                try {
                    row.count = Integer.parseInt(val.trim());
                } catch (NumberFormatException ignored) {
                }
            });
            addWidget(countBox);
            row.countWidget = countBox;

            EditBox probBox = createBorderlessWellEditBox(
                    slot.probEdit(),
                    Component.translatable("gui.noellesroles.supply_crate.probability"),
                    row.probText,
                    8);
            probBox.moveCursorToStart(false);
            probBox.setResponder(val -> {
                row.probText = val;
                try {
                    row.probability = Double.parseDouble(val.trim());
                } catch (NumberFormatException ignored) {
                }
            });
            addWidget(probBox);
            row.probWidget = probBox;
        }

        if (this.addRowButton != null) {
            this.addRowButton.active = this.itemRows.size() < MAX_SUPPLY_ENTRIES;
        }
    }

    private void addNewRow() {
        if (this.itemRows.size() >= MAX_SUPPLY_ENTRIES) {
            return;
        }
        this.itemRows.add(new ItemConfigRow("minecraft:iron_ingot", 1, 1.0));
        recalcMaxScroll();
        this.scrollOffset = this.maxScroll;
        rebuildItemRowWidgets();
    }

    private void removeRow(int index) {
        if (this.itemRows.size() > 1 && index >= 0 && index < this.itemRows.size()) {
            this.itemRows.remove(index);
            recalcMaxScroll();
            this.scrollOffset = Mth.clamp(this.scrollOffset, 0, this.maxScroll);
            rebuildItemRowWidgets();
            playUiClick(0.92f);
        }
    }

    private void saveConfig() {
        List<SupplyCrateBlockEntity.SupplyCrateEntry> entries = new ArrayList<>();
        for (ItemConfigRow row : this.itemRows) {
            if (entries.size() >= MAX_SUPPLY_ENTRIES) {
                break;
            }
            if (row.itemId != null && !row.itemId.isBlank()) {
                String sanitizedId = row.itemId.trim();
                if (sanitizedId.length() > MAX_ITEM_ID_LENGTH) {
                    sanitizedId = sanitizedId.substring(0, MAX_ITEM_ID_LENGTH);
                }
                double safeProb = Double.isFinite(row.probability) ? Math.max(0.0, row.probability) : 0.0;
                entries.add(new SupplyCrateBlockEntity.SupplyCrateEntry(
                        sanitizedId,
                        Math.max(1, row.count),
                        safeProb
                ));
            }
        }
        int intervalSeconds;
        try {
            String rawInterval = this.intervalInput != null ? this.intervalInput.getValue() : this.intervalSecondsText;
            intervalSeconds = Integer.parseInt(rawInterval.trim());
        } catch (NumberFormatException e) {
            intervalSeconds = 10;
        }
        int intervalTicks = Math.max(1, intervalSeconds) * 20;
        if (Minecraft.getInstance().getConnection() != null) {
            ClientPlayNetworking.send(new SupplyCrateSaveConfigC2SPacket(
                    this.blockPos,
                    entries,
                    intervalTicks,
                    this.refreshAllSimultaneously,
                    this.sharedSupplies
            ));
        }
        requestClose();
    }

    private void requestClose() {
        if (SleeperModalChrome.isMotionDisabled()) {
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
    public boolean isPauseScreen() {
        return false;
    }

    // ==================== 3. 渲染管线 ====================

    @Override
    public void renderBackground(@NotNull GuiGraphics g, int mouseX, int mouseY, float delta) {
        // Suppress legacy translucent gray boxes & vanilla 1.21 Gaussian blur; drawn cleanly in render()
    }

    @Override
    public void render(@NotNull GuiGraphics g, int mouseX, int mouseY, float delta) {
        long now = Util.getMillis();
        boolean lowMotion = SleeperModalChrome.isLowMotion();
        modalTransition.update(now, lowMotion);
        if (modalTransition.isCloseCompleted()) {
            return;
        }

        float dt = lastFrameMs < 0L ? 0.016f : Mth.clamp((now - lastFrameMs) / 1000.0f, 0.0f, 0.1f);
        lastFrameMs = now;

        if (!modalTransition.isAuditFrozen()) {
            refreshAllToggleSpring.step(this.refreshAllSimultaneously ? 1.0f : 0.0f, dt, 28.0f, 0.84f, lowMotion);
            sharedToggleSpring.step(this.sharedSupplies ? 1.0f : 0.0f, dt, 28.0f, 0.84f, lowMotion);
        }

        if (this.layout == null || this.layout.panel().w() <= 0) {
            this.layout = solveLedgerLayout(this.width, this.height);
        }
        LedgerLayout ll = this.layout;

        SleeperModalChrome.drawBackdrop(g, this.width, this.height, modalTransition);

        float fade = modalTransition.alpha();
        if (!lowMotion && fade > 0.05f) {
            NocturnalUiMotion.drawWarmTungstenGlow(
                    g,
                    ll.panel().x() + ll.panel().w() * 0.5f,
                    ll.panel().y() + ll.header().h() + 22.0f,
                    ll.panel().w() * 0.52f,
                    56.0f,
                    0.66f * fade
            );
        }

        SleeperModalChrome.beginModalContent(g, modalTransition);
        try {
            SleeperModalChrome.drawModalFrame(
                    g, this.font, ll.panel(), ll.closeBtn(), this.title, false, mouseX, mouseY);

            drawLocalizedColumnHeaders(g, ll);
            drawLeftSupplyList(g, ll, mouseX, mouseY, delta);
            drawLeftFooterBar(g, ll, mouseX, mouseY, delta);
            drawRightInspectorPane(g, ll, mouseX, mouseY, delta);
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }

    private void drawLocalizedColumnHeaders(GuiGraphics g, LedgerLayout ll) {
        Rect bar = ll.leftHeaderBar();
        int ty = bar.y() + (bar.h() - 8) / 2;

        String idHdr = SleeperModalChrome.truncatePlain(
                this.font,
                TrainHudChrome.cleanPlainText(Component.translatable("gui.noellesroles.supply_crate.col.id")),
                Math.max(40, ll.qtyColX() - ll.idColX() - 4));
        String qtyHdr = SleeperModalChrome.truncatePlain(
                this.font,
                TrainHudChrome.cleanPlainText(Component.translatable("gui.noellesroles.supply_crate.col.qty")),
                Math.max(20, ll.probColX() - ll.qtyColX() - 2));
        String probHdr = SleeperModalChrome.truncatePlain(
                this.font,
                TrainHudChrome.cleanPlainText(Component.translatable("gui.noellesroles.supply_crate.col.prob")),
                Math.max(28, bar.right() - ll.probColX() - 4));

        TrainHudChrome.drawMicroDiamond(g, bar.x() + 6, bar.y() + bar.h() / 2,
                NocturnalUiMotion.modulateArgb(SleeperModalChrome.BRASS));
        NocturnalUiMotion.drawSafeString(g, this.font, idHdr, ll.idColX() + 2, ty, SleeperModalChrome.BRASS_HI, false);
        NocturnalUiMotion.drawSafeString(g, this.font, qtyHdr, ll.qtyColX() + 2, ty, SleeperModalChrome.TEXT_SECONDARY, false);
        NocturnalUiMotion.drawSafeString(g, this.font, probHdr, ll.probColX() + 2, ty, SleeperModalChrome.TEXT_SECONDARY, false);
    }

    private void drawLeftSupplyList(
            GuiGraphics g, LedgerLayout ll, int mouseX, int mouseY, float partialTick) {
        SleeperModalChrome.drawRecessedTray(g, ll.listTray());

        int startIdx = this.scrollOffset;
        int endIdx = Math.min(startIdx + VISIBLE_ROWS, this.itemRows.size());
        boolean canDelete = this.itemRows.size() > 1;

        for (int i = startIdx; i < endIdx; i++) {
            ItemConfigRow row = this.itemRows.get(i);
            RowSlotLayout slot = ll.visibleRows().get(i - startIdx);
            ItemStack resolvedStack = resolvePreviewItemStack(row.itemId);
            boolean validItem = !resolvedStack.isEmpty();

            boolean rowHovered = !modalTransition.isClosing() && slot.rowBounds().contains(mouseX, mouseY);
            boolean delHovered = canDelete && !modalTransition.isClosing() && slot.deleteBtn().contains(mouseX, mouseY);

            VectorBatch geo = VectorBatch.begin(g);
            if (rowHovered) {
                geo.fillChamferOctagon(
                        slot.rowBounds().x() - 1.5f, slot.rowBounds().y() - 0.5f,
                        slot.rowBounds().w() + 3.0f, slot.rowBounds().h() + 1.0f,
                        2.2f, 0x20273D6B);
            }

            // 1) Live 16x16 Item Preview Frame
            int iconBdr = validItem ? 0xAA8A6A35 : SleeperModalChrome.SEARCH_BORDER_EMPTY;
            geo.fillChamferGradientOctagon(
                    slot.iconSlot().x(), slot.iconSlot().y(), slot.iconSlot().w(), slot.iconSlot().h(),
                    2.0f, validItem ? 0xEE0C1426 : 0xEE1F0D13, 0xF4060A14);
            geo.strokeChamferOctagonRing(
                    slot.iconSlot().x(), slot.iconSlot().y(), slot.iconSlot().w(), slot.iconSlot().h(),
                    2.0f, 0.80f, iconBdr, iconBdr, 0x6647371F);

            if (!validItem) {
                // Procedural brass crate emblem when itemId is invalid
                float icx = slot.iconSlot().x() + slot.iconSlot().w() * 0.5f;
                float icy = slot.iconSlot().y() + slot.iconSlot().h() * 0.5f;
                geo.hollowDiamond(icx, icy, 4.8f, 4.8f, 0.85f, SleeperModalChrome.SEARCH_BORDER_EMPTY);
            }

            // 2) Recessed Dark-Velvet & Brass Input Wells (ID, QTY, Prob)
            appendRecessedInputWell(geo, slot.idWell(), row.idWidget != null && row.idWidget.isFocused(), !validItem);
            appendRecessedInputWell(geo, slot.qtyWell(), row.countWidget != null && row.countWidget.isFocused(), row.count < 1);
            appendRecessedInputWell(geo, slot.probWell(), row.probWidget != null && row.probWidget.isFocused(), row.probability < 0.0);

            // 3) Chamfered Garnet-Brass [x] Delete Micro-Button
            Rect db = slot.deleteBtn();
            int dbTop = !canDelete ? 0x660B101D : (delHovered ? 0xF0541E28 : 0xE22D1219);
            int dbBot = !canDelete ? 0x77070A14 : (delHovered ? 0xF6361118 : 0xEA1C0A10);
            int dbBdr = !canDelete ? 0x38646A78 : (delHovered ? 0xFFFF9E94 : 0xCCBA4E58);
            geo.fillChamferGradientOctagon(db.x(), db.y(), db.w(), db.h(), 2.2f, dbTop, dbBot);
            geo.strokeChamferOctagonRing(db.x(), db.y(), db.w(), db.h(), 2.2f,
                    delHovered ? 0.95f : 0.80f, dbBdr, dbBdr, !canDelete ? 0x38646A78 : 0x88682028);

            float dcx = db.x() + db.w() * 0.5f;
            float dcy = db.y() + db.h() * 0.5f;
            float r = 2.5f;
            int xCol = !canDelete ? 0xFF4F5666 : (delHovered ? SleeperModalChrome.TEXT_CHAMPAGNE : 0xFFF2B6BC);
            geo.line(dcx - r, dcy - r, dcx + r, dcy + r, 1.05f, xCol);
            geo.line(dcx + r, dcy - r, dcx - r, dcy + r, 1.05f, xCol);
            geo.end();

            // Render live 16x16 item icon or crisp '?' glyph
            if (validItem) {
                if (modalTransition.alpha() >= 0.08f) {
                    int ix = slot.iconSlot().x() + (slot.iconSlot().w() - 16) / 2;
                    int iy = slot.iconSlot().y() + (slot.iconSlot().h() - 16) / 2;
                    g.renderItem(resolvedStack, ix, iy);
                }
            } else {
                NocturnalUiMotion.drawSafeString(
                        g, this.font, "?",
                        slot.iconSlot().x() + (slot.iconSlot().w() - this.font.width("?")) / 2,
                        slot.iconSlot().y() + (slot.iconSlot().h() - 8) / 2,
                        SleeperModalChrome.TEXT_DANGER_SOFT, false);
            }

            // Render borderless EditBoxes with alpha-safe text tint
            renderSafeEditBox(g, row.idWidget, !validItem, mouseX, mouseY, partialTick);
            renderSafeEditBox(g, row.countWidget, row.count < 1, mouseX, mouseY, partialTick);
            renderSafeEditBox(g, row.probWidget, row.probability < 0.0, mouseX, mouseY, partialTick);
        }

        // Fine 3px antique-brass scrollbar when > 4 entries
        if (this.maxScroll > 0) {
            Rect rail = ll.scrollbarRail();
            boolean railHov = isDraggingScroll || (mouseX >= rail.x() - 3 && mouseX <= rail.right() + 3
                    && mouseY >= rail.y() && mouseY <= rail.bottom());
            VoyageLedgerArt.drawFineBrassScrollbar(
                    g, rail.x(), rail.y(), rail.h(),
                    this.scrollOffset, this.maxScroll,
                    this.itemRows.size() * 24,
                    railHov
            );
        }
    }

    private void drawLeftFooterBar(GuiGraphics g, LedgerLayout ll, int mouseX, int mouseY, float partialTick) {
        if (this.addRowButton != null) {
            this.addRowButton.render(g, mouseX, mouseY, partialTick);
        }
        Rect badge = ll.countBadge();
        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(badge.x(), badge.y(), badge.w(), badge.h(), 2.2f, 0xCC060A14, 0xD8080E1C);
        geo.strokeChamferOctagonRing(badge.x(), badge.y(), badge.w(), badge.h(), 2.2f, 0.75f,
                0x588A6A35, 0x588A6A35, 0x4447371F);
        geo.end();

        String counter = this.itemRows.size() + "/" + MAX_SUPPLY_ENTRIES;
        int cw = NocturnalUiMotion.monospaceWidth(this.font, counter);
        NocturnalUiMotion.drawMonospaceString(
                g, this.font, counter,
                badge.x() + (badge.w() - cw) / 2,
                badge.y() + (badge.h() - 8) / 2,
                SleeperModalChrome.TEXT_SECONDARY, false);
    }

    private void drawRightInspectorPane(
            GuiGraphics g, LedgerLayout ll, int mouseX, int mouseY, float partialTick) {
        Rect pane = ll.rightPane();
        SleeperModalChrome.drawRecessedTray(g, pane);

        // Inspector header ribbon
        String inspectorHdr = SleeperModalChrome.truncatePlain(
                this.font,
                TrainHudChrome.cleanPlainText(Component.translatable("gui.noellesroles.supply_crate.inspector_header")),
                pane.w() - 18);
        int hdrY = pane.y() + (ll.compact() ? 5 : 7);
        TrainHudChrome.drawMicroDiamond(g, pane.x() + 8, hdrY + 4,
                NocturnalUiMotion.modulateArgb(SleeperModalChrome.BRASS_HI));
        NocturnalUiMotion.drawSafeString(
                g, this.font, inspectorHdr, pane.x() + 14, hdrY, SleeperModalChrome.BRASS_HI, false);

        VectorBatch geo = VectorBatch.begin(g);
        geo.rectH(pane.x() + 6.0f, hdrY + 11.0f, pane.right() - 6.0f, hdrY + 11.7f, 0x66D0A658, 0x18D0A658);

        // 1) Refresh Interval Well + Dedicated Non-Overlapping Right Unit-Suffix Badge
        boolean intervalInvalid = !isPositiveInt(this.intervalSecondsText);
        appendRecessedInputWell(
                geo, ll.intervalWell(),
                this.intervalInput != null && this.intervalInput.isFocused(),
                intervalInvalid);

        Rect unitBadge = ll.intervalUnitBadge();
        geo.fillChamferGradientOctagon(
                unitBadge.x(), unitBadge.y(), unitBadge.w(), unitBadge.h(),
                1.8f, 0xE6182542, 0xEE0F172B);
        geo.strokeChamferOctagonRing(
                unitBadge.x(), unitBadge.y(), unitBadge.w(), unitBadge.h(),
                1.8f, 0.72f, 0x88D0A658, 0x728A6A35, 0x5547371F);
        geo.end();

        String intervalLbl = SleeperModalChrome.truncatePlain(
                this.font,
                TrainHudChrome.cleanPlainText(Component.translatable("gui.noellesroles.supply_crate.interval")),
                ll.intervalLabelBounds().w());
        NocturnalUiMotion.drawSafeString(
                g, this.font, intervalLbl,
                ll.intervalLabelBounds().x(), ll.intervalLabelBounds().y(),
                SleeperModalChrome.TEXT_SECONDARY, false);

        renderSafeEditBox(g, this.intervalInput, intervalInvalid, mouseX, mouseY, partialTick);

        String rawUnit = TrainHudChrome.cleanPlainText(
                Component.translatable("gui.noellesroles.supply_crate.seconds"));
        if (this.font.width(rawUnit) > unitBadge.w() - 4) {
            rawUnit = "s";
        }
        NocturnalUiMotion.drawSafeString(
                g, this.font, rawUnit,
                unitBadge.x() + (unitBadge.w() - this.font.width(rawUnit)) / 2,
                unitBadge.y() + (unitBadge.h() - 8) / 2,
                SleeperModalChrome.BRASS_HI, false);

        // 2) Two Chamfered Antique-Brass Toggle Switches (Spring1D sliding thumb pill)
        drawBrassToggleRow(
                g,
                ll.refreshAllRow(),
                ll.refreshAllSwitch(),
                Component.translatable("gui.noellesroles.supply_crate.refresh_all"),
                this.refreshAllSimultaneously,
                refreshAllToggleSpring.pos(),
                mouseX, mouseY);

        drawBrassToggleRow(
                g,
                ll.sharedRow(),
                ll.sharedSwitch(),
                Component.translatable("gui.noellesroles.supply_crate.shared"),
                this.sharedSupplies,
                sharedToggleSpring.pos(),
                mouseX, mouseY);

        // 3) Bottom Primary Brushed-Brass Save Button
        if (this.saveButton != null) {
            this.saveButton.render(g, mouseX, mouseY, partialTick);
        }
    }

    private void drawBrassToggleRow(
            GuiGraphics g,
            Rect rowRect,
            Rect switchRect,
            Component labelComp,
            boolean activeState,
            float springT,
            int mouseX,
            int mouseY
    ) {
        boolean hov = !modalTransition.isClosing() && rowRect.contains(mouseX, mouseY);
        float t = Mth.clamp(springT, 0.0f, 1.0f);

        VectorBatch geo = VectorBatch.begin(g);
        int rowTop = hov ? 0xD815223E : 0xB80B1222;
        int rowBot = hov ? 0xE60E182D : 0xCC070C18;
        int rowBdr = activeState
                ? (hov ? NocturnalUiMotion.BRASS_HI : 0xAA9E8248)
                : (hov ? 0x998A6A35 : 0x558A6A35);
        geo.fillChamferGradientOctagon(rowRect.x(), rowRect.y(), rowRect.w(), rowRect.h(), 2.4f, rowTop, rowBot);
        geo.strokeChamferOctagonRing(rowRect.x(), rowRect.y(), rowRect.w(), rowRect.h(), 2.4f, 0.78f,
                rowBdr, rowBdr, 0x4C47371F);

        // Toggle track
        int trackOffTop = 0xEE070B15;
        int trackOnTop = 0xEE183C33;
        int trackFill = TrainHudChrome.lerpColor(trackOffTop, trackOnTop, t);
        int trackBdr = TrainHudChrome.lerpColor(0x886A6E7D, NocturnalUiMotion.BRASS_HI, t);
        geo.fillChamferOctagon(switchRect.x(), switchRect.y(), switchRect.w(), switchRect.h(), 2.4f, trackFill);
        geo.strokeChamferOctagonRing(switchRect.x(), switchRect.y(), switchRect.w(), switchRect.h(),
                2.4f, 0.85f, trackBdr, trackBdr, trackBdr);

        // Sliding chamfered brass thumb pill
        float thumbPad = 1.8f;
        float thumbH = switchRect.h() - thumbPad * 2.0f;
        float thumbW = Math.max(9.0f, switchRect.w() * 0.44f);
        float minThumbX = switchRect.x() + thumbPad;
        float maxThumbX = switchRect.right() - thumbPad - thumbW;
        float thumbX = Mth.lerp(t, minThumbX, maxThumbX);
        float thumbY = switchRect.y() + thumbPad;

        int thumbTop = TrainHudChrome.lerpColor(0xFF7D8599, NocturnalUiMotion.BRASS_HI, t);
        int thumbBot = TrainHudChrome.lerpColor(0xFF4F5668, NocturnalUiMotion.BRASS, t);
        geo.fillChamferGradientOctagon(thumbX, thumbY, thumbW, thumbH, 1.6f, thumbTop, thumbBot);
        geo.diamond(thumbX + thumbW * 0.5f, thumbY + thumbH * 0.5f, 1.2f, 1.2f,
                t > 0.5f ? 0xFF281D0C : 0xFF1F2430);
        geo.end();

        int maxLabelW = Math.max(36, switchRect.x() - 5 - (rowRect.x() + 6));
        String label = SleeperModalChrome.truncatePlain(
                this.font, TrainHudChrome.cleanPlainText(labelComp), maxLabelW);
        NocturnalUiMotion.drawSafeString(
                g, this.font, label,
                rowRect.x() + 6,
                rowRect.y() + (rowRect.h() - 8) / 2,
                activeState ? SleeperModalChrome.TEXT_CHAMPAGNE : SleeperModalChrome.TEXT_SECONDARY,
                false);
    }

    private static void appendRecessedInputWell(VectorBatch geo, Rect well, boolean focused, boolean invalid) {
        int bgTop = invalid ? 0xD81D0B11 : (focused ? 0xE60B1326 : 0xCC050811);
        int bgBot = invalid ? 0xE013070B : (focused ? 0xEE0F1B33 : 0xD8080D1B);
        int border = invalid
                ? SleeperModalChrome.SEARCH_BORDER_EMPTY
                : (focused ? SleeperModalChrome.SEARCH_BORDER_FOCUS : SleeperModalChrome.SEARCH_BORDER_IDLE);
        float c = 2.2f;
        geo.fillChamferGradientOctagon(well.x(), well.y(), well.w(), well.h(), c, bgTop, bgBot);
        float ic = NocturnalUiMotion.innerChamfer(c, 0.80f);
        geo.rectV(well.x() + 0.8f + ic, well.y() + 0.8f, well.right() - 0.8f - ic, well.y() + 2.4f,
                0x52000000, 0x00000000);
        geo.strokeChamferOctagonRing(well.x(), well.y(), well.w(), well.h(), c,
                focused ? 1.0f : 0.80f, border, border, border);
    }

    private void renderSafeEditBox(
            GuiGraphics g, @Nullable EditBox box, boolean invalid, int mouseX, int mouseY, float partialTick) {
        if (box == null) {
            return;
        }
        int baseCol = invalid ? SleeperModalChrome.TEXT_DANGER_SOFT : SleeperModalChrome.TEXT_CHAMPAGNE;
        int safeCol = NocturnalUiMotion.withSafeTextAlpha(baseCol, NocturnalUiMotion.currentUiAlpha());
        if (!NocturnalUiMotion.isRenderableTextAlpha(safeCol)) {
            return;
        }
        box.setTextColor(safeCol);
        box.render(g, mouseX, mouseY, partialTick);
    }

    private static ItemStack resolvePreviewItemStack(@Nullable String rawItemId) {
        if (rawItemId == null || rawItemId.isBlank()) {
            return ItemStack.EMPTY;
        }
        ResourceLocation rl = ResourceLocation.tryParse(rawItemId.trim());
        if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) {
            return ItemStack.EMPTY;
        }
        Item item = BuiltInRegistries.ITEM.get(rl);
        if (item == Items.AIR) {
            return ItemStack.EMPTY;
        }
        return new ItemStack(item, 1);
    }

    private static boolean isPositiveInt(@Nullable String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        try {
            return Integer.parseInt(text.trim()) >= 1;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    // ==================== 4. 鼠标与键盘输入事件 ====================

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (modalTransition.isClosing()) {
            return true;
        }
        if (button == 0 && this.layout != null) {
            LedgerLayout ll = this.layout;
            if (ll.closeBtn().contains(mx, my)) {
                playUiClick(1.0f);
                requestClose();
                return true;
            }
            if (ll.refreshAllRow().contains(mx, my)) {
                this.refreshAllSimultaneously = !this.refreshAllSimultaneously;
                playUiClick(this.refreshAllSimultaneously ? 1.12f : 0.92f);
                return true;
            }
            if (ll.sharedRow().contains(mx, my)) {
                this.sharedSupplies = !this.sharedSupplies;
                playUiClick(this.sharedSupplies ? 1.12f : 0.92f);
                return true;
            }
            // Clicking anywhere inside interval well focuses intervalInput
            if (ll.intervalWell().contains(mx, my) && this.intervalInput != null) {
                setFocused(this.intervalInput);
                this.intervalInput.setFocused(true);
                this.intervalInput.mouseClicked(mx, my, button);
                return true;
            }

            // Visible entry delete micro-buttons & full-well focus click helpers
            int startIdx = this.scrollOffset;
            int endIdx = Math.min(startIdx + VISIBLE_ROWS, this.itemRows.size());
            for (int i = startIdx; i < endIdx; i++) {
                RowSlotLayout slot = ll.visibleRows().get(i - startIdx);
                ItemConfigRow row = this.itemRows.get(i);
                if (slot.deleteBtn().contains(mx, my)) {
                    if (this.itemRows.size() > 1) {
                        removeRow(i);
                    }
                    return true;
                }
                if (slot.idWell().contains(mx, my) && row.idWidget != null) {
                    focusEditBoxExclusively(row.idWidget, mx, my, button);
                    return true;
                }
                if (slot.qtyWell().contains(mx, my) && row.countWidget != null) {
                    focusEditBoxExclusively(row.countWidget, mx, my, button);
                    return true;
                }
                if (slot.probWell().contains(mx, my) && row.probWidget != null) {
                    focusEditBoxExclusively(row.probWidget, mx, my, button);
                    return true;
                }
            }

            // Fine brass scrollbar click / drag
            if (this.maxScroll > 0) {
                Rect rail = ll.scrollbarRail();
                if (mx >= rail.x() - 4 && mx <= rail.right() + 4
                        && my >= rail.y() && my <= rail.bottom()) {
                    this.isDraggingScroll = true;
                    this.dragStartY = my;
                    this.dragStartOffset = this.scrollOffset;
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    private void focusEditBoxExclusively(EditBox target, double mx, double my, int button) {
        if (this.intervalInput != null && this.intervalInput != target) {
            this.intervalInput.setFocused(false);
        }
        for (ItemConfigRow r : this.itemRows) {
            if (r.idWidget != null && r.idWidget != target) r.idWidget.setFocused(false);
            if (r.countWidget != null && r.countWidget != target) r.countWidget.setFocused(false);
            if (r.probWidget != null && r.probWidget != target) r.probWidget.setFocused(false);
        }
        setFocused(target);
        target.setFocused(true);
        target.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (this.isDraggingScroll && this.maxScroll > 0 && this.layout != null) {
            int sh = this.layout.scrollbarRail().h();
            float ratio = Math.min(1.0f, (float) VISIBLE_ROWS / Math.max(1, this.itemRows.size()));
            int thumbH = Math.max(16, (int) (sh * ratio));
            double trackH = Math.max(1.0, sh - thumbH);
            int next = Mth.clamp((int) Math.round(dragStartOffset + (my - dragStartY) / trackH * maxScroll), 0, maxScroll);
            if (next != this.scrollOffset) {
                this.scrollOffset = next;
                rebuildItemRowWidgets();
            }
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        this.isDraggingScroll = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (this.layout != null && this.maxScroll > 0 && this.layout.listTray().contains(mx, my)) {
            int next = Mth.clamp(this.scrollOffset - (int) Math.signum(scrollY), 0, this.maxScroll);
            if (next != this.scrollOffset) {
                this.scrollOffset = next;
                rebuildItemRowWidgets();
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
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            requestClose();
            return true;
        }
        if (!(getFocused() instanceof EditBox)
                && this.minecraft != null
                && this.minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            requestClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void playUiClick(float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch));
        }
    }

    private static final class ItemConfigRow {
        String itemId;
        int count;
        String countText;
        double probability;
        String probText;
        @Nullable EditBox idWidget;
        @Nullable EditBox countWidget;
        @Nullable EditBox probWidget;

        ItemConfigRow(String itemId, int count, double probability) {
            this.itemId = itemId != null ? itemId : "";
            this.count = Math.max(1, count);
            this.countText = String.valueOf(this.count);
            this.probability = Math.max(0.0, probability);
            this.probText = formatProbability(this.probability);
        }

        private static String formatProbability(double prob) {
            if (prob == Math.rint(prob)) {
                return String.format(Locale.ROOT, "%.1f", prob);
            }
            String s = String.format(Locale.ROOT, "%.4f", prob);
            while (s.contains(".") && (s.endsWith("0"))) {
                s = s.substring(0, s.length() - 1);
            }
            if (s.endsWith(".")) {
                s += "0";
            }
            return s;
        }
    }
}
