// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.Spring1D;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.StoreRenderer;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.util.ShopEntry;
import io.wifi.utils.client.betterrender.OptimizedTextRenderer;
import net.exmo.sre.record.client.VoyageLedgerArt;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.packet.VendingMachinesBuyC2SPacket;
import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 「餐车古董黄铜自动售货橱柜 (Dining-Car Antique Brass Automat Cabinet)」
 *
 * <p>零缺失贴图探测，零 {@code 0.75f}/{@code 0.5f} 亚像素缩放模糊，100% 即时 {@code POSITION_COLOR}
 * 程序化 2700K 钨丝玻璃陈列橱窗、{@code 1.0f} 整数像素拉丝黄铜价签牌、{@link Spring1D} 180° 机械旋钮出货回弹、
 * 双次重力弹跳发光取货口（{@code DroppedItem} 未取走前严禁再次投币或关闭离开）及右上角同步滚轮票币铭牌。</p>
 */
@Environment(EnvType.CLIENT)
public class VendingMachinesGui extends AbstractPixelScreen {

    public static final int GRID_COLUMNS = 5;
    public static final int VISIBLE_ROWS = 3;
    public static final float KNOB_THROW_DEGREES = 180.0f;
    public static final float KNOB_HOLD_SEC = 0.145f;
    public static final float DROP_DURATION_SEC = 0.520f;
    public static final float DENY_SHAKE_DURATION_SEC = 0.300f;
    public static final float DENY_SHAKE_AMPLITUDE_PX = 4.5f;
    private static final long STATUS_TOAST_DURATION_MS = 2400L;

    private final List<VendingGoods> goods = new ArrayList<>();
    private final DroppedItem droppedItem = new DroppedItem();

