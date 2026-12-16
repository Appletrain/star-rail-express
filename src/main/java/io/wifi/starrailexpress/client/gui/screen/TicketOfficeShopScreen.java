// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen;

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
import io.wifi.starrailexpress.content.item.AdmissionTicketItem;
import io.wifi.starrailexpress.network.TicketPayload;
import io.wifi.starrailexpress.util.ShopEntry;
import io.wifi.utils.client.betterrender.OptimizedTextRenderer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;
import java.util.UUID;

/**
 * 「星夜列车 · 站台黄铜售票窗口 (Platform Brass Ticket Window)」
 *
 * <p>零图集像素增长，100% 即时 {@code POSITION_COLOR} 程序化 Art Deco 站台拱格栅、
 * 真正双侧半圆打孔乘车证（{@link VectorBatch#fillTicketGradientDualNotch}）、
 * 右上角 {@link TrainHudChrome#renderInventoryTopRightPlaque} 实时同步滚轮票币铭牌、
 * 200ms 2700K 乘务打孔火漆回弹闪光及 300ms 余额不足阻尼横摇拒止反馈。</p>
 */
@Environment(EnvType.CLIENT)
public class TicketOfficeShopScreen extends Screen {

    public static final float TICKET_MAIN_RATIO = 0.71f;
    public static final float PUNCH_DURATION_SEC = 0.200f;
    public static final float DENY_SHAKE_DURATION_SEC = 0.300f;
    public static final float DENY_SHAKE_AMPLITUDE_PX = 4.5f;
    public static final float HOVER_SPRING_OMEGA = 26.0f;
    public static final float HOVER_SPRING_ZETA = 0.86f;

    private static volatile @Nullable Integer auditBalanceOverride = null;

    private final BlockPos pos;
    private final CompoundTag data;
    private final ShopEntry.Currency currency;
    private final ItemStack ticket;
    private final UUID ticketUuid;
    private final String serialCode;
    private final int price;
    private final int uses;
    private final int maxPurchases;

    private final ModalTransition modalTransition = new ModalTransition();
    private final Spring1D cardHoverSpring = new Spring1D(0.0f);
    private boolean transitionInitialized = false;
    private long lastFrameMs = -1L;

    private @Nullable TicketWindowLayout layout;
    private @Nullable TicketPurchaseButton buyButton;

    private boolean pendingBuyDispatch = false;
    private boolean buyPacketDispatched = false;
    private float punchElapsedSec = -1.0f;
    private float denyShakeElapsedSec = -1.0f;
    private boolean auditMotionFrozen = false;

    public TicketOfficeShopScreen(BlockPos pos, CompoundTag data) {
        super(Component.translatable("screen.starrailexpress.ticket_office.window_title"));
        this.pos = pos;
        this.data = data != null ? data.copy() : new CompoundTag();
        this.currency = ShopEntry.Currency.fromSerializedName(this.data.getString("Currency"));
        this.ticketUuid = readTicketId(this.data);
        this.uses = this.data.contains("Uses") ? this.data.getInt("Uses") : 1;
        this.price = Math.max(0, this.data.getInt("Price"));
        this.maxPurchases = this.data.contains("MaxPurchases") ? this.data.getInt("MaxPurchases") : -1;
        this.ticket = AdmissionTicketItem.create(this.ticketUuid, this.data.getString("TicketName"), this.uses);
        int serialSeed = (int) (this.ticketUuid.getMostSignificantBits() ^ this.ticketUuid.getLeastSignificantBits());
        if (serialSeed == 0 && pos != null) {
            serialSeed = pos.hashCode();
        }
        this.serialCode = String.format(Locale.ROOT, "No.%04X", (serialSeed & 0xFFFF) == 0 ? 0x270B : (serialSeed & 0xFFFF));
    }

    private static UUID readTicketId(CompoundTag data) {
        try {
            return UUID.fromString(data.getString("TicketId"));
        } catch (IllegalArgumentException e) {
            return new UUID(0L, 0L);
        }
    }

    // ==================== 1. 审计与测试桥接钩子 ====================

    public ModalTransition modalTransition() {
        return modalTransition;
    }

    public void seekModalTransitionForAudit(float normalizedPhase, boolean exiting) {
        SleeperModalChrome.registerActiveTransition(modalTransition);
        modalTransition.seekForAudit(normalizedPhase, exiting);
    }

    public void triggerAuditPunchPreview() {
        triggerAuditPunchPreview(0.42f);
    }

    public void triggerAuditPunchPreview(float normalizedProgress) {
        this.auditMotionFrozen = true;
        this.denyShakeElapsedSec = -1.0f;
        this.punchElapsedSec = Mth.clamp(normalizedProgress, 0.0f, 1.0f) * PUNCH_DURATION_SEC;
        this.cardHoverSpring.snap(1.0f);
    }

    public void triggerAuditDenyShake() {
        triggerAuditDenyShake(0.22f);
    }

    public void triggerAuditDenyShake(float normalizedProgress) {
        this.auditMotionFrozen = true;
        this.punchElapsedSec = -1.0f;
        this.denyShakeElapsedSec = Mth.clamp(normalizedProgress, 0.0f, 1.0f) * DENY_SHAKE_DURATION_SEC;
    }

    public void clearAuditMotionFreeze() {
        this.auditMotionFrozen = false;
        this.punchElapsedSec = -1.0f;
        this.denyShakeElapsedSec = -1.0f;
    }

    public static void setAuditBalanceOverride(@Nullable Integer balanceOverride) {
        auditBalanceOverride = balanceOverride;
    }

    public static void clearAuditOverrides() {
        auditBalanceOverride = null;
    }

    public static float computeDenyShakeOffsetPx(float elapsedSec, boolean lowMotion) {
        if (lowMotion || elapsedSec < 0.0f || elapsedSec >= DENY_SHAKE_DURATION_SEC) {
            return 0.0f;
        }
        float u = Mth.clamp(elapsedSec / DENY_SHAKE_DURATION_SEC, 0.0f, 1.0f);
        float envelope = (1.0f - u) * (1.0f - u);
        return DENY_SHAKE_AMPLITUDE_PX * envelope * Mth.sin(u * 3.0f * Mth.PI);
    }

    // ==================== 2. 纯函数双分辨率售票窗口几何求解器 ====================

    public record TicketWindowLayout(
            Rect panel,
            Rect header,
            Rect closeBtn,
            Rect archGrille,
            Rect counterWell,
            Rect boardingPass,
            Rect buyBtn,
            Rect footer,
            int stubSplitOffset,
            boolean compact
    ) {
        public int stubSeamX() {
            return boardingPass.x() + stubSplitOffset;
        }

        public float sideNotchRadius() {
            return compact ? 3.2f : 3.8f;
        }

        public float spineNotchHalfGap() {
            return sideNotchRadius() + 0.95f;
        }
    }

    /**
     * Solves responsive ticket-window geometry across {@code 960x540}, {@code 854x480}, {@code 640x360},
     * {@code 480x270}, and {@code 427x240}, ensuring {@code panel.y() >= 22} (clearing the top-right
     * {@code TrainHudChrome} balance plaque) and {@code panel.bottom() <= screenH - 28}
     * (clearing the bottom 22px brass hotbar).
     */
    public static TicketWindowLayout solveTicketWindowLayout(int screenW, int screenH) {
        boolean compact = screenH <= 295 || screenW < 520;
        boolean ultraCompact = screenH < 252;

        int panelW = Math.min(Math.max(244, screenW - 20), compact ? 298 : 328);
        int padX = compact ? 11 : 13;
        int wellInsetX = compact ? 6 : 7;

        int headerH = SleeperModalChrome.HEADER_HEIGHT; // 26px
        int gapAfterHeader = ultraCompact ? 2 : (compact ? 3 : 5);
        int archGrilleH = ultraCompact ? 15 : (compact ? 18 : 26);
        int gapAfterGrille = ultraCompact ? 2 : (compact ? 3 : 4);
        int wellPadV = ultraCompact ? 4 : (compact ? 5 : 7);
        int passH = ultraCompact ? 62 : (compact ? 68 : 80);
        int counterWellH = wellPadV * 2 + passH;
        int gapAfterWell = ultraCompact ? 3 : (compact ? 4 : 6);
        int buyBtnH = ultraCompact ? 17 : (compact ? 18 : 20);
        int buyBtnW = Math.min(panelW - padX * 2 - 12, compact ? 164 : 184);
        int gapAfterBtn = ultraCompact ? 2 : (compact ? 3 : 5);
        int footerH = ultraCompact ? 12 : (compact ? 13 : 14);
        int bottomPad = ultraCompact ? 3 : (compact ? 4 : 6);

        int panelH = headerH + gapAfterHeader
                + archGrilleH + gapAfterGrille
                + counterWellH + gapAfterWell
                + buyBtnH + gapAfterBtn
                + footerH + bottomPad;

        int safeTop = ultraCompact ? 21 : 23;
        int maxBottom = Math.max(safeTop + 140, screenH - 28);
        int panelX = (screenW - panelW) / 2;
        int panelY;
        if (panelH <= maxBottom - safeTop) {
            panelY = safeTop + (maxBottom - safeTop - panelH) / 2;
        } else {
            panelY = Math.max(6, maxBottom - panelH);
        }

        Rect panel = new Rect(panelX, panelY, panelW, panelH);
        Rect header = new Rect(panelX, panelY, panelW, headerH);
        Rect closeBtn = new Rect(panelX + panelW - 22, panelY + 5, 16, 16);

        int innerW = panelW - padX * 2;
        int yCursor = panelY + headerH + gapAfterHeader;

        Rect archGrille = new Rect(panelX + padX, yCursor, innerW, archGrilleH);
        yCursor += archGrilleH + gapAfterGrille;

        Rect counterWell = new Rect(panelX + padX, yCursor, innerW, counterWellH);
        int passW = counterWell.w() - wellInsetX * 2;
        Rect boardingPass = new Rect(counterWell.x() + wellInsetX, counterWell.y() + wellPadV, passW, passH);
        int stubSplitOffset = Math.round(passW * TICKET_MAIN_RATIO);
        yCursor += counterWellH + gapAfterWell;

        Rect buyBtn = new Rect(panelX + (panelW - buyBtnW) / 2, yCursor, buyBtnW, buyBtnH);
        yCursor += buyBtnH + gapAfterBtn;

        Rect footer = new Rect(panelX + padX, yCursor, innerW, footerH);

        return new TicketWindowLayout(
                panel, header, closeBtn, archGrille, counterWell, boardingPass,
                buyBtn, footer, stubSplitOffset, compact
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
        this.layout = solveTicketWindowLayout(this.width, this.height);

        clearWidgets();
        Rect btnRect = this.layout.buyBtn();
        this.buyButton = new TicketPurchaseButton(btnRect.x(), btnRect.y(), btnRect.w(), btnRect.h());
        addWidget(this.buyButton);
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

    private int currentCurrencyBalance() {
        Integer override = auditBalanceOverride;
        if (override != null) {
            return Math.max(0, override);
        }
        Minecraft mc = this.minecraft;
        if (mc == null || mc.player == null) {
            return 0;
        }
        return Math.max(0, this.currency.getBalance(mc.player));
    }

    private boolean isAffordable() {
        return currentCurrencyBalance() >= this.price;
    }

    private void attemptPurchase() {
        if (modalTransition.isClosing() || pendingBuyDispatch || buyPacketDispatched) {
            return;
        }
        if (!isAffordable()) {
            this.auditMotionFrozen = false;
            this.denyShakeElapsedSec = 0.0f;
            playUiSound(0.72f);
            return;
        }
        playUiSound(1.08f);
        if (SleeperModalChrome.isLowMotion()) {
            dispatchBuyNow();
            onClose();
            return;
        }
        this.auditMotionFrozen = false;
        this.pendingBuyDispatch = true;
        this.punchElapsedSec = 0.0f;
    }

    private void dispatchBuyNow() {
        if (buyPacketDispatched) {
            return;
        }
        buyPacketDispatched = true;
        pendingBuyDispatch = false;
        if (this.pos != null && Minecraft.getInstance().getConnection() != null) {
            ClientPlayNetworking.send(new TicketPayload.BuyTicket(this.pos));
        }
    }

    private void flushPendingPurchaseIfNeeded() {
        if (pendingBuyDispatch && !buyPacketDispatched) {
            dispatchBuyNow();
        }
    }

    private void requestClose() {
        flushPendingPurchaseIfNeeded();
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
    public void removed() {
        flushPendingPurchaseIfNeeded();
        super.removed();
    }

    @Override
    public void onClose() {
        flushPendingPurchaseIfNeeded();
        super.onClose();
    }

    private void playUiSound(float pitch) {
        if (this.minecraft != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch));
        }
    }

    // ==================== 4. 渲染管线 ====================

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Suppress vanilla 1.21 Gaussian blur; anti-banding dithered sleeper backdrop is drawn in render()
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long now = Util.getMillis();
        boolean lowMotion = SleeperModalChrome.isLowMotion();
        modalTransition.update(now, lowMotion);
        if (modalTransition.isCloseCompleted()) {
            return;
        }

        float dt = lastFrameMs < 0L ? 0.016f : Mth.clamp((now - lastFrameMs) / 1000.0f, 0.0f, 0.1f);
        lastFrameMs = now;

        if (!auditMotionFrozen && !modalTransition.isAuditFrozen()) {
            if (pendingBuyDispatch && punchElapsedSec >= 0.0f) {
                punchElapsedSec += dt;
                if (punchElapsedSec >= PUNCH_DURATION_SEC) {
                    dispatchBuyNow();
                    modalTransition.beginClose(this::onClose, lowMotion);
                }
            }
            if (denyShakeElapsedSec >= 0.0f) {
                denyShakeElapsedSec += dt;
                if (denyShakeElapsedSec >= DENY_SHAKE_DURATION_SEC) {
                    denyShakeElapsedSec = -1.0f;
                }
            }
        }

        if (layout == null || layout.panel().w() <= 0) {
            layout = solveTicketWindowLayout(this.width, this.height);
        }
        TicketWindowLayout tl = this.layout;

        SleeperModalChrome.drawBackdrop(g, this.width, this.height, modalTransition);

        float fade = modalTransition.alpha();
        if (!lowMotion && fade > 0.05f) {
            NocturnalUiMotion.drawWarmTungstenGlow(
                    g,
                    tl.panel().x() + tl.panel().w() * 0.5f,
                    tl.archGrille().y() + tl.archGrille().h() * 0.6f,
                    tl.panel().w() * 0.54f,
                    56.0f,
                    0.72f * fade
            );
        }

        renderTopRightWalletPlaque(g, partialTick);

        boolean passHovered = !modalTransition.isClosing()
                && !pendingBuyDispatch
                && (tl.boardingPass().contains(mouseX, mouseY) || tl.buyBtn().contains(mouseX, mouseY));
        if (!auditMotionFrozen) {
            cardHoverSpring.step(passHovered ? 1.0f : 0.0f, dt, HOVER_SPRING_OMEGA, HOVER_SPRING_ZETA, lowMotion);
        }

        float shakeDx = computeDenyShakeOffsetPx(denyShakeElapsedSec, lowMotion);
        float denyAlertT = denyShakeElapsedSec >= 0.0f
                ? Mth.clamp(1.0f - (denyShakeElapsedSec / DENY_SHAKE_DURATION_SEC), 0.0f, 1.0f)
                : 0.0f;
        float punchT = punchElapsedSec >= 0.0f
                ? Mth.clamp(punchElapsedSec / PUNCH_DURATION_SEC, 0.0f, 1.0f)
                : -1.0f;

        SleeperModalChrome.beginModalContent(g, modalTransition);
        try {
            if (Math.abs(shakeDx) > 0.05f) {
                g.pose().pushPose();
                g.pose().translate(Math.round(shakeDx), 0.0f, 0.0f);
            }
            try {
                SleeperModalChrome.drawModalFrame(
                        g, this.font, tl.panel(), tl.closeBtn(), this.title, false, mouseX, mouseY);

                drawArtDecoTicketArchGrille(g, tl.archGrille(), tl.compact());
                SleeperModalChrome.drawRecessedTray(g, tl.counterWell());
                drawBoardingPassCard(g, tl, lowMotion, punchT, denyAlertT);

                if (this.buyButton != null) {
                    this.buyButton.setVisualFeedback(isAffordable(), punchT, denyAlertT);
                    this.buyButton.render(g, mouseX, mouseY, partialTick);
                }

                String customStatus = null;
                if (denyAlertT > 0.01f) {
                    customStatus = TrainHudChrome.cleanPlainText(Component.translatable(
                            this.currency == ShopEntry.Currency.MINIGAME_TOKEN
                                    ? "noellesroles.not_enough_minigame_token"
                                    : "message.starrailexpress.ticket_office.no_money"));
                } else if (punchT >= 0.0f) {
                    customStatus = TrainHudChrome.cleanPlainText(Component.translatable(
                            "screen.starrailexpress.ticket_office.punching_status"));
                }
                SleeperModalChrome.drawFooterPreviewBar(
                        g, this.font, tl.footer(), null, customStatus,
                        Component.translatable("screen.starrailexpress.ticket_office.footer_hint"));
            } finally {
                if (Math.abs(shakeDx) > 0.05f) {
                    g.flush();
                    g.pose().popPose();
                }
            }
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }

    private void renderTopRightWalletPlaque(GuiGraphics g, float partialTick) {
        LocalPlayer player = this.minecraft != null ? this.minecraft.player : null;
        int coinBalance;
        if (auditBalanceOverride != null && this.currency == ShopEntry.Currency.MONEY) {
            coinBalance = Math.max(0, auditBalanceOverride);
        } else if (player != null) {
            coinBalance = Math.max(0, SREPlayerShopComponent.KEY.get(player).balance);
        } else {
            coinBalance = 0;
        }
        String tokenHeader = null;
        if (this.currency == ShopEntry.Currency.MINIGAME_TOKEN) {
            int tokens = auditBalanceOverride != null
                    ? Math.max(0, auditBalanceOverride)
                    : (player != null ? SREPlayerMinigameTaskComponent.KEY.get(player).getTokens() : 0);
            if (tokens <= 0 || auditBalanceOverride != null) {
                tokenHeader = Component.translatable("hud.sre.game_token", tokens).getString();
            }
        }
        TrainHudChrome.renderInventoryTopRightPlaque(
                this.font, player, g, tokenHeader, TrainHudChrome.SHARED_COIN_BALANCE, true, coinBalance, partialTick);
    }

    /**
     * Procedural Art Deco Brass Ticket-Office Arch Grille (delicate vertical brass bars,
     * stepped/arched transom crown, central concentric speaking medallion, and brass counter sill).
     */
    private void drawArtDecoTicketArchGrille(GuiGraphics g, Rect grille, boolean compact) {
        float gx = grille.x();
        float gy = grille.y();
        float gw = grille.w();
        float gh = grille.h();
        float cx = gx + gw * 0.5f;
        float sillY = gy + gh - 2.2f;

        VectorBatch geo = VectorBatch.begin(g);
        // Deep obsidian-velvet station office transom niche
        geo.fillChamferGradientOctagon(gx, gy, gw, gh, 3.0f, 0xF0050812, 0xF60A1224);
        // Warm 2700K interior ticket-clerk lamp glow behind the brass bars
        float lampRx = gw * 0.38f;
        geo.fillChamferGradientOctagon(cx - lampRx, gy + 1.5f, lampRx * 2.0f, gh - 3.0f, 4.0f,
                0x48E8B862, 0x0ED0A658);

        // Stepped Art Deco horizontal transom crossbars
        float transomY1 = gy + (compact ? 4.2f : 5.6f);
        float transomY2 = gy + (compact ? 7.4f : 10.2f);
        geo.rect(gx + 6.0f, transomY1, gx + gw - 6.0f, transomY1 + 0.75f, 0x7A8A6A35);
        geo.rect(gx + 14.0f, transomY2, gx + gw - 14.0f, transomY2 + 0.75f, 0x98D0A658);

        // Delicate vertical antique-brass grille bars rising along a graceful arch profile toward center
        float barPitch = compact ? 8.5f : 9.0f;
        int halfBars = Math.max(4, (int) ((gw * 0.5f - 10.0f) / barPitch));
        float medRadius = compact ? 5.2f : 7.0f;
        float medCy = gy + gh * 0.52f;

        for (int i = -halfBars; i <= halfBars; i++) {
            if (i == 0) {
                continue; // Center occupied by speaking aperture medallion
            }
            float bx = cx + i * barPitch;
            float norm = Math.abs(i) / (float) halfBars;
            float archDrop = norm * norm * (compact ? 4.2f : 6.5f);
            float barTop = gy + 2.2f + archDrop;
            int barCol = (Math.abs(i) & 1) == 0 ? 0xCCD0A658 : 0x9E8A6A35;

            if (Math.abs(bx - cx) < medRadius + 1.5f) {
                // Split vertical bar cleanly above and below speaking medallion
                if (medCy - medRadius - 0.8f > barTop) {
                    geo.rect(bx - 0.45f, barTop, bx + 0.45f, medCy - medRadius - 0.8f, barCol);
                }
                if (sillY > medCy + medRadius + 0.8f) {
                    geo.rect(bx - 0.45f, medCy + medRadius + 0.8f, bx + 0.45f, sillY, barCol);
                }
            } else {
                geo.rect(bx - 0.45f, barTop, bx + 0.45f, sillY, barCol);
                geo.diamond(bx, barTop + 0.6f, 0.95f, 0.95f, NocturnalUiMotion.BRASS_HI);
            }
        }

        // Stepped Art Deco corner arch shoulders
        float shoulderW = compact ? 22.0f : 30.0f;
        geo.line(gx + 4.0f, gy + 6.5f, gx + 4.0f + shoulderW, gy + 2.2f, 0.95f, NocturnalUiMotion.BRASS);
        geo.line(gx + gw - 4.0f, gy + 6.5f, gx + gw - 4.0f - shoulderW, gy + 2.2f, 0.95f, NocturnalUiMotion.BRASS);

        // Central circular brass speaking-aperture medallion (guichet)
        geo.disc(cx, medCy, medRadius, 12, 0xEE080D1B);
        geo.ring(cx, medCy, medRadius - 1.1f, medRadius, 12, NocturnalUiMotion.BRASS_HI);
        geo.ring(cx, medCy, Math.max(1.2f, medRadius * 0.48f - 0.65f), medRadius * 0.48f, 10, 0xB8D0A658);
        geo.diamond(cx, medCy, 1.5f, 1.5f, NocturnalUiMotion.BRASS_HI);

        // Solid polished antique-brass counter sill along bottom of grille
        geo.rectH(gx + 2.0f, sillY - 0.3f, gx + gw - 2.0f, sillY + 0.85f,
                NocturnalUiMotion.BRASS_DIM, NocturnalUiMotion.BRASS_HI);
        geo.rect(gx + 2.0f, sillY + 0.85f, gx + gw - 2.0f, gy + gh - 0.8f, NocturnalUiMotion.BRASS_SHADOW);
        geo.strokeChamferOctagonRing(gx, gy, gw, gh, 3.0f, 0.90f,
                NocturnalUiMotion.BRASS_HI, NocturnalUiMotion.BRASS, NocturnalUiMotion.BRASS_SHADOW);
        geo.end();
    }

    /**
     * Level +1 Dual-Notched Embossed Boarding Pass Showcase Card inside the Level -1 Counter Well.
     */
    private void drawBoardingPassCard(
            GuiGraphics g,
            TicketWindowLayout tl,
            boolean lowMotion,
            float punchT,
            float denyAlertT
    ) {
        Rect card = tl.boardingPass();
        boolean affordable = isAffordable();
        float hoverT = Mth.clamp(cardHoverSpring.pos(), 0.0f, 1.0f);
        float punchPulse = punchT >= 0.0f ? Mth.sin(punchT * Mth.PI) : 0.0f;

        float liftPx = lowMotion ? 0.0f : (hoverT * 1.0f - punchPulse * 1.3f);
        float x = card.x();
        float y = card.y() - liftPx;
        float w = card.w();
        float h = card.h();
        float c = 3.5f;
        float notchR = tl.sideNotchRadius();
        float spineNotchHalfGap = tl.spineNotchHalfGap();
        float seamX = tl.stubSeamX();
        float stubW = (x + w) - seamX;
        float midCy = y + h * 0.5f;

        int accentWax = this.currency == ShopEntry.Currency.MINIGAME_TOKEN
                ? NocturnalUiMotion.liftColorHsl(0xFF47B384, 0.56f, 0.66f, 0.86f)
                : NocturnalUiMotion.BRASS;

        int baseTop = TrainHudChrome.lerpColor(0xF41B2B4F, accentWax | 0xFF000000, 0.10f);
        int baseBot = TrainHudChrome.lerpColor(0xF8101A32, accentWax | 0xFF000000, 0.06f);
        int hovTop = TrainHudChrome.lerpColor(0xF6253A68, accentWax | 0xFF000000, 0.16f);
        int hovBot = TrainHudChrome.lerpColor(0xFA162445, accentWax | 0xFF000000, 0.10f);
        int topBg = TrainHudChrome.lerpColor(baseTop, hovTop, hoverT);
        int botBg = TrainHudChrome.lerpColor(baseBot, hovBot, hoverT);
        if (punchPulse > 0.01f) {
            // 2700K warm tungsten/brass punch flash
            topBg = TrainHudChrome.lerpColor(topBg, 0xFFFFDF9A, 0.34f * punchPulse);
            botBg = TrainHudChrome.lerpColor(botBg, 0xFFD8AC5E, 0.22f * punchPulse);
        }

        int bdrTop = TrainHudChrome.lerpColor(0xFFD0A658, NocturnalUiMotion.BRASS_HI, hoverT);
        int bdrMid = TrainHudChrome.lerpColor(0xFFB48C44, NocturnalUiMotion.BRASS, hoverT);
        int bdrBot = TrainHudChrome.lerpColor(0xFF5A4525, NocturnalUiMotion.BRASS_DIM, hoverT);
        if (denyAlertT > 0.01f) {
            int coral = TrainHudChrome.STATE_DANGER;
            bdrTop = TrainHudChrome.lerpColor(bdrTop, 0xFFFF9E94, denyAlertT);
            bdrMid = TrainHudChrome.lerpColor(bdrMid, coral, denyAlertT);
            bdrBot = TrainHudChrome.lerpColor(bdrBot, 0xFF8C2A2A, denyAlertT);
        }

        float bdrT = 0.95f + 0.18f * hoverT;
        float cutoutR = notchR + 0.12f;
        float stubInsetC = NocturnalUiMotion.innerChamfer(c, bdrT);

        VectorBatch geo = VectorBatch.begin(g);
        // Drop shadow matching dual-notched silhouette
        geo.fillTicketGradientDualNotch(
                x - 1.0f, y + 1.5f, w + 2.0f, h + 1.3f,
                NocturnalUiMotion.outerChamfer(c, 1.0f), notchR + 1.15f, 0x3C000000, 0x18000000);

        // 1) True dual-notched embossed boarding pass body (leaves both semicircular punch notches 100% open!)
        geo.fillTicketGradientDualNotch(x, y, w, h, c, cutoutR, topBg, botBg);

        // 2) Right validation stub recessed tone carved cleanly around right punch notch
        geo.fillRightStubWithNotch(
                seamX, y + bdrT, stubW - bdrT, h - bdrT * 2.0f,
                stubInsetC, x + w, midCy, cutoutR, 0x2A04070E);

        // 3) Left sealing-wax / brushed-brass spine split cleanly around left semicircular punch notch
        int spineTop = denyAlertT > 0.05f
                ? TrainHudChrome.lerpColor(accentWax, TrainHudChrome.STATE_DANGER, denyAlertT)
                : accentWax;
        int spineBot = TrainHudChrome.lerpColor(spineTop, 0xFF0A0D18, 0.35f);
        geo.leftSpineSplitAroundNotch(
                x + bdrT, y + bdrT, 3.6f, h - bdrT * 2.0f,
                stubInsetC, midCy, spineNotchHalfGap, spineTop, spineBot);
        float capTopY = midCy - spineNotchHalfGap;
        float capBotY = midCy + spineNotchHalfGap;
        if (capTopY > y + bdrT + 2.0f && capBotY < y + h - bdrT - 2.0f) {
            geo.rect(x + bdrT, capTopY, x + bdrT + 3.6f, capTopY + 0.65f, bdrMid);
            geo.rect(x + bdrT, capBotY - 0.65f, x + bdrT + 3.6f, capBotY, bdrMid);
        }

        // 4) Diagonal gilt sheen sweep on hover or 200ms 2700K punch glint
        float sheenDriver = punchT >= 0.0f ? punchT : (hoverT * 0.90f);
        float sheenStrength = punchT >= 0.0f ? (0.85f * punchPulse) : (0.35f * hoverT);
        if (!lowMotion && sheenStrength > 0.02f) {
            float sweepLeft = x + Math.max(7.0f, notchR + 2.4f);
            float sweepRight = seamX - 4.0f;
            float bandCenter = sweepLeft + (sweepRight - sweepLeft) * Mth.clamp(sheenDriver, 0.0f, 1.0f);
            float bw = punchT >= 0.0f ? 26.0f : 18.0f;
            float skew = 10.0f;
            float x0Top = Mth.clamp(bandCenter - bw * 0.5f + skew, sweepLeft, sweepRight);
            float x1Top = Mth.clamp(bandCenter + bw * 0.5f + skew, sweepLeft, sweepRight);
            float x0Bot = Mth.clamp(bandCenter - bw * 0.5f - skew, sweepLeft, sweepRight);
            float x1Bot = Mth.clamp(bandCenter + bw * 0.5f - skew, sweepLeft, sweepRight);
            int sheenCol = TrainHudChrome.withFixedAlpha(0xFFFFE4A3, Math.round(78.0f * sheenStrength));
            if (x1Top > x0Top && x1Bot > x0Bot) {
                geo.quad(x0Top, y + 1.4f, sheenCol, x1Top, y + 1.4f, sheenCol,
                        x1Bot, y + h - 1.4f, sheenCol, x0Bot, y + h - 1.4f, sheenCol);
            }
        }

        // 5) Vertical perforated tear seam + diamond brass pins
        int perfCol = TrainHudChrome.lerpColor(0x6CA88344, 0xB8F4D894, Math.max(hoverT, punchPulse));
        geo.diamond(seamX, y + bdrT + 0.8f, 1.5f, 1.5f, bdrTop);
        geo.diamond(seamX, y + h - bdrT - 0.8f, 1.5f, 1.5f, bdrBot);
        for (float py = y + 4.5f; py < y + h - 4.5f; py += 3.5f) {
            geo.rect(seamX - 0.45f, py, seamX + 0.45f, Math.min(y + h - 4.0f, py + 1.75f), perfCol);
        }

        // 6) Dual semicircular conductor punch brass rings + watertight dual-notch outline
        geo.halfRingRight(x, midCy, notchR - 0.30f, notchR + 0.55f, 8, bdrMid);
        geo.halfRingLeft(x + w, midCy, notchR - 0.30f, notchR + 0.55f, 8, bdrMid);
        if (punchPulse > 0.02f) {
            // 2700K conductor hole-punch glint ring around right validation notch!
            float glintR = notchR + 0.6f + 3.6f * punchT;
            int glintCol = TrainHudChrome.withFixedAlpha(0xFFFFDF94, Math.round(210.0f * punchPulse));
            geo.halfRingLeft(x + w, midCy, Math.max(0.5f, glintR - 1.1f), glintR, 8, glintCol);
        }
        geo.ticketOutlineDualNotch(x, y, w, h, c, notchR + 0.32f, bdrT, bdrTop, bdrMid, bdrBot);

        // 7) Left Decorative Winged-Wheel Brass Railway Emblem (top-left of main body)
        float emblemCx = x + (tl.compact() ? 19.0f : 22.0f);
        float emblemCy = y + (tl.compact() ? 13.0f : 15.5f);
        drawWingedWheelBrassEmblem(geo, emblemCx, emblemCy, tl.compact() ? 4.4f : 5.2f);

        // Subtle horizontal brass rule separating top serial header from main ticket title
        float ruleY = y + (tl.compact() ? 22.5f : 26.5f);
        geo.rectH(x + 10.0f, ruleY, seamX - 8.0f, ruleY + 0.65f, 0x66D0A658, 0x18D0A658);

        // 8) Remaining Boarding Uses Badge Pill (bottom-left of main body)
        Component useComp = this.uses < 0
                ? Component.translatable("tooltip.starrailexpress.admission_ticket.infinite")
                : Component.translatable("tooltip.starrailexpress.admission_ticket.uses", this.uses);
        String useStr = TrainHudChrome.cleanPlainText(useComp);
        int maxMainW = Math.max(60, Math.round(seamX - (x + 12.0f) - 6.0f));
        String fitUseStr = SleeperModalChrome.truncatePlain(this.font, useStr, maxMainW - 14);
        int usePillW = Math.min(maxMainW, 13 + this.font.width(fitUseStr) + 7);
        int usePillH = tl.compact() ? 13 : 15;
        float usePillX = x + 11.0f;
        float usePillY = y + h - usePillH - (tl.compact() ? 5.5f : 7.0f);
        geo.fillChamferOctagon(usePillX, usePillY, usePillW, usePillH, 2.2f, 0x44070D1B);
        geo.strokeChamferOctagonRing(usePillX, usePillY, usePillW, usePillH, 2.2f, 0.75f,
                0x888A6A35, 0x888A6A35, 0x6647371F);

        // 9) Right Validation Stub: Affordability Wax Seal Pill & Micro Railway Barcode Ticks
        float barcodeX = x + w - (tl.compact() ? 6.0f : 7.0f);
        int barRow = 0;
        for (float by = y + 6.0f; by < y + h - 6.5f; by += 2.8f, barRow++) {
            if (Math.abs(by - midCy) <= notchR + 1.8f) {
                continue;
            }
            float tickW = ((barRow & 1) == 0) ? 2.5f : 1.5f;
            geo.rect(barcodeX - tickW, by, barcodeX, by + 1.15f, 0x50D0A658);
        }

        int sealColor = (affordable && denyAlertT <= 0.01f)
                ? TrainHudChrome.STATE_SAFE
                : TrainHudChrome.STATE_DANGER;
        String sealLabel = TrainHudChrome.cleanPlainText(Component.translatable(
                (affordable && denyAlertT <= 0.01f)
                        ? "screen.starrailexpress.ticket_office.seal_valid"
                        : "screen.starrailexpress.ticket_office.seal_insufficient"));
        int stubInnerW = Math.max(36, Math.round(stubW - (tl.compact() ? 13.0f : 15.0f)));
        String fitSeal = SleeperModalChrome.truncatePlain(this.font, sealLabel, stubInnerW - 8);
        int sealW = Math.min(stubInnerW, Math.max(tl.compact() ? 36 : 42, this.font.width(fitSeal) + 10));
        int sealH = tl.compact() ? 13 : 15;
        float stubCenterX = seamX + (stubW - (tl.compact() ? 6.5f : 7.5f)) * 0.5f;
        float sealScale = punchPulse > 0.01f ? (1.0f - 0.06f * punchPulse) : 1.0f;
        float drawSealW = sealW * sealScale;
        float drawSealH = sealH * sealScale;
        float sealX = stubCenterX - drawSealW * 0.5f;
        float sealY = y + h - drawSealH - (tl.compact() ? 6.0f : 8.5f);

        int sealFill = TrainHudChrome.withFixedAlpha(sealColor, punchPulse > 0.01f ? 0x62 : 0x34);
        int sealRim = punchPulse > 0.01f
                ? NocturnalUiMotion.BRASS_HI
                : TrainHudChrome.withFixedAlpha(sealColor, 0xCC);
        geo.fillChamferOctagon(sealX, sealY, drawSealW, drawSealH, 2.2f, sealFill);
        geo.strokeChamferOctagonRing(sealX, sealY, drawSealW, drawSealH, 2.2f, 0.82f, sealRim, sealRim, sealRim);
        geo.end();

        // ==================== 1.0f Integer-Pixel Typography Pass ====================
        int topRowY = Math.round(y) + (tl.compact() ? 9 : 11);
        int serialX = Math.round(emblemCx + (tl.compact() ? 16.0f : 19.0f));
        int nextX = NocturnalUiMotion.drawMonospaceString(
                g, this.font, this.serialCode, serialX, topRowY, SleeperModalChrome.BRASS_HI, false);

        String classTag = TrainHudChrome.cleanPlainText(
                Component.translatable("screen.starrailexpress.ticket_office.class_tag"));
        int availTagW = Math.round(seamX - 8.0f) - (nextX + 8);
        if (availTagW >= this.font.width(classTag)) {
            NocturnalUiMotion.drawSafeString(
                    g, this.font, classTag,
                    Math.round(seamX - 8.0f) - this.font.width(classTag),
                    topRowY, SleeperModalChrome.TEXT_MUTED, false);
        }

        // Crisp 1.0f Ticket Title
        String rawTicketName = this.data.getString("TicketName");
        String ticketTitle = (rawTicketName == null || rawTicketName.isBlank())
                ? TrainHudChrome.cleanPlainText(Component.translatable("item.starrailexpress.admission_ticket"))
                : TrainHudChrome.cleanPlainText(Component.literal(rawTicketName));
        String fitTitle = SleeperModalChrome.truncatePlain(this.font, ticketTitle, maxMainW);
        int titleY = Math.round(y) + (tl.compact() ? 27 : 33);
        NocturnalUiMotion.drawSafeString(
                g, this.font, fitTitle, Math.round(x) + 11, titleY, SleeperModalChrome.TEXT_CHAMPAGNE, true);

        // Uses pill text + micro diamond
        int useMidY = Math.round(usePillY + usePillH * 0.5f);
        TrainHudChrome.drawMicroDiamond(g, Math.round(usePillX) + 6, useMidY,
                NocturnalUiMotion.modulateArgb(accentWax));
        NocturnalUiMotion.drawSafeString(
                g, this.font, fitUseStr,
                Math.round(usePillX) + 12,
                Math.round(usePillY) + (usePillH - 8) / 2,
                SleeperModalChrome.TEXT_SECONDARY, false);

        // Right Stub: Price header label + Monospace 1.0f price + currency glyph + Seal text
        String priceHeader = TrainHudChrome.cleanPlainText(
                Component.translatable("screen.starrailexpress.ticket_office.price"));
        int priceHeaderY = Math.round(y) + (tl.compact() ? 9 : 12);
        NocturnalUiMotion.drawSafeString(
                g, this.font, priceHeader,
                Math.round(stubCenterX - this.font.width(priceHeader) * 0.5f),
                priceHeaderY, SleeperModalChrome.TEXT_MUTED, false);

        String priceDigits = String.valueOf(this.price);
        String glyph = this.currency == ShopEntry.Currency.MINIGAME_TOKEN ? "\uE782" : "\uE781";
        int digitsW = NocturnalUiMotion.monospaceWidth(this.font, priceDigits);
        int glyphW = this.font.width(glyph);
        int totalPriceW = digitsW + 2 + glyphW;
        int priceX = Math.round(stubCenterX - totalPriceW * 0.5f);
        int priceY = Math.round(y) + (tl.compact() ? 24 : 30);
        int priceCol = (affordable && denyAlertT <= 0.01f)
                ? SleeperModalChrome.BRASS_HI
                : TrainHudChrome.STATE_DANGER_TEXT;
        int afterDigitsX = NocturnalUiMotion.drawMonospaceString(
                g, this.font, priceDigits, priceX, priceY, priceCol, true);
        NocturnalUiMotion.drawSafeString(g, this.font, glyph, afterDigitsX + 2, priceY,
                this.currency == ShopEntry.Currency.MINIGAME_TOKEN ? 0xFF63C795 : 0xFFFFFFFF, true);

        // Affordability status seal text
        int sealTextCol = (affordable && denyAlertT <= 0.01f)
                ? TrainHudChrome.STATE_SAFE
                : TrainHudChrome.STATE_DANGER_TEXT;
        NocturnalUiMotion.drawSafeString(
                g, this.font, fitSeal,
                Math.round(stubCenterX - this.font.width(fitSeal) * 0.5f),
                Math.round(sealY + (drawSealH - 8.0f) * 0.5f),
                sealTextCol, false);
    }

    /**
     * Procedural Winged-Wheel Brass Ticket Emblem (concentric brass railway wheel + stepped Art Deco wings).
     */
    private static void drawWingedWheelBrassEmblem(VectorBatch geo, float cx, float cy, float r) {
        // Left & right stepped Art Deco wings
        for (int side = -1; side <= 1; side += 2) {
            float w0 = cx + side * (r + 0.6f);
            geo.rect(Math.min(w0, w0 + side * (r * 1.45f)), cy - 1.7f,
                    Math.max(w0, w0 + side * (r * 1.45f)), cy - 0.85f, NocturnalUiMotion.BRASS_HI);
            geo.rect(Math.min(w0, w0 + side * (r * 1.15f)), cy - 0.25f,
                    Math.max(w0, w0 + side * (r * 1.15f)), cy + 0.55f, NocturnalUiMotion.BRASS);
            geo.rect(Math.min(w0, w0 + side * (r * 0.80f)), cy + 1.1f,
                    Math.max(w0, w0 + side * (r * 0.80f)), cy + 1.85f, NocturnalUiMotion.BRASS_DIM);
        }
        // Brass railway wheel rim, spokes & hub diamond
        geo.disc(cx, cy, r, 10, 0xCC070C18);
        geo.ring(cx, cy, r - 0.95f, r, 10, NocturnalUiMotion.BRASS_HI);
        geo.line(cx - r + 0.8f, cy, cx + r - 0.8f, cy, 0.65f, 0x99D0A658);
        geo.line(cx, cy - r + 0.8f, cx, cy + r - 0.8f, 0.65f, 0x99D0A658);
        geo.diamond(cx, cy, 1.6f, 1.6f, NocturnalUiMotion.BRASS_HI);
    }

    // ==================== 5. 输入事件路由 ====================

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (modalTransition.isClosing()) {
            return true;
        }
        if (button == 0 && layout != null) {
            if (layout.closeBtn().contains(mouseX, mouseY)) {
                playUiSound(1.0f);
                requestClose();
                return true;
            }
            if (this.buyButton != null && this.buyButton.mouseClicked(mouseX, mouseY, button)) {
                return true;
            }
            if (layout.boardingPass().contains(mouseX, mouseY)) {
                attemptPurchase();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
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
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER || keyCode == GLFW.GLFW_KEY_SPACE) {
            attemptPurchase();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // ==================== 6. 售票检票按钮（支持可购买拉丝黄铜态与余额不足绯红警示态） ====================

    private final class TicketPurchaseButton extends net.minecraft.client.gui.components.AbstractButton {
        private boolean affordableState = true;
        private float punchProgress = -1.0f;
        private float denyAlert = 0.0f;

        private TicketPurchaseButton(int x, int y, int width, int height) {
            super(x, y, width, height, Component.translatable("screen.starrailexpress.ticket_office.punch_buy"));
        }

        private void setVisualFeedback(boolean affordable, float punchT, float denyAlertT) {
            this.affordableState = affordable;
            this.punchProgress = punchT;
            this.denyAlert = denyAlertT;
        }

        @Override
        public void onPress() {
            attemptPurchase();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            boolean hov = this.isHoveredOrFocused();
            float punchPulse = punchProgress >= 0.0f ? Mth.sin(punchProgress * Mth.PI) : 0.0f;

            int top;
            int bot;
            int bdrTop;
            int bdrMid;
            int bdrBot;
            int txt;

            if (!affordableState || denyAlert > 0.05f) {
                top = hov ? 0xEE3C1720 : 0xE62B1018;
                bot = hov ? 0xF4260D13 : 0xEC1B090E;
                bdrTop = hov ? 0xFFFF9E94 : TrainHudChrome.STATE_DANGER;
                bdrMid = TrainHudChrome.STATE_DANGER;
                bdrBot = 0xFF6B2026;
                txt = hov ? SleeperModalChrome.TEXT_CHAMPAGNE : 0xFFFFC4BE;
            } else {
                top = hov ? 0xF22D4475 : 0xEA1F3157;
                bot = hov ? 0xF61B2B4E : 0xF0131F3A;
                if (punchPulse > 0.01f) {
                    top = TrainHudChrome.lerpColor(top, 0xFFFFDF94, 0.35f * punchPulse);
                }
                bdrTop = SleeperModalChrome.BRASS_HI;
                bdrMid = hov ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.BRASS;
                bdrBot = hov ? SleeperModalChrome.BRASS_DIM : SleeperModalChrome.BRASS_DARK;
                txt = hov ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_CHAMPAGNE;
            }

            float c = 3.0f;
            float bdrT = hov ? 1.05f : 0.90f;
            VectorBatch geo = VectorBatch.begin(g);
            geo.fillChamferGradientOctagon(getX(), getY(), getWidth(), getHeight(), c, top, bot);
            float ic = NocturnalUiMotion.innerChamfer(c, bdrT);
            geo.rect(getX() + bdrT + ic, getY() + bdrT,
                    getX() + getWidth() - bdrT - ic, getY() + bdrT + 0.75f,
                    hov ? 0x42F4D894 : 0x22F4D894);
            geo.strokeChamferOctagonRing(getX(), getY(), getWidth(), getHeight(), c, bdrT, bdrTop, bdrMid, bdrBot);
            if (getWidth() >= 56 && getHeight() >= 16) {
                float inset = 2.0f;
                geo.strokeChamferOctagonRing(
                        getX() + inset, getY() + inset, getWidth() - inset * 2.0f, getHeight() - inset * 2.0f,
                        NocturnalUiMotion.innerChamfer(c, inset), 0.55f,
                        SleeperModalChrome.BRASS_INNER, SleeperModalChrome.BRASS_INNER, 0x3847371F);
            }
            geo.diamond(getX() + 7.5f, getY() + getHeight() * 0.5f, 1.8f, 1.8f, bdrTop);
            geo.diamond(getX() + getWidth() - 7.5f, getY() + getHeight() * 0.5f, 1.8f, 1.8f, bdrTop);
            geo.end();

            Component labelComp = punchProgress >= 0.0f
                    ? Component.translatable("screen.starrailexpress.ticket_office.punching_btn")
                    : getMessage();
            String label = SleeperModalChrome.truncatePlain(
                    font, TrainHudChrome.cleanPlainText(labelComp), Math.max(24, getWidth() - 22));
            NocturnalUiMotion.drawSafeString(
                    g, font, label,
                    getX() + (getWidth() - font.width(label)) / 2,
                    getY() + (getHeight() - 8) / 2,
                    txt, true);
        }

        @Override
        protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput output) {
            this.defaultButtonNarrationText(output);
        }
    }
}