    private Predicate<VendingGoods> purchaseCheck = entry -> {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) {
            return false;
        }
        return entry.currency.getBalance(mc.player) >= entry.price;
    };
    private BiConsumer<ItemStack, Integer> onPurchaseTriggered = (stack, price) -> {
    };
    private Consumer<ItemStack> onCollectDroppedItem = stack -> {
    };

    private @Nullable BlockPos blockPos;
    private @Nullable AutomatLayout layout;
    private int selectedIndex = -1;
    private int hoveredGoodsIndex = -1;
    private int scrollRows = 0;

    private final ModalTransition modalTransition = new ModalTransition();
    private final Spring1D selSpringX = new Spring1D(0.0f);
    private final Spring1D selSpringY = new Spring1D(0.0f);
    private final Spring1D knobAngleSpring = new Spring1D(0.0f);
    private boolean selectionSpringSnapPending = true;
    private boolean selectionFrameReady = false;
    private boolean transitionInitialized = false;
    private long lastFrameMs = -1L;

    private float knobHoldTimerSec = -1.0f;
    private float denyShakeElapsedSec = -1.0f;
    private float collectFlashSec = -1.0f;
    private boolean draggingScrollbar = false;
    private double dragStartMouseY = 0.0;
    private int dragStartScrollRow = 0;

    private @Nullable String activeStatusKey = null;
    private boolean activeStatusDanger = false;
    private long activeStatusTimestampMs = 0L;

    private boolean auditPreviewFrozen = false;
    private static @Nullable VendingGoods cacheSelected = null;

    public VendingMachinesGui(Map<ItemStack, Integer> vendingItems) {
        this(Component.translatable("screen.noellesroles.vending.title"), vendingItems);
    }

    public VendingMachinesGui(List<ShopEntry> vendingItems) {
        this(Component.translatable("screen.noellesroles.vending.title"), vendingItems);
    }

    public VendingMachinesGui setBlockPos(BlockPos blockPos) {
        this.blockPos = blockPos;
        return this;
    }

    public VendingMachinesGui(Component title, Map<ItemStack, Integer> vendingItems) {
        super(resolveAutomatTitle(title));
        setGoods(vendingItems);
    }

    public VendingMachinesGui(Component title, List<ShopEntry> vendingItems) {
        super(resolveAutomatTitle(title));
        setGoods(vendingItems);
    }

    public VendingMachinesGui(
            Component title,
            Map<ItemStack, Integer> vendingItems,
            BiPredicate<ItemStack, Integer> purchaseCheck,
            BiConsumer<ItemStack, Integer> onPurchaseTriggered,
            Consumer<ItemStack> onCollectDroppedItem
    ) {
        this(title, vendingItems);
        setPurchaseCheck(purchaseCheck);
        setOnPurchaseTriggered(onPurchaseTriggered);
        setOnCollectDroppedItem(onCollectDroppedItem);
    }

    private static Component resolveAutomatTitle(@Nullable Component rawTitle) {
        if (rawTitle == null) {
            return Component.translatable("screen.noellesroles.vending.title");
        }
        String plain = rawTitle.getString();
        if (plain.isBlank() || "Vending Machine".equalsIgnoreCase(plain) || "VENDING MACHINE".equalsIgnoreCase(plain)) {
            return Component.translatable("screen.noellesroles.vending.title");
        }
        return rawTitle;
    }

    public final void setGoods(Map<ItemStack, Integer> vendingItems) {
        this.goods.clear();
        if (vendingItems != null) {
            for (Map.Entry<ItemStack, Integer> entry : vendingItems.entrySet()) {
                ItemStack stack = entry.getKey();
                if (stack == null || stack.isEmpty()) {
                    continue;
                }
                Integer price = entry.getValue();
                this.goods.add(new VendingGoods(
                        stack.copy(), Math.max(0, price == null ? 0 : price), ShopEntry.Currency.MONEY));
            }
        }
        this.selectedIndex = this.goods.isEmpty() ? -1 : 0;
        this.scrollRows = 0;
        this.selectionSpringSnapPending = true;
        clampScrollRows();
    }

    public final void setGoods(List<ShopEntry> vendingItems) {
        this.goods.clear();
        if (vendingItems != null) {
            for (ShopEntry entry : vendingItems) {
                if (entry == null || entry.stack().isEmpty()) {
                    continue;
                }
                this.goods.add(new VendingGoods(
                        entry.stack().copy(), Math.max(0, entry.price()), entry.currency()));
            }
        }
        this.selectedIndex = this.goods.isEmpty() ? -1 : 0;
        this.scrollRows = 0;
        this.selectionSpringSnapPending = true;
        clampScrollRows();
    }

    public void setPurchaseCheck(BiPredicate<ItemStack, Integer> purchaseCheck) {
        if (purchaseCheck != null) {
            this.purchaseCheck = entry -> purchaseCheck.test(entry.stack, entry.price);
        }
    }

    public void setOnPurchaseTriggered(BiConsumer<ItemStack, Integer> onPurchaseTriggered) {
        if (onPurchaseTriggered != null) {
            this.onPurchaseTriggered = onPurchaseTriggered;
        }
    }

    public void setOnCollectDroppedItem(Consumer<ItemStack> onCollectDroppedItem) {
        if (onCollectDroppedItem != null) {
            this.onCollectDroppedItem = onCollectDroppedItem;
        }
    }

    // ==================== 1. 审计与确定性物理曲线接口 ====================

    public ModalTransition modalTransition() {
        return modalTransition;
    }

    public boolean hasUncollectedItem() {
        return this.droppedItem.phase != DropPhase.NONE && !this.droppedItem.stack.isEmpty();
    }

    public void seekModalTransitionForAudit(float normalizedPhase, boolean exiting) {
        SleeperModalChrome.registerActiveTransition(modalTransition);
        modalTransition.seekForAudit(normalizedPhase, exiting);
    }

    public void triggerAuditDispensePreview() {
        triggerAuditDispensePreview(138.0f, 1.0f);
    }

    public void triggerAuditDispensePreview(float knobAngleDeg, float dropProgress) {
        this.auditPreviewFrozen = true;
        this.denyShakeElapsedSec = -1.0f;
        this.knobAngleSpring.snap(Mth.clamp(knobAngleDeg, 0.0f, KNOB_THROW_DEGREES));
        ItemStack sample = isSelectedIndexValid()
                ? this.goods.get(this.selectedIndex).stack.copy()
                : new ItemStack(Items.GOLDEN_APPLE);
        sample.setCount(1);
        this.droppedItem.stack = sample;
        float p = Mth.clamp(dropProgress, 0.0f, 1.0f);
        if (p >= 0.999f) {
            this.droppedItem.phase = DropPhase.READY_TO_COLLECT;
            this.droppedItem.elapsedSec = 0.65f;
        } else {
            this.droppedItem.phase = DropPhase.FALLING;
            this.droppedItem.elapsedSec = p * DROP_DURATION_SEC;
        }
    }

    public void triggerAuditDenyShake() {
        triggerAuditDenyShake(0.22f);
    }

    public void triggerAuditDenyShake(float normalizedProgress) {
        this.auditPreviewFrozen = true;
        this.denyShakeElapsedSec = Mth.clamp(normalizedProgress, 0.0f, 1.0f) * DENY_SHAKE_DURATION_SEC;
        postStatusMessage("noellesroles.not_enough_money", true);
    }

    public void clearAuditPreview() {
        this.auditPreviewFrozen = false;
        this.denyShakeElapsedSec = -1.0f;
        this.knobHoldTimerSec = -1.0f;
        this.knobAngleSpring.snap(0.0f);
        this.droppedItem.clear();
    }

    /**
     * Realistic two-bounce gravity drop trajectory {@code yNorm in [0..1]} where {@code 0.0} is
     * behind the hinged top brass shutter flap and {@code 1.0} is settled on the velvet chute floor.
     */
    public static float computeTwoBounceDropNorm(float normalizedTime) {
        float u = Mth.clamp(normalizedTime, 0.0f, 1.0f);
        if (u < 0.52f) {
            float t = u / 0.52f;
            return t * t;
        }
        if (u < 0.78f) {
            float t = (u - 0.65f) / 0.13f;
            return 1.0f - 0.30f * (1.0f - t * t);
        }
        if (u < 0.94f) {
            float t = (u - 0.86f) / 0.08f;
            return 1.0f - 0.09f * (1.0f - t * t);
        }
        return 1.0f;
    }

    public static float computeDenyShakeOffsetPx(float elapsedSec, boolean lowMotion) {
        if (lowMotion || elapsedSec < 0.0f || elapsedSec >= DENY_SHAKE_DURATION_SEC) {
            return 0.0f;
        }
        float u = Mth.clamp(elapsedSec / DENY_SHAKE_DURATION_SEC, 0.0f, 1.0f);
        float env = (1.0f - u) * (1.0f - u);
        return DENY_SHAKE_AMPLITUDE_PX * env * Mth.sin(u * 3.0f * Mth.PI);
    }

    /**
     * Synchronizes {@code (springX, springY)} strictly to the valid selected visible shelf cell
     * inside {@code al.showcaseWell()}, snapping immediately on frame 0, low-motion, audit-frozen
     * keyframes, or whenever the spring coordinates lie outside {@code showcaseWell} so no selection
     * frame can ever render stranded at {@code (0, 0)}.
     */
    public static boolean syncSelectionSpringsToShelf(
            @Nullable AutomatLayout al,
            int selectedIndex,
            int totalGoodsCount,
            int scrollRows,
            Spring1D springX,
            Spring1D springY,
            boolean snapImmediate,
            float dt
    ) {
        if (al == null || selectedIndex < 0 || selectedIndex >= totalGoodsCount) {
            return false;
        }
        int visSlot = selectedIndex - scrollRows * GRID_COLUMNS;
        if (visSlot < 0 || visSlot >= al.shelfCells().size()) {
            return false;
        }
        Rect targetCell = al.shelfCells().get(visSlot);
        if (targetCell == null || (targetCell.x() <= 0 && targetCell.y() <= 0)) {
            return false;
        }
        Rect well = al.showcaseWell();
        boolean outsideShowcase = springX.pos() < well.x() || springX.pos() > well.right()
                || springY.pos() < well.y() || springY.pos() > well.bottom();
        if (snapImmediate || outsideShowcase) {
            springX.snap(targetCell.x());
            springY.snap(targetCell.y());
        } else {
            springX.step(targetCell.x(), dt, 28.0f, 0.86f, false);
            springY.step(targetCell.y(), dt, 28.0f, 0.86f, false);
        }
        return true;
    }

    public float selectionFrameX() {
        return selSpringX.pos();
    }

    public float selectionFrameY() {
        return selSpringY.pos();
    }

    // ==================== 2. 纯函数双分辨率自动售货橱柜几何求解器 ====================

    public record AutomatLayout(
            Rect panel,
            Rect header,
            Rect closeBtn,
            Rect showcaseWell,
            Rect diffuserHood,
            List<Rect> shelfCells,
            Rect scrollbarRail,
            Rect pedestal,
            Rect knobBay,
            Rect knobHit,
            Rect knobPlate,
            Rect pickupChute,
            Rect footer,
            int cellW,
            int cellH,
            int pricePlateH,
            int knobCenterX,
            int knobCenterY,
            int knobRadius,
            int visibleRows,
            int maxScrollRows,
            boolean compact
    ) {
    }

    /**
     * Computes zero-overlap 5-column showcase + 3-stage right control column bounds across
     * {@code 960x540}, {@code 854x480}, {@code 640x360}, {@code 480x270}, and {@code 427x240},
     * guaranteeing {@code panel.y() >= 22} (clearing top-right balance plaque),
     * {@code panel.bottom() <= screenH - 28} (clearing bottom 22px brass hotbar),
     * and shelf cells wide enough ({@code >= 33px}) for {@code 1.0f} integer-pixel monospace prices.
     */
    public static AutomatLayout solveAutomatLayout(int screenW, int screenH, int totalItems) {
        boolean compact = screenH <= 295 || screenW < 520;
        boolean ultraCompact = screenH < 252 || screenW < 450;

        int cellW = ultraCompact ? 33 : (compact ? 35 : 38);
        int cellH = ultraCompact ? 36 : (compact ? 38 : 43);
        int pricePlateH = compact ? 12 : 13;
        int cellGapX = compact ? 3 : 4;
        int cellGapY = ultraCompact ? 3 : (compact ? 4 : 5);
        int visibleRows = VISIBLE_ROWS; // 3 rows = 15 visible slots across both 640x360 and 480x270!

        int totalRows = totalItems <= 0 ? 0 : (totalItems + GRID_COLUMNS - 1) / GRID_COLUMNS;
        int maxScrollRows = Math.max(0, totalRows - visibleRows);

        int gridW = GRID_COLUMNS * cellW + (GRID_COLUMNS - 1) * cellGapX;
        int gridH = visibleRows * cellH + (visibleRows - 1) * cellGapY;

        int showcasePadL = compact ? 5 : 7;
        int showcasePadR = compact ? 8 : 10; // includes fine 3px brass scrollbar channel
        int hoodH = compact ? 6 : 8;
        int showcasePadBot = compact ? 5 : 7;

        int showcaseW = showcasePadL + gridW + showcasePadR;
        int bodyH = hoodH + 3 + gridH + showcasePadBot;

        int colGap = compact ? 6 : 8;
        int rightColW = ultraCompact ? 106 : (compact ? 116 : 126);
        int padX = compact ? 9 : 11;

        int panelW = padX * 2 + showcaseW + colGap + rightColW;
        int headerH = SleeperModalChrome.HEADER_HEIGHT; // 26px
        int gapAfterHeader = ultraCompact ? 2 : (compact ? 3 : 5);
        int gapBeforeFooter = ultraCompact ? 2 : (compact ? 3 : 4);
        int footerH = ultraCompact ? 12 : (compact ? 13 : 15);
        int bottomPad = ultraCompact ? 3 : (compact ? 4 : 6);

        int panelH = headerH + gapAfterHeader + bodyH + gapBeforeFooter + footerH + bottomPad;

        int safeTop = ultraCompact ? 20 : 23;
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

        int bodyY = panelY + headerH + gapAfterHeader;
        int showcaseX = panelX + padX;
        Rect showcaseWell = new Rect(showcaseX, bodyY, showcaseW, bodyH);
        Rect diffuserHood = new Rect(showcaseX + 2, bodyY + 1, showcaseW - 4, hoodH);

        int cellsStartX = showcaseX + showcasePadL;
        int cellsStartY = bodyY + hoodH + 3;
        List<Rect> shelfCells = new ArrayList<>(visibleRows * GRID_COLUMNS);
        for (int r = 0; r < visibleRows; r++) {
            for (int c = 0; c < GRID_COLUMNS; c++) {
                int cx = cellsStartX + c * (cellW + cellGapX);
                int cy = cellsStartY + r * (cellH + cellGapY);
                shelfCells.add(new Rect(cx, cy, cellW, cellH));
            }
        }
        Rect scrollbarRail = new Rect(showcaseWell.right() - 5, cellsStartY, 3, gridH);

        // Right Column: Upper Selected Pedestal + Middle Rotary Brass Knob + Lower Illuminated Pickup Chute
        int rightX = showcaseWell.right() + colGap;
        int rightGap = compact ? 3 : 4;
        int pedestalH = ultraCompact ? 38 : (compact ? 41 : 50);
        int knobBayH = ultraCompact ? 40 : (compact ? 44 : 54);
        int chuteH = Math.max(36, bodyH - pedestalH - knobBayH - rightGap * 2);

        Rect pedestal = new Rect(rightX, bodyY, rightColW, pedestalH);
        Rect knobBay = new Rect(rightX, pedestal.bottom() + rightGap, rightColW, knobBayH);
        Rect pickupChute = new Rect(rightX, knobBay.bottom() + rightGap, rightColW, chuteH);

        int knobRadius = ultraCompact ? 12 : (compact ? 13 : 15);
        int knobCenterX = knobBay.x() + (compact ? 22 : 25);
        int knobCenterY = knobBay.y() + knobBay.h() / 2;
        Rect knobHit = new Rect(
                knobCenterX - knobRadius - 2, knobCenterY - knobRadius - 2,
                (knobRadius + 2) * 2, (knobRadius + 2) * 2);

        int plateX = knobCenterX + knobRadius + (compact ? 5 : 6);
        int plateW = Math.max(42, knobBay.right() - (compact ? 5 : 6) - plateX);
        int plateH = compact ? 20 : 22;
        Rect knobPlate = new Rect(plateX, knobCenterY - plateH / 2, plateW, plateH);

        Rect footer = new Rect(panelX + padX, bodyY + bodyH + gapBeforeFooter, panelW - padX * 2, footerH);

        return new AutomatLayout(
                panel, header, closeBtn, showcaseWell, diffuserHood,
                Collections.unmodifiableList(shelfCells), scrollbarRail,
                pedestal, knobBay, knobHit, knobPlate, pickupChute, footer,
                cellW, cellH, pricePlateH, knobCenterX, knobCenterY, knobRadius,
                visibleRows, maxScrollRows, compact
        );
    }

    // ==================== 3. 生命周期与交互状态机 ====================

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
        this.layout = solveAutomatLayout(this.width, this.height, this.goods.size());
        clampScrollRows();
        this.selectionSpringSnapPending = true;
        this.selectionFrameReady = syncSelectionSpringsToShelf(
                this.layout, this.selectedIndex, this.goods.size(), this.scrollRows,
                this.selSpringX, this.selSpringY, true, 0.0f);
        if (this.selectionFrameReady) {
            this.selectionSpringSnapPending = false;
        }
    }

    @Override
    public void tick() {
        super.tick();
        StoreRenderer.tick();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void requestClose() {
        if (hasUncollectedItem() && !auditPreviewFrozen) {
            this.denyShakeElapsedSec = 0.0f;
            postStatusMessage("screen.noellesroles.vending.collect_before_close", true);
            playClickSound(0.75f);
            return;
        }
        if (SleeperModalChrome.isLowMotion()) {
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
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // Suppress vanilla 1.21 Gaussian blur; anti-banding dithered sleeper backdrop is drawn in render()
    }

    @Override
    public void render(@NonNull GuiGraphics g, int mouseX, int mouseY, float delta) {
        long now = Util.getMillis();
        boolean lowMotion = SleeperModalChrome.isLowMotion();
        modalTransition.update(now, lowMotion);
        if (modalTransition.isCloseCompleted()) {
            return;
        }

        float dt = lastFrameMs < 0L ? 0.016f : Mth.clamp((now - lastFrameMs) / 1000.0f, 0.0f, 0.1f);
        lastFrameMs = now;

        this.layout = solveAutomatLayout(this.width, this.height, this.goods.size());
        AutomatLayout al = this.layout;
        clampScrollRows();

        boolean frozenForAudit = auditPreviewFrozen || modalTransition.isAuditFrozen();
        boolean snapSelection = this.selectionSpringSnapPending || lowMotion || frozenForAudit;
        this.selectionFrameReady = syncSelectionSpringsToShelf(
                al, this.selectedIndex, this.goods.size(), this.scrollRows,
                this.selSpringX, this.selSpringY, snapSelection, dt);
        if (this.selectionFrameReady) {
            this.selectionSpringSnapPending = false;
        }

        if (!frozenForAudit) {
            updatePhysicsAndSprings(dt, lowMotion);
        }

        SleeperModalChrome.drawBackdrop(g, this.width, this.height, modalTransition);

        float fade = modalTransition.alpha();
        if (!lowMotion && fade > 0.05f) {
            NocturnalUiMotion.drawWarmTungstenGlow(
                    g,
                    al.showcaseWell().x() + al.showcaseWell().w() * 0.5f,
                    al.diffuserHood().y() + 18.0f,
                    al.showcaseWell().w() * 0.58f,
                    58.0f,
                    0.78f * fade
            );
        }

        renderTopRightWalletPlaque(g, delta);

        float shakeDx = computeDenyShakeOffsetPx(denyShakeElapsedSec, lowMotion);
        float denyAlertT = denyShakeElapsedSec >= 0.0f
                ? Mth.clamp(1.0f - (denyShakeElapsedSec / DENY_SHAKE_DURATION_SEC), 0.0f, 1.0f)
                : 0.0f;

        SleeperModalChrome.beginModalContent(g, modalTransition);
        try {
            if (Math.abs(shakeDx) > 0.05f) {
                g.pose().pushPose();
                g.pose().translate(Math.round(shakeDx), 0.0f, 0.0f);
            }
            try {
                SleeperModalChrome.drawModalFrame(
                        g, this.font, al.panel(), al.closeBtn(), this.title, false, mouseX, mouseY);

                drawShowcaseSection(g, al, mouseX, mouseY, lowMotion);
                drawColumnDividerMolding(g, al);
                drawSelectedPedestal(g, al);
                drawRotaryKnobBay(g, al, mouseX, mouseY, denyAlertT);
                drawPickupChute(g, al, mouseX, mouseY, lowMotion, now);
                drawFooterBar(g, al, now);
            } finally {
                if (Math.abs(shakeDx) > 0.05f) {
                    g.flush();
                    g.pose().popPose();
                }
            }
        } finally {
            SleeperModalChrome.endModalContent(g);
        }

        // Floating item tooltips rendered outside translated pose so cursor anchoring stays exact
        if (!modalTransition.isClosing() && modalTransition.alpha() >= 0.65f) {
            renderAutomatTooltips(g, al, mouseX, mouseY);
        }
    }

    private void updatePhysicsAndSprings(float dt, boolean lowMotion) {
        // 1) Rotary knob 180-degree 2nd-order spring twist-and-return
        if (knobHoldTimerSec >= 0.0f) {
            knobHoldTimerSec += dt;
            knobAngleSpring.step(KNOB_THROW_DEGREES, dt, 34.0f, 0.76f, lowMotion);
            if (knobHoldTimerSec >= KNOB_HOLD_SEC) {
                knobHoldTimerSec = -1.0f;
            }
        } else {
            knobAngleSpring.step(0.0f, dt, 24.0f, 0.72f, lowMotion);
        }

        // 2) Denial shake timer
        if (denyShakeElapsedSec >= 0.0f) {
            denyShakeElapsedSec += dt;
            if (denyShakeElapsedSec >= DENY_SHAKE_DURATION_SEC) {
                denyShakeElapsedSec = -1.0f;
            }
        }

        // 3) Collect click flash timer
        if (collectFlashSec >= 0.0f) {
            collectFlashSec += dt;
            if (collectFlashSec >= 0.24f) {
                collectFlashSec = -1.0f;
            }
        }

        // 4) Two-bounce gravity drop into pickup chute
        if (this.droppedItem.phase == DropPhase.FALLING) {
            if (lowMotion) {
                this.droppedItem.phase = DropPhase.READY_TO_COLLECT;
                this.droppedItem.elapsedSec = 0.0f;
                playDropReadySound();
            } else {
                this.droppedItem.elapsedSec += dt;
                if (this.droppedItem.elapsedSec >= DROP_DURATION_SEC) {
                    this.droppedItem.phase = DropPhase.READY_TO_COLLECT;
                    this.droppedItem.elapsedSec = 0.0f;
                    playDropReadySound();
                }
            }
        } else if (this.droppedItem.phase == DropPhase.READY_TO_COLLECT) {
            this.droppedItem.elapsedSec += dt;
        }

    }

    private int selectedVisibleSlotIndex() {
        if (!isSelectedIndexValid()) {
            return -1;
        }
        int start = this.scrollRows * GRID_COLUMNS;
        int rel = this.selectedIndex - start;
        if (rel < 0 || rel >= VISIBLE_ROWS * GRID_COLUMNS) {
            return -1;
        }
        return rel;
    }

    // ==================== 4. 各分区程序化几何与 1.0f 锐利排版绘制 ====================

    private void renderTopRightWalletPlaque(GuiGraphics g, float partialTick) {
        LocalPlayer player = this.minecraft != null ? this.minecraft.player : null;
        if (player == null) {
            return;
        }
        int coinBalance = Math.max(0, SREPlayerShopComponent.KEY.get(player).balance);
        int tokens = Math.max(0, SREPlayerMinigameTaskComponent.KEY.get(player).getTokens());
        boolean anyTokenItem = false;
        for (VendingGoods entry : this.goods) {
            if (entry.currency == ShopEntry.Currency.MINIGAME_TOKEN) {
                anyTokenItem = true;
                break;
            }
        }
        String zeroTokenHeader = (anyTokenItem && tokens == 0)
                ? Component.translatable("hud.sre.game_token", 0).getString()
                : null;
        TrainHudChrome.renderInventoryTopRightPlaque(
                this.font, player, g, zeroTokenHeader, TrainHudChrome.SHARED_COIN_BALANCE, true, coinBalance, partialTick);
    }

    private void drawShowcaseSection(
            GuiGraphics g, AutomatLayout al, int mouseX, int mouseY, boolean lowMotion) {
        Rect well = al.showcaseWell();
        Rect hood = al.diffuserHood();

        // Level -1 recessed velvet cabinet interior
        SleeperModalChrome.drawRecessedTray(g, well);

        int startIdx = this.scrollRows * GRID_COLUMNS;
        int totalSlots = al.shelfCells().size();
        this.hoveredGoodsIndex = -1;

        VectorBatch geo = VectorBatch.begin(g);
        // Warm 2700K top tungsten showcase diffuser hood + downward amber light wash
        geo.fillChamferGradientOctagon(hood.x(), hood.y(), hood.w(), hood.h(), 2.0f,
                0xEE18120A, 0xF0281D0E);
        geo.rectH(hood.x() + 8.0f, hood.y() + hood.h() - 1.8f, hood.right() - 8.0f, hood.bottom() - 0.3f,
                0x99D0A658, 0xEFF4D894);
        geo.rectV(well.x() + 2.0f, hood.bottom(), well.right() - 2.0f, well.y() + well.h() * 0.56f,
                0x26E2B364, 0x00080E1C);

        // Shelf horizontal brass rails & individual glass showcase cells
        for (int s = 0; s < totalSlots; s++) {
            Rect cell = al.shelfCells().get(s);
            int goodsIdx = startIdx + s;
            boolean hasItem = goodsIdx >= 0 && goodsIdx < this.goods.size();
            boolean hovered = hasItem && !modalTransition.isClosing() && cell.contains(mouseX, mouseY);
            if (hovered) {
                this.hoveredGoodsIndex = goodsIdx;
            }
            boolean selected = hasItem && (goodsIdx == this.selectedIndex);

            int plateH = al.pricePlateH();
            int bayH = cell.h() - plateH;

            if (!hasItem) {
                // Unstocked 3-tier brass display rack berth: recessed velvet niche + blank brass nameplate ledge + watermark
                geo.fillChamferGradientOctagon(cell.x(), cell.y(), cell.w(), cell.h(), 2.2f,
                        0x78070C18, 0x8E0A1122);
                float emptyPlateY = cell.bottom() - plateH;
                float emptyIc = NocturnalUiMotion.innerChamfer(2.2f, 0.78f);
                geo.bottomCrownOctagonV(
                        cell.x() + 0.78f, emptyPlateY, cell.w() - 1.56f, plateH - 0.78f,
                        emptyIc, 0xC413100C, 0xD40C0A08);
                // Antique-brass lower shelf ledge rule & muted blank-plate rivets/dash
                geo.rectH(cell.x() + 1.3f, emptyPlateY - 0.40f, cell.right() - 1.3f, emptyPlateY + 0.35f,
                        0x428A6A35, 0x64D0A658);
                float emptyPlateMidY = emptyPlateY + plateH * 0.5f;
                float bayCx = cell.x() + cell.w() * 0.5f;
                geo.rect(bayCx - 3.2f, emptyPlateMidY - 0.35f, bayCx + 3.2f, emptyPlateMidY + 0.35f, 0x428A6A35);
                geo.diamond(cell.x() + 3.8f, emptyPlateMidY, 0.72f, 0.72f, 0x4C8A6A35);
                geo.diamond(cell.right() - 3.8f, emptyPlateMidY, 0.72f, 0.72f, 0x4C8A6A35);
                // Upper display berth resting pedestal hair-rule & centered muted brass diamond watermark
                geo.rectH(cell.x() + 6.0f, cell.y() + bayH - 2.1f, cell.right() - 6.0f, cell.y() + bayH - 1.3f,
                        0x1E8A6A35, 0x3ED0A658);
                float bayCy = cell.y() + (bayH - 1.5f) * 0.5f;
                geo.hollowDiamond(bayCx, bayCy, 3.3f, 3.3f, 0.65f, 0x42D0A658);
                geo.diamond(bayCx, bayCy, 1.0f, 1.0f, 0x38F4D894);
                geo.rect(bayCx - 8.2f, bayCy - 0.30f, bayCx - 4.6f, bayCy + 0.30f, 0x308A6A35);
                geo.rect(bayCx + 4.6f, bayCy - 0.30f, bayCx + 8.2f, bayCy + 0.30f, 0x308A6A35);
                geo.strokeChamferOctagonRing(cell.x(), cell.y(), cell.w(), cell.h(), 2.2f, 0.75f,
                        0x448A6A35, 0x388A6A35, 0x2E47371F);
                continue;
            }

            VendingGoods item = this.goods.get(goodsIdx);
            boolean affordable = this.purchaseCheck.test(item);

            int bayTop = selected ? 0xEE223661 : (hovered ? 0xEA1B2B4E : 0xE20F182D);
            int bayBot = selected ? 0xF4142240 : (hovered ? 0xF0101B33 : 0xEA090F1E);
            geo.fillChamferGradientOctagon(cell.x(), cell.y(), cell.w(), cell.h(), 2.4f, bayTop, bayBot);

            // Lower Antique-Brass Price Plate inside cell
            float plateY = cell.bottom() - plateH;
            int plateTop = affordable
                    ? (selected || hovered ? 0xF2292012 : 0xEA1C160E)
                    : 0xEA261016;
            int plateBot = affordable
                    ? (selected || hovered ? 0xF61B150C : 0xF0120E09)
                    : 0xF018090D;
            float plateIc = NocturnalUiMotion.innerChamfer(2.4f, 0.85f);
            geo.bottomCrownOctagonV(
                    cell.x() + 0.85f, plateY, cell.w() - 1.7f, plateH - 0.85f, plateIc, plateTop, plateBot);
            geo.rect(cell.x() + 1.2f, plateY - 0.4f, cell.right() - 1.2f, plateY + 0.4f,
                    affordable ? 0x88D0A658 : 0x88E86A64);

            int bdrTop = hovered ? NocturnalUiMotion.BRASS_HI : 0x988A6A35;
            int bdrMid = hovered ? NocturnalUiMotion.BRASS : 0x7E8A6A35;
            int bdrBot = hovered ? NocturnalUiMotion.BRASS_DIM : 0x6647371F;
            geo.strokeChamferOctagonRing(cell.x(), cell.y(), cell.w(), cell.h(), 2.4f,
                    hovered ? 0.95f : 0.80f, bdrTop, bdrMid, bdrBot);

            // Subtle item spotlight pedestal inside upper bay
            geo.rectH(cell.x() + 5.0f, cell.y() + bayH - 2.2f, cell.right() - 5.0f, cell.y() + bayH - 1.2f,
                    0x20D0A658, 0x58F4D894);
        }

        // Subtle diagonal cabinet glass reflection sheen across showcase interior
        float gx0 = well.x() + 14.0f;
        float gx1 = gx0 + 22.0f;
        float gx2 = well.x() + well.w() * 0.48f;
        float gx3 = gx2 - 22.0f;
        geo.quad(gx0, hood.bottom() + 2.0f, 0x10DCE8FF,
                gx1, hood.bottom() + 2.0f, 0x10DCE8FF,
                gx2, well.bottom() - 3.0f, 0x05DCE8FF,
                gx3, well.bottom() - 3.0f, 0x05DCE8FF);

        // Sliding Spring1D glowing antique-brass selection frame (strictly guarded against (0, 0) / off-well coords)
        int visSel = selectedVisibleSlotIndex();
        if (this.selectionFrameReady && visSel >= 0 && visSel < totalSlots) {
            Rect targetCell = al.shelfCells().get(visSel);
            float sx = selSpringX.pos();
            float sy = selSpringY.pos();
            if (targetCell != null && (targetCell.x() > 0 || targetCell.y() > 0)
                    && sx >= well.x() && sy >= well.y()) {
                float sw = al.cellW();
                float sh = al.cellH();
                geo.strokeChamferOctagonRing(sx - 1.1f, sy - 1.1f, sw + 2.2f, sh + 2.2f,
                        NocturnalUiMotion.outerChamfer(2.4f, 1.1f), 1.15f,
                        NocturnalUiMotion.BRASS_HI, NocturnalUiMotion.BRASS_HI, NocturnalUiMotion.BRASS);
                geo.diamond(sx + sw * 0.5f, sy - 1.1f, 1.8f, 1.4f, NocturnalUiMotion.BRASS_HI);
            }
        }
        geo.end();

        // Render 16x16 items + 1.0f integer stack counts + 1.0f monospace price plates
        for (int s = 0; s < totalSlots; s++) {
            int goodsIdx = startIdx + s;
            if (goodsIdx < 0 || goodsIdx >= this.goods.size()) {
                continue;
            }
            Rect cell = al.shelfCells().get(s);
            VendingGoods item = this.goods.get(goodsIdx);
            int bayH = cell.h() - al.pricePlateH();
            int itemX = cell.x() + (cell.w() - 16) / 2;
            int itemY = cell.y() + Math.max(2, (bayH - 16) / 2);

            if (modalTransition.alpha() >= 0.08f) {
                g.renderItem(item.stack, itemX, itemY);
            }

            // Crisp 1.0f integer stack count ONLY when count > 1 (zero 0.75f blur!)
            int count = item.stack.getCount();
            if (count > 1) {
                String countStr = String.valueOf(count);
                int cw = NocturnalUiMotion.monospaceWidth(this.font, countStr);
                NocturnalUiMotion.drawMonospaceString(
                        g, this.font, countStr,
                        cell.right() - cw - 2,
                        cell.y() + bayH - 9,
                        SleeperModalChrome.TEXT_CHAMPAGNE, true);
            }

            // 1.0f integer-pixel monospace price + procedural 5x5 brass coin / emerald token micro-emblem
            boolean affordable = this.purchaseCheck.test(item);
            drawCrispPriceTag(
                    g,
                    cell.x() + 1,
                    cell.bottom() - al.pricePlateH(),
                    cell.w() - 2,
                    al.pricePlateH(),
                    item.price,
                    item.currency,
                    affordable
            );
        }

        // Fine 3px brushed-brass scrollbar when > 15 items
        if (al.maxScrollRows() > 0) {
            Rect rail = al.scrollbarRail();
            boolean railHover = draggingScrollbar || (mouseX >= rail.x() - 3 && mouseX <= rail.right() + 3
                    && mouseY >= rail.y() && mouseY <= rail.bottom());
            int totalRows = (this.goods.size() + GRID_COLUMNS - 1) / GRID_COLUMNS;
            VoyageLedgerArt.drawFineBrassScrollbar(
                    g, rail.x(), rail.y(), rail.h(),
                    this.scrollRows, al.maxScrollRows(),
                    Math.max(rail.h() + 1, totalRows * (al.cellH() + 4)),
                    railHover
            );
        }
    }

    /**
     * Draws a centered {@code 1.0f} integer-pixel monospace price + crisp 5x5 vector coin/token emblem
     * inside a shelf price plate or inspection pedestal (zero {@code 0.5f}/{@code 0.75f} scaling!).
     */
    private void drawCrispPriceTag(
            GuiGraphics g,
            int boxX,
            int boxY,
            int boxW,
            int boxH,
            int price,
            ShopEntry.Currency currency,
            boolean affordable
    ) {
        String digits = String.valueOf(price);
        int digitsW = NocturnalUiMotion.monospaceWidth(this.font, digits);
        int emblemSize = 5;
        int gap = 2;
        boolean showEmblem = (digitsW + gap + emblemSize) <= (boxW - 2);
        int totalW = showEmblem ? (digitsW + gap + emblemSize) : digitsW;

        int startX = boxX + (boxW - totalW) / 2;
        int textY = boxY + (boxH - 8) / 2 + 1;
        int digitColor = affordable
                ? (currency == ShopEntry.Currency.MINIGAME_TOKEN ? 0xFF7ED9A8 : SleeperModalChrome.BRASS_HI)
                : TrainHudChrome.STATE_DANGER_TEXT;

        int afterX = NocturnalUiMotion.drawMonospaceString(
                g, this.font, digits, startX, textY, digitColor, false);

        if (showEmblem) {
            float ecx = afterX + gap + emblemSize * 0.5f;
            float ecy = boxY + boxH * 0.5f + 0.2f;
            VectorBatch geo = VectorBatch.begin(g);
            if (currency == ShopEntry.Currency.MINIGAME_TOKEN) {
                geo.diamond(ecx, ecy, 2.5f, 2.5f, 0xFF237A54);
                geo.diamond(ecx, ecy, 1.7f, 1.7f, 0xFF7CFCA0);
            } else {
                geo.disc(ecx, ecy, 2.4f, 8, NocturnalUiMotion.BRASS_DIM);
                geo.disc(ecx, ecy, 1.75f, 8, NocturnalUiMotion.BRASS_HI);
                geo.diamond(ecx, ecy, 0.85f, 0.85f, 0xFF7A5A28);
            }
            geo.end();
        }
    }

    private void drawColumnDividerMolding(GuiGraphics g, AutomatLayout al) {
        float divX = (al.showcaseWell().right() + al.pedestal().x()) * 0.5f;
        float topY = al.showcaseWell().y() + 4.0f;
        float botY = al.showcaseWell().bottom() - 4.0f;
        VectorBatch geo = VectorBatch.begin(g);
        geo.rect(divX - 0.5f, topY, divX + 0.5f, botY, 0x668A6A35);
        geo.diamond(divX, topY, 1.6f, 1.6f, NocturnalUiMotion.BRASS);
        geo.diamond(divX, (topY + botY) * 0.5f, 1.8f, 1.8f, NocturnalUiMotion.BRASS_HI);
        geo.diamond(divX, botY, 1.6f, 1.6f, NocturnalUiMotion.BRASS);
        geo.end();
    }

    private void drawSelectedPedestal(GuiGraphics g, AutomatLayout al) {
        Rect ped = al.pedestal();
        SleeperModalChrome.drawRecessedTray(g, ped);

        if (!isSelectedIndexValid()) {
            String emptyStr = SleeperModalChrome.truncatePlain(
                    this.font,
                    TrainHudChrome.cleanPlainText(Component.translatable("screen.noellesroles.vending.empty")),
                    ped.w() - 10);
            NocturnalUiMotion.drawSafeString(
                    g, this.font, emptyStr,
                    ped.x() + (ped.w() - this.font.width(emptyStr)) / 2,
                    ped.y() + (ped.h() - 8) / 2,
                    SleeperModalChrome.TEXT_MUTED, false);
            return;
        }

        VendingGoods selected = this.goods.get(this.selectedIndex);
        boolean affordable = this.purchaseCheck.test(selected);

        int iconBox = al.compact() ? 22 : 26;
        int iconBoxX = ped.x() + (al.compact() ? 5 : 6);
        int iconBoxY = ped.y() + (ped.h() - iconBox) / 2;

        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(iconBoxX, iconBoxY, iconBox, iconBox, 2.2f, 0xEE0D162B, 0xF4070C18);
        geo.strokeChamferOctagonRing(iconBoxX, iconBoxY, iconBox, iconBox, 2.2f, 0.85f,
                NocturnalUiMotion.BRASS_HI, NocturnalUiMotion.BRASS, NocturnalUiMotion.BRASS_SHADOW);
        geo.end();

        if (modalTransition.alpha() >= 0.08f) {
            g.renderItem(selected.stack, iconBoxX + (iconBox - 16) / 2, iconBoxY + (iconBox - 16) / 2);
        }
        if (selected.stack.getCount() > 1) {
            String cnt = String.valueOf(selected.stack.getCount());
            int cw = NocturnalUiMotion.monospaceWidth(this.font, cnt);
            NocturnalUiMotion.drawMonospaceString(
                    g, this.font, cnt,
                    iconBoxX + iconBox - cw - 2,
                    iconBoxY + iconBox - 9,
                    SleeperModalChrome.TEXT_CHAMPAGNE, true);
        }

        int textLeft = iconBoxX + iconBox + (al.compact() ? 5 : 6);
        int availTextW = Math.max(36, ped.right() - 5 - textLeft);

        String itemName = SleeperModalChrome.truncatePlain(
                this.font, TrainHudChrome.cleanPlainText(selected.stack.getHoverName()), availTextW);
        int nameY = ped.y() + (al.compact() ? 7 : 10);
        NocturnalUiMotion.drawSafeString(
                g, this.font, itemName, textLeft, nameY, SleeperModalChrome.TEXT_CHAMPAGNE, true);

        // Crisp 1.0f monospace price + currency glyph on second line
        String priceDigits = String.valueOf(selected.price);
        String glyph = selected.currency == ShopEntry.Currency.MINIGAME_TOKEN ? "\uE782" : "\uE781";
        int priceY = nameY + (al.compact() ? 12 : 14);
        int pCol = affordable ? SleeperModalChrome.BRASS_HI : TrainHudChrome.STATE_DANGER_TEXT;
        int afterDigits = NocturnalUiMotion.drawMonospaceString(
                g, this.font, priceDigits, textLeft, priceY, pCol, true);
        NocturnalUiMotion.drawSafeString(
                g, this.font, glyph, afterDigits + 2, priceY,
                selected.currency == ShopEntry.Currency.MINIGAME_TOKEN ? 0xFF7CFCA0 : 0xFFFFFFFF, true);
    }

    /**
     * Procedural Antique-Brass Rotary Dispense Knob (octagonal brushed-brass escutcheon bezel +
     * 12 radial knurled ticks + rotating solid brass T-lever bar) + chamfered actuation plate.
     */
    private void drawRotaryKnobBay(
            GuiGraphics g, AutomatLayout al, int mouseX, int mouseY, float denyAlertT) {
        Rect bay = al.knobBay();
        Rect plate = al.knobPlate();
        boolean bayHovered = !modalTransition.isClosing() && bay.contains(mouseX, mouseY);
        boolean occupied = hasUncollectedItem();
        boolean affordable = isSelectedIndexValid() && this.purchaseCheck.test(this.goods.get(this.selectedIndex));

        float kcx = al.knobCenterX();
        float kcy = al.knobCenterY();
        float kr = al.knobRadius();
        float angleRad = knobAngleSpring.pos() * Mth.DEG_TO_RAD;

        VectorBatch geo = VectorBatch.begin(g);
        // Escutcheon housing plate
        int bayTop = bayHovered ? 0xEE182644 : 0xE8101A30;
        int bayBot = bayHovered ? 0xF40F182D : 0xEE0A1020;
        int bayBdrTop = denyAlertT > 0.05f
                ? TrainHudChrome.STATE_DANGER
                : (bayHovered ? NocturnalUiMotion.BRASS_HI : 0xAA8A6A35);
        int bayBdrBot = denyAlertT > 0.05f
                ? 0xFF702026
                : (bayHovered ? NocturnalUiMotion.BRASS_DIM : NocturnalUiMotion.BRASS_SHADOW);
        geo.fillChamferGradientOctagon(bay.x(), bay.y(), bay.w(), bay.h(), 3.0f, bayTop, bayBot);
        geo.strokeChamferOctagonRing(bay.x(), bay.y(), bay.w(), bay.h(), 3.0f,
                bayHovered ? 1.0f : 0.85f, bayBdrTop, bayBdrTop, bayBdrBot);

        // Outer octagonal antique-brass knob bezel + recessed dark dish
        float bezelBox = kr * 2.0f + 3.0f;
        float bezelChamfer = bezelBox * 0.29f;
        geo.fillChamferGradientOctagon(
                kcx - bezelBox * 0.5f, kcy - bezelBox * 0.5f + 1.0f, bezelBox, bezelBox,
                bezelChamfer, 0x55000000, 0x22000000);
        geo.fillChamferGradientOctagon(
                kcx - bezelBox * 0.5f, kcy - bezelBox * 0.5f, bezelBox, bezelBox,
                bezelChamfer, 0xFF2B2214, 0xFF14100A);
        geo.strokeChamferOctagonRing(
                kcx - bezelBox * 0.5f, kcy - bezelBox * 0.5f, bezelBox, bezelBox,
                bezelChamfer, 1.15f, NocturnalUiMotion.BRASS_HI, NocturnalUiMotion.BRASS, NocturnalUiMotion.BRASS_SHADOW);

        // Inner circular brass ring + 12 radial knurled grip ticks rotating with angleRad
        geo.disc(kcx, kcy, kr - 1.2f, 16, 0xFF0A0F1D);
        geo.ring(kcx, kcy, kr - 2.3f, kr - 1.1f, 16, bayHovered ? NocturnalUiMotion.BRASS_HI : NocturnalUiMotion.BRASS);
        for (int i = 0; i < 12; i++) {
            float tickA = angleRad + i * (Mth.TWO_PI / 12.0f);
            float cs = Mth.cos(tickA);
            float sn = Mth.sin(tickA);
            geo.line(kcx + cs * (kr - 4.0f), kcy + sn * (kr - 4.0f),
                    kcx + cs * (kr - 2.4f), kcy + sn * (kr - 2.4f),
                    0.75f, (i & 1) == 0 ? NocturnalUiMotion.BRASS_HI : 0x998A6A35);
        }

        // Rotating 3D-shaded solid antique-brass T-lever bar across knob center
        float dirX = Mth.cos(angleRad - Mth.HALF_PI);
        float dirY = Mth.sin(angleRad - Mth.HALF_PI);
        float barLen = kr - 2.6f;
        // Lever drop shadow
        geo.line(kcx - dirX * barLen, kcy - dirY * barLen + 1.1f,
                kcx + dirX * barLen, kcy + dirY * barLen + 1.1f, 3.6f, 0x77000000);
        // Lever brass body + specular spine + pointer tip diamond
        geo.line(kcx - dirX * barLen, kcy - dirY * barLen,
                kcx + dirX * barLen, kcy + dirY * barLen, 3.2f, NocturnalUiMotion.BRASS);
        geo.line(kcx - dirX * (barLen - 1.0f), kcy - dirY * (barLen - 1.0f),
                kcx + dirX * (barLen - 1.0f), kcy + dirY * (barLen - 1.0f), 1.25f, NocturnalUiMotion.BRASS_HI);
        geo.disc(kcx, kcy, 2.6f, 10, NocturnalUiMotion.BRASS_SHADOW);
        geo.diamond(kcx + dirX * (barLen - 1.6f), kcy + dirY * (barLen - 1.6f), 1.6f, 1.6f, 0xFFFFF0C2);
        geo.diamond(kcx, kcy, 1.5f, 1.5f, NocturnalUiMotion.BRASS_HI);

        // Right actuation plate ("旋钮出货")
        int pTop;
        int pBot;
        int pBdr;
        int pTxt;
        if (occupied || !affordable || denyAlertT > 0.05f) {
            pTop = bayHovered ? 0xEA36161F : 0xDC240E15;
            pBot = bayHovered ? 0xF0220C12 : 0xE617080D;
            pBdr = occupied ? TrainHudChrome.STATE_WARN : TrainHudChrome.STATE_DANGER;
            pTxt = occupied ? 0xFFF5D08A : 0xFFFFC2BC;
        } else {
            pTop = bayHovered ? 0xF22B4170 : 0xE81E2F54;
            pBot = bayHovered ? 0xF61A294B : 0xF0121D37;
            pBdr = bayHovered ? NocturnalUiMotion.BRASS_HI : NocturnalUiMotion.BRASS;
            pTxt = bayHovered ? NocturnalUiMotion.BRASS_HI : SleeperModalChrome.TEXT_CHAMPAGNE;
        }
        geo.fillChamferGradientOctagon(plate.x(), plate.y(), plate.w(), plate.h(), 2.4f, pTop, pBot);
        geo.strokeChamferOctagonRing(plate.x(), plate.y(), plate.w(), plate.h(), 2.4f,
                bayHovered ? 1.0f : 0.85f, pBdr, pBdr, pBdr);
        geo.end();

        String actuateStr = SleeperModalChrome.truncatePlain(
                this.font,
                TrainHudChrome.cleanPlainText(Component.translatable("screen.noellesroles.vending.turn_dispense")),
                plate.w() - 6);
        NocturnalUiMotion.drawSafeString(
                g, this.font, actuateStr,
                plate.x() + (plate.w() - this.font.width(actuateStr)) / 2,
                plate.y() + (plate.h() - 8) / 2,
                pTxt, true);
    }

    /**
     * Lower Illuminated Brass Pickup Chute ({@code 取货口}) with hinged brass shutter flap,
     * realistic two-bounce gravity drop, and warm 2700K amber pickup beacon pulse.
     */
    private void drawPickupChute(
            GuiGraphics g, AutomatLayout al, int mouseX, int mouseY, boolean lowMotion, long nowMs) {
        Rect chute = al.pickupChute();
        boolean hasItem = hasUncollectedItem();
        boolean hovered = !modalTransition.isClosing() && chute.contains(mouseX, mouseY);
        float flashT = collectFlashSec >= 0.0f ? Mth.clamp(1.0f - collectFlashSec / 0.24f, 0.0f, 1.0f) : 0.0f;

        float dropNorm = 1.0f;
        float flapOpenRatio = 0.0f;
        if (this.droppedItem.phase == DropPhase.FALLING) {
            float u = lowMotion ? 1.0f : Mth.clamp(this.droppedItem.elapsedSec / DROP_DURATION_SEC, 0.0f, 1.0f);
            dropNorm = computeTwoBounceDropNorm(u);
            if (u < 0.44f) {
                flapOpenRatio = Mth.sin((u / 0.44f) * Mth.PI);
            }
        }

        float beaconPulse = 0.0f;
        if (hasItem) {
            beaconPulse = (lowMotion || auditPreviewFrozen)
                    ? 0.85f
                    : (0.62f + 0.38f * Mth.sin(nowMs * 0.0075f));
        }

        VectorBatch geo = VectorBatch.begin(g);
        // Deep recessed delivery chute housing
        geo.fillChamferGradientOctagon(chute.x(), chute.y(), chute.w(), chute.h(), 3.0f, 0xF404070F, 0xF809101F);

        // Warm 2700K amber pickup beacon spotlight inside chute when item is waiting!
        if (hasItem || flashT > 0.02f) {
            float glowStrength = Math.max(beaconPulse, flashT);
            int topGlow = TrainHudChrome.withFixedAlpha(0xFFFFD685, Math.round(92.0f * glowStrength));
            int botGlow = TrainHudChrome.withFixedAlpha(0xFFD89B3C, Math.round(36.0f * glowStrength));
            geo.fillChamferGradientOctagon(
                    chute.x() + 2.0f, chute.y() + 6.0f, chute.w() - 4.0f, chute.h() - 8.0f,
                    2.2f, topGlow, botGlow);
        }

        // Hinged top antique-brass shutter flap (swings open when item drops through!)
        float flapH = (al.compact() ? 5.5f : 7.0f) * (1.0f - 0.55f * flapOpenRatio);
        geo.rectV(chute.x() + 2.5f, chute.y() + 1.5f, chute.right() - 2.5f, chute.y() + 1.5f + flapH,
                0xEE332716, 0xEE18120A);
        geo.rectH(chute.x() + 3.0f, chute.y() + 1.5f + flapH - 0.9f, chute.right() - 3.0f, chute.y() + 1.5f + flapH,
                NocturnalUiMotion.BRASS_DIM, NocturnalUiMotion.BRASS_HI);
        // Left & right brass flap hinge rivets
        NocturnalUiMotion.appendCornerBrassRivet(geo, chute.x() + 5.5f, chute.y() + 4.0f, true);
        NocturnalUiMotion.appendCornerBrassRivet(geo, chute.right() - 5.5f, chute.y() + 4.0f, true);

        // Velvet cushioned landing pad at bottom of chute
        geo.rectH(chute.x() + 6.0f, chute.bottom() - 4.0f, chute.right() - 6.0f, chute.bottom() - 2.2f,
                0x668A6A35, hasItem ? 0xCCF4D894 : 0x668A6A35);

        int bdrCol = hasItem
                ? TrainHudChrome.lerpColor(NocturnalUiMotion.BRASS, NocturnalUiMotion.BRASS_HI, beaconPulse)
                : (hovered ? NocturnalUiMotion.BRASS : 0x788A6A35);
        geo.strokeChamferOctagonRing(chute.x(), chute.y(), chute.w(), chute.h(), 3.0f,
                hasItem ? 1.10f : 0.85f, bdrCol, bdrCol, NocturnalUiMotion.BRASS_SHADOW);
        geo.end();

        // Render dispensed item inside clipped chute aperture with two-bounce gravity drop
        if (hasItem && modalTransition.alpha() >= 0.08f) {
            int cavityTop = chute.y() + (al.compact() ? 6 : 8);
            int floorItemY = chute.bottom() - 16 - (al.compact() ? 5 : 7);
            int startItemY = cavityTop - 10;
            int itemY = Math.round(Mth.lerp(dropNorm, startItemY, floorItemY));
            int itemX = chute.x() + (al.compact() ? 10 : 12);

            SleeperModalChrome.enableModalScissor(
                    g, chute.x() + 2, chute.y() + 2, chute.right() - 2, chute.bottom() - 2);
            try {
                g.renderItem(this.droppedItem.stack, itemX, itemY);
            } finally {
                g.disableScissor();
            }

            // Crisp 1.0f "点击取走" prompt beside the illuminated item
            int promptLeft = itemX + 20;
            int availPromptW = Math.max(28, chute.right() - 5 - promptLeft);
            String pickStr = SleeperModalChrome.truncatePlain(
                    this.font,
                    TrainHudChrome.cleanPlainText(Component.translatable("screen.noellesroles.vending.click_pickup_short")),
                    availPromptW);
            NocturnalUiMotion.drawSafeString(
                    g, this.font, pickStr,
                    promptLeft,
                    chute.y() + (chute.h() - 8) / 2 + 2,
                    hovered ? NocturnalUiMotion.BRASS_HI : SleeperModalChrome.TEXT_CHAMPAGNE,
                    true);
        } else {
            // Engraved idle "取货口" label
            String chuteLabel = SleeperModalChrome.truncatePlain(
                    this.font,
                    TrainHudChrome.cleanPlainText(Component.translatable("screen.noellesroles.vending.chute_label")),
                    chute.w() - 12);
            NocturnalUiMotion.drawSafeString(
                    g, this.font, chuteLabel,
                    chute.x() + (chute.w() - this.font.width(chuteLabel)) / 2,
                    chute.y() + (chute.h() - 8) / 2 + 3,
                    SleeperModalChrome.TEXT_MUTED,
                    false);
        }
    }

    private void drawFooterBar(GuiGraphics g, AutomatLayout al, long nowMs) {
        String customStatus = null;
        if (hasUncollectedItem()) {
            customStatus = TrainHudChrome.cleanPlainText(
                    Component.translatable("screen.vending_machine.click_to_pick"));
        } else if (activeStatusKey != null && (nowMs - activeStatusTimestampMs) <= STATUS_TOAST_DURATION_MS) {
            customStatus = TrainHudChrome.cleanPlainText(Component.translatable(activeStatusKey));
        } else {
            activeStatusKey = null;
        }

        if (customStatus != null && activeStatusDanger && !hasUncollectedItem()) {
            // Highlight danger status bar with soft coral accent
            Rect footer = al.footer();
            VectorBatch geo = VectorBatch.begin(g);
            geo.fillChamferGradientOctagon(footer.x(), footer.y(), footer.w(), footer.h(), 2.0f,
                    0xCC240C12, 0xD815070B);
            geo.strokeChamferOctagonRing(footer.x(), footer.y(), footer.w(), footer.h(), 2.0f, 0.80f,
                    TrainHudChrome.STATE_DANGER, TrainHudChrome.STATE_DANGER, 0x886B2026);
            geo.end();
            String fit = SleeperModalChrome.truncatePlain(this.font, customStatus, footer.w() - 16);
            NocturnalUiMotion.drawSafeString(
                    g, this.font, fit,
                    footer.x() + (footer.w() - this.font.width(fit)) / 2,
                    footer.y() + (footer.h() - 8) / 2,
                    TrainHudChrome.STATE_DANGER_TEXT, false);
            return;
        }

        SleeperModalChrome.drawFooterPreviewBar(
                g, this.font, al.footer(), null, customStatus,
                Component.translatable("screen.noellesroles.vending.footer_hint"));
    }

    private void renderAutomatTooltips(GuiGraphics g, AutomatLayout al, int mouseX, int mouseY) {
        if (this.hoveredGoodsIndex >= 0 && this.hoveredGoodsIndex < this.goods.size()) {
            VendingGoods item = this.goods.get(this.hoveredGoodsIndex);
            if (!item.stack.isEmpty()) {
                g.renderTooltip(this.font, item.stack, mouseX, mouseY);
                return;
            }
        }
        if (al.pickupChute().contains(mouseX, mouseY) && hasUncollectedItem()) {
            g.renderTooltip(this.font,
                    Component.translatable("gui.vendingmachine.collect.tooltip"), mouseX, mouseY);
            return;
        }
        if (al.knobBay().contains(mouseX, mouseY)) {
            Component tip = hasUncollectedItem()
                    ? Component.translatable("screen.noellesroles.vending.collect_before_close")
                    : Component.translatable("gui.vendingmachine.knob.tooltip");
            g.renderTooltip(this.font, tip, mouseX, mouseY);
        }
    }

    // ==================== 5. 购买、掉落与取货业务状态机 ====================

    private void onKnobPressed() {
        if (!isSelectedIndexValid()) {
            playClickSound(0.9f);
            return;
        }
        // Strict business rule: dispensed DroppedItem in pickup chute MUST be collected before buying another!
        if (hasUncollectedItem()) {
            this.auditPreviewFrozen = false;
            this.denyShakeElapsedSec = 0.0f;
            postStatusMessage("screen.noellesroles.vending.collect_before_close", true);
            playClickSound(0.75f);
            return;
        }

        VendingGoods selected = this.goods.get(this.selectedIndex);
        if (!this.purchaseCheck.test(selected)) {
            this.auditPreviewFrozen = false;
            this.denyShakeElapsedSec = 0.0f;
            String failKey = selected.currency == ShopEntry.Currency.MINIGAME_TOKEN
                    ? "noellesroles.not_enough_minigame_token"
                    : "noellesroles.not_enough_money";
            postStatusMessage(failKey, true);
            playClickSound(0.72f);
            return;
        }

        // Affordable: actuate 180-degree 2nd-order spring rotary twist-and-return!
        this.auditPreviewFrozen = false;
        this.knobHoldTimerSec = 0.0f;
        playClickSound(1.06f);

        ItemStack purchaseStack = selected.stack.copy();
        cacheSelected = selected;
        if (this.blockPos != null && Minecraft.getInstance().getConnection() != null) {
            ClientPlayNetworking.send(new VendingMachinesBuyC2SPacket(
                    this.blockPos,
                    BuiltInRegistries.ITEM.getKey(purchaseStack.getItem()).toString(),
                    this.selectedIndex));
        } else if (this.blockPos == null) {
            startDropAnimationForSelection(selected);
        }
        this.onPurchaseTriggered.accept(purchaseStack.copy(), selected.price);
    }

    private void startDropAnimationForSelection(@Nullable VendingGoods selected) {
        VendingGoods src = selected != null
                ? selected
                : (isSelectedIndexValid() ? this.goods.get(this.selectedIndex) : null);
        if (src == null || src.stack.isEmpty()) {
            return;
        }
        ItemStack droppedStack = src.stack.copy();
        droppedStack.setCount(1);
        this.droppedItem.stack = droppedStack;
        this.droppedItem.elapsedSec = 0.0f;
        if (SleeperModalChrome.isLowMotion()) {
            this.droppedItem.phase = DropPhase.READY_TO_COLLECT;
            playDropReadySound();
        } else {
            this.droppedItem.phase = DropPhase.FALLING;
        }
    }

    private void collectDroppedItem() {
        if (!hasUncollectedItem()) {
            return;
        }
        this.auditPreviewFrozen = false;
        this.collectFlashSec = 0.0f;
        ItemStack collected = this.droppedItem.stack.copy();
        this.droppedItem.clear();
        this.activeStatusKey = null;
        this.onCollectDroppedItem.accept(collected);
        playCollectSound();
    }

    public void addPurchaseMessage(String key) {
        if (key == null || key.isBlank()) {
            return;
        }
        if ("noellesroles.bought_item".equals(key)) {
            startDropAnimationForSelection(cacheSelected);
            postStatusMessage(key, false);
        } else {
            this.auditPreviewFrozen = false;
            this.denyShakeElapsedSec = 0.0f;
            postStatusMessage(key, true);
        }
    }

    private void postStatusMessage(String translationKey, boolean danger) {
        this.activeStatusKey = translationKey;
        this.activeStatusDanger = danger;
        this.activeStatusTimestampMs = Util.getMillis();
    }

    // ==================== 6. 鼠标与键盘事件路由 ====================

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (modalTransition.isClosing()) {
            return true;
        }
        if (button == 0 && layout != null) {
            if (layout.closeBtn().contains(mouseX, mouseY)) {
                requestClose();
                return true;
            }
            if (layout.pickupChute().contains(mouseX, mouseY) && hasUncollectedItem()) {
                collectDroppedItem();
                return true;
            }
            if (layout.knobBay().contains(mouseX, mouseY)) {
                onKnobPressed();
                return true;
            }
            if (layout.maxScrollRows() > 0) {
                Rect rail = layout.scrollbarRail();
                if (mouseX >= rail.x() - 3 && mouseX <= rail.right() + 3
                        && mouseY >= rail.y() && mouseY <= rail.bottom()) {
                    this.draggingScrollbar = true;
                    this.dragStartMouseY = mouseY;
                    this.dragStartScrollRow = this.scrollRows;
                    return true;
                }
            }
            int clickedSlot = getGoodsIndexAt(layout, mouseX, mouseY);
            if (clickedSlot >= 0) {
                this.selectedIndex = clickedSlot;
                playClickSound(1.0f);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.draggingScrollbar && layout != null && layout.maxScrollRows() > 0) {
            Rect rail = layout.scrollbarRail();
            double travel = Math.max(1.0, rail.h() - 18.0);
            int deltaRows = (int) Math.round(((mouseY - dragStartMouseY) / travel) * layout.maxScrollRows());
            int nextRow = Mth.clamp(dragStartScrollRow + deltaRows, 0, layout.maxScrollRows());
            if (nextRow != this.scrollRows) {
                this.scrollRows = nextRow;
                this.selectionSpringSnapPending = true;
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        this.draggingScrollbar = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (layout != null && layout.maxScrollRows() > 0 && layout.showcaseWell().contains(mouseX, mouseY)) {
            int prev = this.scrollRows;
            if (verticalAmount > 0) {
                this.scrollRows--;
            } else if (verticalAmount < 0) {
                this.scrollRows++;
            }
            clampScrollRows();
            if (this.scrollRows != prev) {
                this.selectionSpringSnapPending = true;
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (SleeperModalChrome.handleGlobalHotkeys(keyCode)) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE
                || (this.minecraft != null && this.minecraft.options.keyInventory.matches(keyCode, scanCode))) {
            requestClose();
            return true;
        }
        if (!this.goods.isEmpty()) {
            if (keyCode == GLFW.GLFW_KEY_RIGHT && selectedIndex + 1 < goods.size()) {
                selectedIndex++;
                ensureSelectedVisible();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_LEFT && selectedIndex - 1 >= 0) {
                selectedIndex--;
                ensureSelectedVisible();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_DOWN && selectedIndex + GRID_COLUMNS < goods.size()) {
                selectedIndex += GRID_COLUMNS;
                ensureSelectedVisible();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_UP && selectedIndex - GRID_COLUMNS >= 0) {
                selectedIndex -= GRID_COLUMNS;
                ensureSelectedVisible();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER || keyCode == GLFW.GLFW_KEY_SPACE) {
                if (hasUncollectedItem()) {
                    collectDroppedItem();
                } else {
                    onKnobPressed();
                }
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void ensureSelectedVisible() {
        if (!isSelectedIndexValid()) {
            return;
        }
        int row = selectedIndex / GRID_COLUMNS;
        if (row < scrollRows) {
            scrollRows = row;
            selectionSpringSnapPending = true;
        } else if (row >= scrollRows + VISIBLE_ROWS) {
            scrollRows = row - VISIBLE_ROWS + 1;
            selectionSpringSnapPending = true;
        }
        clampScrollRows();
    }

    private int getGoodsIndexAt(AutomatLayout al, double mouseX, double mouseY) {
        if (!al.showcaseWell().contains(mouseX, mouseY)) {
            return -1;
        }
        int start = this.scrollRows * GRID_COLUMNS;
        for (int i = 0; i < al.shelfCells().size(); i++) {
            if (al.shelfCells().get(i).contains(mouseX, mouseY)) {
                int idx = start + i;
                return (idx >= 0 && idx < this.goods.size()) ? idx : -1;
            }
        }
        return -1;
    }

    private boolean isSelectedIndexValid() {
        return this.selectedIndex >= 0 && this.selectedIndex < this.goods.size();
    }

    private int getMaxScrollRows() {
        int totalRows = this.goods.isEmpty() ? 0 : (this.goods.size() + GRID_COLUMNS - 1) / GRID_COLUMNS;
        return Math.max(0, totalRows - VISIBLE_ROWS);
    }

    private void clampScrollRows() {
        this.scrollRows = Mth.clamp(this.scrollRows, 0, getMaxScrollRows());
    }

    private void playClickSound(float pitch) {
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch));
        }
    }

    private void playDropReadySound() {
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ITEM_FRAME_REMOVE_ITEM, 1.0F));
        }
    }

    private void playCollectSound() {
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ITEM_PICKUP, 1.2F, 1.0F));
            client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8F, 1.3F));
        }
    }

    private static final class VendingGoods {
        private final ItemStack stack;
        private final int price;
        private final ShopEntry.Currency currency;

        private VendingGoods(ItemStack stack, int price, ShopEntry.Currency currency) {
            this.stack = stack;
            this.price = price;
            this.currency = currency == null ? ShopEntry.Currency.MONEY : currency;
        }
    }

    private enum DropPhase {
        NONE, FALLING, READY_TO_COLLECT
    }

    private static final class DroppedItem {
        private ItemStack stack = ItemStack.EMPTY;
        private float elapsedSec = 0.0f;
        private DropPhase phase = DropPhase.NONE;

        private void clear() {
            this.stack = ItemStack.EMPTY;
            this.phase = DropPhase.NONE;
            this.elapsedSec = 0.0f;
        }
    }
}
