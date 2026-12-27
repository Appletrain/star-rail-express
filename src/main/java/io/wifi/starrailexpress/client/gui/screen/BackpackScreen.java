// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.backpack.BackpackState;
import io.wifi.starrailexpress.client.data.ClientPlayerDataCache;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.Spring1D;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import io.wifi.utils.client.betterrender.OptimizedTextRenderer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 「星夜列车 · 乘员阵营特权票夹 (Crew Faction Privilege Ticket Wallet)」
 *
 * <p>零图集像素增长，100% 即时 {@code POSITION_COLOR} 程序化打孔车票存根、HSL 保色相火漆印章、
 * 28ms 阶梯入场弹簧、斜向烫金掠光及 160ms 乘务检票打孔回弹动效。</p>
 */
@Environment(EnvType.CLIENT)
public class BackpackScreen extends Screen {

    public static final FactionCardType[] DISPLAY_ORDER = {
            FactionCardType.KILLER,
            FactionCardType.CIVILIAN,
            FactionCardType.NEUTRAL,
            FactionCardType.NEUTRAL_FOR_KILLER
    };

    /** Base sealing-wax faction inks (passed through {@link NocturnalUiMotion#liftColorHsl}). */
    public static final int WAX_KILLER = 0xFFD45560;
    public static final int WAX_CIVILIAN = 0xFF47B384;
    public static final int WAX_NEUTRAL = 0xFFE0A445;
    public static final int WAX_NEUTRAL_FOR_KILLER = 0xFFB47EE0;

    public static final float TICKET_MAIN_RATIO = 0.76f;
    public static final float HOVER_SPRING_OMEGA = 26.0f;
    public static final float HOVER_SPRING_ZETA = 0.86f;
    public static final float PUNCH_DURATION_SEC = 0.160f;

    private static volatile @Nullable Map<FactionCardType, Integer> auditTicketCountsOverride = null;

    private final @Nullable LocalPlayer player;
    private BackpackState backpack;
    private final @Nullable Screen parent;

    private final ModalTransition modalTransition = new ModalTransition();
    private final Spring1D[] hoverSprings = {
            new Spring1D(0.0f), new Spring1D(0.0f), new Spring1D(0.0f), new Spring1D(0.0f)
    };
    private boolean transitionInitialized = false;
    private long lastFrameMs = -1L;

    private @Nullable WalletLayout layout;
    private int focusedIndex = -1;
    private int auditHoverIndex = -1;
    private float auditHoverValue = 0.0f;

    private int punchingCardIndex = -1;
    private float punchElapsedSec = 0.0f;
    private @Nullable FactionCardType pendingActivationType = null;
    private boolean activationDispatched = false;

    private static java.util.function.Function<Screen, Screen> factory = BackpackScreen::new;
    public static void installFactory(java.util.function.Function<Screen, Screen> value) {
        factory = java.util.Objects.requireNonNull(value);
    }
    public static Screen open(Screen parent) { return factory.apply(parent); }

    public BackpackScreen() {
        this(null);
    }

    public BackpackScreen(@Nullable Screen parent) {
        super(Component.translatable("screen.starrailexpress.backpack.wallet_title"));
        Minecraft mc = null;
        try {
            mc = Minecraft.getInstance();
        } catch (Throwable ignored) {
        }
        this.player = mc != null ? mc.player : null;
        this.backpack = resolveBackpackState(this.player);
        this.parent = parent;
    }

    private static BackpackState resolveBackpackState(@Nullable LocalPlayer localPlayer) {
        if (localPlayer == null) {
            return BackpackState.createDefault();
        }
        return ClientPlayerDataCache.backpack(localPlayer.getUUID());
    }

    // ==================== 1. 审计与测试桥接钩子 ====================

    public ModalTransition modalTransition() {
        return modalTransition;
    }

    public void seekModalTransitionForAudit(float normalizedPhase, boolean exiting) {
        SleeperModalChrome.registerActiveTransition(modalTransition);
        modalTransition.seekForAudit(normalizedPhase, exiting);
    }

    public void setAuditHoverPreview(int cardIndex, float hoverProgress) {
        this.auditHoverIndex = cardIndex;
        this.auditHoverValue = Mth.clamp(hoverProgress, 0.0f, 1.0f);
        if (cardIndex >= 0 && cardIndex < hoverSprings.length) {
            hoverSprings[cardIndex].snap(this.auditHoverValue);
        }
    }

    public static void setAuditTicketCounts(@Nullable Map<FactionCardType, Integer> countsOverride) {
        if (countsOverride == null) {
            auditTicketCountsOverride = null;
            return;
        }
        EnumMap<FactionCardType, Integer> copy = new EnumMap<>(FactionCardType.class);
        copy.putAll(countsOverride);
        auditTicketCountsOverride = Collections.unmodifiableMap(copy);
    }

    public static void clearAuditTicketCounts() {
        auditTicketCountsOverride = null;
    }

    public static int factionWaxColor(FactionCardType type) {
        int raw = switch (type) {
            case KILLER -> WAX_KILLER;
            case CIVILIAN -> WAX_CIVILIAN;
            case NEUTRAL -> WAX_NEUTRAL;
            case NEUTRAL_FOR_KILLER -> WAX_NEUTRAL_FOR_KILLER;
            default -> SleeperModalChrome.BRASS;
        };
        return NocturnalUiMotion.liftColorHsl(raw, 0.56f, 0.68f, 0.88f);
    }

    // ==================== 2. 纯函数双分辨率票夹几何求解器 ====================

    public record WalletLayout(
            Rect panel,
            Rect header,
            Rect closeBtn,
            Rect summaryRibbon,
            Rect tray,
            List<Rect> ticketCards,
            Rect footer,
            int stubSplitOffset,
            boolean compact
    ) {
        public int stubSeamX(Rect card) {
            return card.x() + stubSplitOffset;
        }

        public float sideNotchRadius() {
            return compact ? 2.9f : 3.4f;
        }

        public float spineNotchHalfGap() {
            return sideNotchRadius() + 0.90f;
        }
    }

    /**
     * Computes zero-clipping responsive wallet bounds across {@code 960x540}, {@code 640x360},
     * {@code 480x270}, and {@code 427x240}, guaranteeing {@code panel.bottom() <= screenH - 28}
     * ({@code >= 6px} breathing room above the 22px bottom brass hotbar).
     */
    public static WalletLayout solveWalletLayout(int screenW, int screenH) {
        boolean compact = screenH <= 295 || screenW < 520;
        boolean ultraCompact = screenH < 252;

        int panelW = Math.min(Math.max(236, screenW - 20), compact ? 316 : 352);
        int padX = compact ? 11 : 13;
        int trayInsetX = compact ? 5 : 6;

        int headerH = SleeperModalChrome.HEADER_HEIGHT; // 26px
        int gapAfterHeader = ultraCompact ? 2 : (compact ? 3 : 5);
        int summaryH = ultraCompact ? 14 : (compact ? 15 : 18);
        int gapAfterSummary = ultraCompact ? 2 : (compact ? 3 : 5);
        int trayPadV = ultraCompact ? 3 : (compact ? 4 : 6);
        int cardH = ultraCompact ? 27 : (compact ? 31 : 38);
        int cardGap = ultraCompact ? 3 : (compact ? 4 : 5);
        int cardCount = DISPLAY_ORDER.length; // 4 tickets
        int trayH = trayPadV * 2 + cardCount * cardH + (cardCount - 1) * cardGap;
        int gapAfterTray = ultraCompact ? 2 : (compact ? 3 : 5);
        int footerH = ultraCompact ? 13 : (compact ? 14 : 16);
        int bottomPad = ultraCompact ? 3 : (compact ? 4 : 6);

        int panelH = headerH + gapAfterHeader
                + summaryH + gapAfterSummary
                + trayH + gapAfterTray
                + footerH + bottomPad;

        int safeTop = ultraCompact ? 8 : (compact ? 12 : 18);
        int maxBottom = Math.max(safeTop + 140, screenH - 28);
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

        int yCursor = panelY + headerH + gapAfterHeader;
        int innerBarW = panelW - padX * 2;
        Rect summaryRibbon = new Rect(panelX + padX, yCursor, innerBarW, summaryH);
        yCursor += summaryH + gapAfterSummary;

        Rect tray = new Rect(panelX + padX, yCursor, innerBarW, trayH);
        int cardX = tray.x() + trayInsetX;
        int cardW = tray.w() - trayInsetX * 2;
        int stubSplitOffset = Math.round(cardW * TICKET_MAIN_RATIO);

        List<Rect> cards = new ArrayList<>(cardCount);
        int cardY = tray.y() + trayPadV;
        for (int i = 0; i < cardCount; i++) {
            cards.add(new Rect(cardX, cardY, cardW, cardH));
            cardY += cardH + cardGap;
        }

        yCursor += trayH + gapAfterTray;
        Rect footer = new Rect(panelX + padX, yCursor, innerBarW, footerH);

        return new WalletLayout(
                panel, header, closeBtn, summaryRibbon, tray,
                Collections.unmodifiableList(cards), footer, stubSplitOffset, compact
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
        this.backpack = resolveBackpackState(this.player);
        this.layout = solveWalletLayout(this.width, this.height);
        if (focusedIndex < 0) {
            for (int i = 0; i < DISPLAY_ORDER.length; i++) {
                if (count(DISPLAY_ORDER[i]) > 0) {
                    focusedIndex = i;
                    break;
                }
            }
        }
    }

    private int count(FactionCardType type) {
        Map<FactionCardType, Integer> override = auditTicketCountsOverride;
        if (override != null) {
            return Math.max(0, override.getOrDefault(type, 0));
        }
        if (backpack == null || backpack.cards == null) {
            return 0;
        }
        return Math.max(0, backpack.cards.getOrDefault(type, 0));
    }

    private void requestClose() {
        flushPendingActivationIfNeeded();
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

    private void triggerTicketPunch(int index) {
        if (index < 0 || index >= DISPLAY_ORDER.length || pendingActivationType != null) {
            return;
        }
        FactionCardType type = DISPLAY_ORDER[index];
        if (count(type) <= 0) {
            return;
        }
        if (SleeperModalChrome.isLowMotion()) {
            dispatchActivationNow(type);
            onClose();
            return;
        }
        this.punchingCardIndex = index;
        this.punchElapsedSec = 0.0f;
        this.pendingActivationType = type;
    }

    private void dispatchActivationNow(FactionCardType type) {
        if (activationDispatched || type == null) {
            return;
        }
        activationDispatched = true;
        pendingActivationType = null;
        sendCommand("sre:pass activate " + type.questKey);
    }

    private void flushPendingActivationIfNeeded() {
        if (pendingActivationType != null && !activationDispatched) {
            dispatchActivationNow(pendingActivationType);
        }
    }

    @Override
    public void removed() {
        flushPendingActivationIfNeeded();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        flushPendingActivationIfNeeded();
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }

    private void sendCommand(String command) {
        if (minecraft == null || minecraft.player == null || minecraft.player.connection == null) {
            return;
        }
        minecraft.player.connection.sendCommand(command.startsWith("/") ? command.substring(1) : command);
    }

    // ==================== 4. 渲染管线 ====================

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Suppress legacy brown gradient & vanilla 1.21 Gaussian blur; drawn in render()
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

        if (pendingActivationType != null && !modalTransition.isAuditFrozen()) {
            punchElapsedSec += dt;
            if (punchElapsedSec >= PUNCH_DURATION_SEC) {
                dispatchActivationNow(pendingActivationType);
                modalTransition.beginClose(this::onClose, lowMotion);
            }
        }

        if (layout == null || layout.panel().w() <= 0) {
            layout = solveWalletLayout(this.width, this.height);
        }
        WalletLayout wl = this.layout;

        SleeperModalChrome.drawBackdrop(g, this.width, this.height, modalTransition);

        float fade = modalTransition.alpha();
        if (!lowMotion && fade > 0.05f) {
            NocturnalUiMotion.drawWarmTungstenGlow(
                    g,
                    wl.panel().x() + wl.panel().w() * 0.5f,
                    wl.panel().y() + wl.header().h() + 18.0f,
                    wl.panel().w() * 0.56f,
                    54.0f,
                    0.68f * fade
            );
        }

        int totalTickets = 0;
        for (FactionCardType type : DISPLAY_ORDER) {
            totalTickets += count(type);
        }

        boolean interactionLive = !modalTransition.isClosing() && pendingActivationType == null;
        for (int i = 0; i < DISPLAY_ORDER.length; i++) {
            Rect card = wl.ticketCards().get(i);
            boolean owned = count(DISPLAY_ORDER[i]) > 0;
            boolean hov = interactionLive && owned && card.contains(mouseX, mouseY);
            boolean foc = interactionLive && owned && (i == focusedIndex);
            if (auditHoverIndex == i) {
                hoverSprings[i].snap(auditHoverValue);
            } else {
                hoverSprings[i].step((hov || foc) ? 1.0f : 0.0f,
                        dt, HOVER_SPRING_OMEGA, HOVER_SPRING_ZETA, lowMotion);
            }
        }

        SleeperModalChrome.beginModalContent(g, modalTransition);
        try {
            SleeperModalChrome.drawModalFrame(
                    g, this.font, wl.panel(), wl.closeBtn(), this.title, parent != null, mouseX, mouseY);

            drawSummaryRibbon(g, wl.summaryRibbon(), totalTickets);
            SleeperModalChrome.drawRecessedTray(g, wl.tray());

            for (int i = 0; i < DISPLAY_ORDER.length; i++) {
                final int idx = i;
                SleeperModalChrome.renderStaggeredCard(g, modalTransition, idx, () ->
                        drawPrivilegeTicketCard(g, wl, idx, mouseX, mouseY, lowMotion));
            }

            SleeperModalChrome.drawFooterPreviewBar(
                    g, this.font, wl.footer(), null, null,
                    Component.translatable("screen.starrailexpress.backpack.footer_hint"));
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }

    private void drawSummaryRibbon(GuiGraphics g, Rect bar, int totalTickets) {
        boolean hasAny = totalTickets > 0;
        int pillAccent = hasAny ? SleeperModalChrome.BRASS : 0xFF7B859C;

        String totalLabel = TrainHudChrome.cleanPlainText(
                Component.translatable("screen.starrailexpress.backpack.summary_total", totalTickets));
        String statusText = TrainHudChrome.cleanPlainText(Component.translatable(hasAny
                ? "screen.starrailexpress.backpack.summary_ready"
                : "screen.starrailexpress.backpack.summary_empty"));

        int pillW = Math.min(bar.w() / 2, 14 + font.width(totalLabel) + 7);
        int pillH = Math.max(11, bar.h() - 4);
        int pillX = bar.x() + 2;
        int pillY = bar.y() + (bar.h() - pillH) / 2;

        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(bar.x(), bar.y(), bar.w(), bar.h(), 2.5f, 0xD8060A15, 0xE6080E1C);
        geo.strokeChamferOctagonRing(bar.x(), bar.y(), bar.w(), bar.h(), 2.5f, 0.75f,
                0x4C8A6A35, 0x568A6A35, 0x6647371F);

        int pFill = TrainHudChrome.withFixedAlpha(pillAccent, hasAny ? 0x2E : 0x1E);
        int pBdr = TrainHudChrome.withFixedAlpha(pillAccent, hasAny ? 0xB8 : 0x66);
        geo.fillChamferOctagon(pillX, pillY, pillW, pillH, 2.0f, pFill);
        geo.strokeChamferOctagonRing(pillX, pillY, pillW, pillH, 2.0f, 0.72f, pBdr, pBdr, pBdr);
        geo.end();

        int midCy = bar.y() + bar.h() / 2;
        int ty = bar.y() + (bar.h() - 8) / 2;
        TrainHudChrome.drawMicroDiamond(g, pillX + 6, midCy, NocturnalUiMotion.modulateArgb(pillAccent));
        NocturnalUiMotion.drawSafeString(g, font, totalLabel, pillX + 11, ty,
                hasAny ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_SECONDARY, false);

        int rightStart = pillX + pillW + 8;
        int availRightW = bar.right() - 6 - rightStart;
        if (availRightW >= 32) {
            String shownStatus = SleeperModalChrome.truncatePlain(font, statusText, availRightW);
            NocturnalUiMotion.drawSafeString(
                    g, font, shownStatus,
                    bar.right() - 6 - font.width(shownStatus),
                    ty,
                    hasAny ? SleeperModalChrome.TEXT_SECONDARY : SleeperModalChrome.TEXT_MUTED,
                    false);
        }
    }

    private void drawPrivilegeTicketCard(
            GuiGraphics g, WalletLayout wl, int index, int mouseX, int mouseY, boolean lowMotion) {
        FactionCardType type = DISPLAY_ORDER[index];
        Rect card = wl.ticketCards().get(index);
        int ticketCount = count(type);
        boolean owned = ticketCount > 0;
        float hoverT = Mth.clamp(hoverSprings[index].pos(), 0.0f, 1.0f);

        boolean punchingThis = (punchingCardIndex == index && pendingActivationType != null);
        float punchU = punchingThis ? Mth.clamp(punchElapsedSec / PUNCH_DURATION_SEC, 0.0f, 1.0f) : 0.0f;
        float punchRebound = punchingThis ? Mth.sin(punchU * Mth.PI) : 0.0f;

        float liftPx = lowMotion ? 0.0f : (hoverT * 1.0f - punchRebound * 1.2f);
        float x = card.x();
        float y = card.y() - liftPx;
        float w = card.w();
        float h = card.h();
        float c = 3.0f;
        float notchR = wl.sideNotchRadius();
        float spineNotchHalfGap = wl.spineNotchHalfGap();
        float seamX = wl.stubSeamX(card);
        float stubW = (x + w) - seamX;

        int waxRgb = factionWaxColor(type);
        boolean keyboardSelected = (index == focusedIndex);

        int topBg;
        int botBg;
        int stubOverlay;
        int bdrTop;
        int bdrMid;
        int bdrBot;

        if (owned) {
            int baseTop;
            int baseBot;
            int hovTop;
            int hovBot;
            if (type == FactionCardType.KILLER) {
                // Deep burgundy velvet instead of cool-navy + pink blend (which reads lavender-purple on hover)
                baseTop = 0xF228111A;
                baseBot = 0xF616090F;
                hovTop = 0xF63E1725;
                hovBot = 0xFA240D16;
            } else {
                baseTop = TrainHudChrome.lerpColor(0xF2192748, waxRgb | 0xFF000000, 0.12f);
                baseBot = TrainHudChrome.lerpColor(0xF60F1930, waxRgb | 0xFF000000, 0.08f);
                hovTop = TrainHudChrome.lerpColor(0xF6253A6A, waxRgb | 0xFF000000, 0.20f);
                hovBot = TrainHudChrome.lerpColor(0xFA162445, waxRgb | 0xFF000000, 0.14f);
            }
            topBg = TrainHudChrome.lerpColor(baseTop, hovTop, hoverT);
            botBg = TrainHudChrome.lerpColor(baseBot, hovBot, hoverT);
            if (punchRebound > 0.01f) {
                topBg = TrainHudChrome.lerpColor(topBg, NocturnalUiMotion.BRASS_HI, 0.28f * punchRebound);
            }
            stubOverlay = 0x2604070E;
            bdrTop = TrainHudChrome.lerpColor(
                    TrainHudChrome.lerpColor(0xCC9C7B40, waxRgb, 0.25f), NocturnalUiMotion.BRASS_HI, hoverT);
            bdrMid = TrainHudChrome.lerpColor(
                    TrainHudChrome.lerpColor(0xB48A6A35, waxRgb, 0.20f), NocturnalUiMotion.BRASS, hoverT);
            bdrBot = TrainHudChrome.lerpColor(0x8847371F, NocturnalUiMotion.BRASS_DIM, hoverT);
            if (keyboardSelected && hoverT < 0.5f) {
                bdrTop = NocturnalUiMotion.BRASS_HI;
                bdrMid = NocturnalUiMotion.BRASS;
            }
        } else {
            // Restrained unissued slate-sepia vellum stock: distinct VOID appearance with crisp readability
            topBg = keyboardSelected ? 0xEA141C2E : 0xE60F1523;
            botBg = keyboardSelected ? 0xF00D1320 : 0xEC0A0E19;
            stubOverlay = 0x2E03050B;
            bdrTop = keyboardSelected ? 0x888A6A35 : 0x52646D82;
            bdrMid = keyboardSelected ? 0x728A6A35 : 0x44525A6E;
            bdrBot = 0x3C343A4A;
        }

        float bdrT = owned ? (0.88f + 0.20f * hoverT) : 0.78f;

        float midCy = y + h * 0.5f;
        float cutoutR = notchR + 0.12f;

        VectorBatch geo = VectorBatch.begin(g);
        if (owned && (hoverT > 0.04f || keyboardSelected)) {
            geo.fillTicketGradientDualNotch(
                    x - 1.0f, y + 1.4f, w + 2.0f, h + 1.2f,
                    NocturnalUiMotion.outerChamfer(c, 1.0f), notchR + 1.15f, 0x38000000, 0x16000000);
        }

        // 1) True dual-notched cotton-rag / nocturnal vellum ticket body (leaves both semicircular holes 100% empty!)
        geo.fillTicketGradientDualNotch(x, y, w, h, c, cutoutR, topBg, botBg);

        // 2) Right 24% validation stub recessed paper tone (carved cleanly around the right semicircular hole)
        float stubInsetC = NocturnalUiMotion.innerChamfer(c, bdrT);
        geo.fillRightStubWithNotch(
                seamX, y + bdrT, stubW - bdrT, h - bdrT * 2.0f,
                stubInsetC, x + w, midCy, cutoutR, stubOverlay);

        // 3) Left inner-chamfered 3.5px faction sealing-wax spine split cleanly above & below the left punch notch
        int spineTop = owned ? waxRgb : TrainHudChrome.withFixedAlpha(waxRgb, 0x4A);
        int spineBot = owned
                ? TrainHudChrome.lerpColor(waxRgb, 0xFF0A0D18, 0.32f)
                : TrainHudChrome.withFixedAlpha(waxRgb, 0x30);
        geo.leftSpineSplitAroundNotch(
                x + bdrT, y + bdrT, 3.5f, h - bdrT * 2.0f,
                stubInsetC, midCy, spineNotchHalfGap, spineTop, spineBot);
        // Fine antique-brass endcaps framing the split wax spine around the left punch ring
        float spineX0 = x + bdrT;
        float spineX1 = spineX0 + 3.5f;
        float capTopY = midCy - spineNotchHalfGap;
        float capBotY = midCy + spineNotchHalfGap;
        if (capTopY > y + bdrT + 2.0f && capBotY < y + h - bdrT - 2.0f) {
            geo.rect(spineX0, capTopY, spineX1, capTopY + 0.60f, bdrMid);
            geo.rect(spineX0, capBotY - 0.60f, spineX1, capBotY, bdrMid);
        }

        // 4) Diagonal gilt sheen sweep across owned ticket body on hover (bounded strictly right of left spine/notch)
        if (owned && !lowMotion && hoverT > 0.03f) {
            float sweepLeft = x + Math.max(6.0f, notchR + 2.2f);
            float sweepSpan = (seamX - 10.0f) - sweepLeft;
            float bandCenter = (sweepLeft + 2.0f) + sweepSpan * Mth.clamp(hoverT * 0.92f, 0.0f, 1.0f);
            float bw = 18.0f;
            float skew = 9.0f;
            float x0Top = Mth.clamp(bandCenter - bw * 0.5f + skew, sweepLeft, seamX - 3.0f);
            float x1Top = Mth.clamp(bandCenter + bw * 0.5f + skew, sweepLeft, seamX - 3.0f);
            float x0Bot = Mth.clamp(bandCenter - bw * 0.5f - skew, sweepLeft, seamX - 3.0f);
            float x1Bot = Mth.clamp(bandCenter + bw * 0.5f - skew, sweepLeft, seamX - 3.0f);
            int sheenCol = TrainHudChrome.withFixedAlpha(NocturnalUiMotion.BRASS_HI, Math.round(30.0f * hoverT));
            if (x1Top > x0Top && x1Bot > x0Bot) {
                geo.quad(x0Top, y + 1.2f, sheenCol, x1Top, y + 1.2f, sheenCol,
                        x1Bot, y + h - 1.2f, sheenCol, x0Bot, y + h - 1.2f, sheenCol);
            }
        }

        // 5) Vertical perforated tear seam at 76% / 24% split + top/bottom brass seam ticks
        int perfCol = owned
                ? TrainHudChrome.lerpColor(0x64A88344, 0xA8F4D894, hoverT)
                : 0x3C646D82;
        geo.diamond(seamX, y + bdrT + 0.6f, 1.4f, 1.4f, bdrTop);
        geo.diamond(seamX, y + h - bdrT - 0.6f, 1.4f, 1.4f, bdrBot);
        for (float py = y + 4.2f; py < y + h - 4.0f; py += 3.3f) {
            geo.rect(seamX - 0.45f, py, seamX + 0.45f, Math.min(y + h - 3.6f, py + 1.65f), perfCol);
        }

        // 6) Dual semicircular side brass punch rings + watertight mitered border (zero cover-up discs!)
        geo.halfRingRight(x, midCy, notchR - 0.30f, notchR + 0.50f, 8, bdrMid);
        geo.halfRingLeft(x + w, midCy, notchR - 0.30f, notchR + 0.50f, 8, bdrMid);
        geo.ticketOutlineDualNotch(x, y, w, h, c, notchR + 0.30f, bdrT, bdrTop, bdrMid, bdrBot);

        // 7) Left embossed faction wax crest seal
        float crestR = wl.compact() ? 7.2f : 8.6f;
        float crestCx = x + (wl.compact() ? 17.5f : 20.0f);
        drawFactionWaxCrest(geo, type, crestCx, midCy, crestR, waxRgb, owned, hoverT);

        // 8) Right stub count wax seal & micro railway validation barcode ticks
        float barcodeX = x + w - (wl.compact() ? 6.2f : 7.2f);
        int barTickCol = owned ? 0x52D0A658 : 0x266B7386;
        int tickRow = 0;
        for (float by = y + 5.0f; by < y + h - 5.5f; by += 2.6f, tickRow++) {
            float tickW = ((tickRow & 1) == 0) ? 2.4f : 1.5f;
            geo.rect(barcodeX - tickW, by, barcodeX, by + 1.15f, barTickCol);
        }

        String countDigits = String.valueOf(ticketCount);
        int countTextW = font.width("\u00D7") + 1 + NocturnalUiMotion.monospaceWidth(font, countDigits);
        int badgeW = Math.max(wl.compact() ? 26 : 30, countTextW + 10);
        int badgeH = wl.compact() ? 13 : 15;
        float stubCenterX = seamX + (stubW - (wl.compact() ? 7.0f : 8.0f)) * 0.5f;
        float badgeX = stubCenterX - badgeW * 0.5f;
        float badgeY = wl.compact() ? (y + 3.5f) : (y + 5.0f);

        if (owned) {
            int sealFill = TrainHudChrome.withFixedAlpha(waxRgb, Math.round(52 + 28 * hoverT));
            int sealRimTop = TrainHudChrome.lerpColor(waxRgb, NocturnalUiMotion.BRASS_HI, 0.35f + 0.25f * hoverT);
            geo.fillChamferGradientOctagon(badgeX, badgeY, badgeW, badgeH, 2.4f,
                    sealFill, TrainHudChrome.withFixedAlpha(waxRgb, 0x22));
            geo.strokeChamferOctagonRing(badgeX, badgeY, badgeW, badgeH, 2.4f, 0.85f,
                    sealRimTop, waxRgb, TrainHudChrome.lerpColor(waxRgb, 0xFF1A0E14, 0.35f));

            // 160ms Conductor hole-punch & wax-stamp rebound flash ring
            if (punchingThis) {
                float ringR = 5.0f + punchU * 11.0f;
                int flashAlpha = Mth.clamp(Math.round((1.0f - punchU) * 210.0f), 0, 220);
                if (flashAlpha > 6) {
                    int flashCol = (flashAlpha << 24) | (NocturnalUiMotion.BRASS_HI & 0x00FFFFFF);
                    geo.ring(stubCenterX, badgeY + badgeH * 0.5f, Math.max(1.0f, ringR - 1.6f), ringR, 12, flashCol);
                }
            }
        } else {
            geo.fillChamferOctagon(badgeX, badgeY, badgeW, badgeH, 2.2f, 0x78070B14);
            geo.strokeChamferOctagonRing(badgeX, badgeY, badgeW, badgeH, 2.2f, 0.70f,
                    0x44586278, 0x44586278, 0x38343B4C);
        }
        geo.end();

        // 9) Crisp 1.0f integer-pixel typography (Main ticket body)
        int textLeft = Math.round(crestCx + crestR + (wl.compact() ? 6.0f : 8.0f));
        int availMainTextW = Math.max(40, Math.round(seamX) - 6 - textLeft);

        String cardTitle = resolveTicketTitle(type);
        String fitTitle = SleeperModalChrome.truncatePlain(font, cardTitle, availMainTextW);
        int titleY = Math.round(y) + (wl.compact() ? 5 : 7);
        int titleCol = owned
                ? TrainHudChrome.lerpColor(SleeperModalChrome.TEXT_CHAMPAGNE, NocturnalUiMotion.BRASS_HI, hoverT)
                : 0xFF8E97AA;
        NocturnalUiMotion.drawSafeString(g, font, fitTitle, textLeft, titleY, titleCol, owned);

        int subY = Math.round(y) + (wl.compact() ? 18 : 22);
        if (owned) {
            String actKey = punchingThis
                    ? "screen.starrailexpress.backpack.action.punching"
                    : (wl.compact()
                    ? "screen.starrailexpress.backpack.action.activate_compact"
                    : "screen.starrailexpress.backpack.action.activate");
            String rawSub = TrainHudChrome.cleanPlainText(Component.translatable(actKey));
            if (font.width(rawSub) > availMainTextW - 8 && !punchingThis) {
                rawSub = TrainHudChrome.cleanPlainText(
                        Component.translatable("screen.starrailexpress.backpack.action.activate_compact"));
            }
            String fitSub = SleeperModalChrome.truncatePlain(font, rawSub, Math.max(24, availMainTextW - 8));
            TrainHudChrome.drawMicroDiamond(g, textLeft + 2, subY + 4, NocturnalUiMotion.modulateArgb(waxRgb));
            int subCol = punchingThis
                    ? NocturnalUiMotion.BRASS_HI
                    : TrainHudChrome.lerpColor(0xFFB5C4DF, SleeperModalChrome.TEXT_CHAMPAGNE, hoverT);
            NocturnalUiMotion.drawSafeString(g, font, fitSub, textLeft + 7, subY, subCol, false);
        } else {
            String unissued = SleeperModalChrome.truncatePlain(
                    font,
                    TrainHudChrome.cleanPlainText(Component.translatable("screen.starrailexpress.backpack.action.unissued")),
                    availMainTextW);
            NocturnalUiMotion.drawSafeString(g, font, unissued, textLeft, subY, 0xFF6B7386, false);
        }

        // 10) Right stub monospace count ('x2') & validation stamp ('VALID' / 'VOID')
        int multW = font.width("\u00D7");
        int countStartX = Math.round(stubCenterX - countTextW * 0.5f);
        int countTextY = Math.round(badgeY) + (badgeH - 8) / 2;
        int countCol = owned
                ? TrainHudChrome.lerpColor(SleeperModalChrome.TEXT_CHAMPAGNE, NocturnalUiMotion.BRASS_HI, hoverT)
                : 0xFF687084;
        NocturnalUiMotion.drawSafeString(g, font, "\u00D7", countStartX, countTextY, countCol, owned);
        NocturnalUiMotion.drawMonospaceString(
                g, font, countDigits, countStartX + multW + 1, countTextY, countCol, owned);

        String stampText = TrainHudChrome.cleanPlainText(Component.translatable(owned
                ? "screen.starrailexpress.backpack.stub.valid"
                : "screen.starrailexpress.backpack.stub.void"));
        int stampY = Math.round(y + h) - (wl.compact() ? 11 : 13);
        int stampCol = owned
                ? TrainHudChrome.lerpColor(waxRgb, SleeperModalChrome.TEXT_CHAMPAGNE, 0.30f)
                : 0xFF5D6477;
        NocturnalUiMotion.drawSafeString(
                g, font, stampText,
                Math.round(stubCenterX - font.width(stampText) * 0.5f),
                stampY,
                stampCol,
                false);
    }

    private static void drawFactionWaxCrest(
            VectorBatch geo,
            FactionCardType type,
            float cx,
            float cy,
            float radius,
            int waxRgb,
            boolean owned,
            float hoverT
    ) {
        int outerRim = owned
                ? TrainHudChrome.lerpColor(waxRgb, NocturnalUiMotion.BRASS_HI, 0.25f + 0.30f * hoverT)
                : 0x55646D82;
        int wellFill = owned ? 0xE6090F1E : 0xCC090D16;
        int emblemCol = owned
                ? TrainHudChrome.lerpColor(waxRgb, SleeperModalChrome.TEXT_CHAMPAGNE, 0.35f + 0.25f * hoverT)
                : 0x666E778C;

        geo.disc(cx, cy, radius, 14, wellFill);
        geo.ring(cx, cy, radius - 1.15f, radius, 14, outerRim);
        if (radius >= 8.0f) {
            geo.ring(cx, cy, radius - 2.4f, radius - 1.9f, 12,
                    owned ? TrainHudChrome.withFixedAlpha(waxRgb, 0x58) : 0x28646D82);
        }

        float s = radius * 0.52f;
        switch (type) {
            case KILLER -> {
                // Crimson dagger diamond + crossguard
                geo.diamond(cx, cy, s * 0.52f, s * 1.12f, emblemCol);
                geo.line(cx - s * 0.85f, cy - s * 0.15f, cx + s * 0.85f, cy - s * 0.15f, 0.95f, emblemCol);
            }
            case CIVILIAN -> {
                // 4-point railway star compass crest
                geo.diamond(cx, cy, s * 1.08f, s * 0.42f, emblemCol);
                geo.diamond(cx, cy, s * 0.42f, s * 1.08f, emblemCol);
                geo.diamond(cx, cy, s * 0.26f, s * 0.26f, wellFill);
            }
            case NEUTRAL -> {
                // Balanced twin-scale hollow diamond + center pivot
                geo.hollowDiamond(cx, cy, s * 1.02f, s * 1.02f, 0.85f, emblemCol);
                geo.diamond(cx, cy, s * 0.34f, s * 0.34f, emblemCol);
            }
            default -> {
                // Amethyst-copper split cipher ring + inner diamond
                geo.ring(cx, cy, s * 0.58f, s * 0.96f, 10, emblemCol);
                geo.diamond(cx, cy, s * 0.40f, s * 0.40f,
                        owned ? NocturnalUiMotion.BRASS_HI : emblemCol);
            }
        }
    }

    private static String resolveTicketTitle(FactionCardType type) {
        String richKey = "screen.starrailexpress.backpack.ticket." + type.questKey;
        try {
            if (Language.getInstance().has(richKey)) {
                return TrainHudChrome.cleanPlainText(Component.translatable(richKey));
            }
        } catch (Throwable ignored) {
        }
        String legacyKey = "sre.pass.faction." + type.questKey;
        return TrainHudChrome.cleanPlainText(Component.translatable(legacyKey));
    }

    // ==================== 5. 鼠标与键盘无障碍控制 ====================

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && layout != null) {
            if (layout.closeBtn().contains(mouseX, mouseY)) {
                requestClose();
                return true;
            }
            if (modalTransition.isClosing() || pendingActivationType != null) {
                return true;
            }
            List<Rect> cards = layout.ticketCards();
            for (int i = 0; i < Math.min(DISPLAY_ORDER.length, cards.size()); i++) {
                if (cards.get(i).contains(mouseX, mouseY)) {
                    focusedIndex = i;
                    if (count(DISPLAY_ORDER[i]) > 0) {
                        triggerTicketPunch(i);
                    }
                    return true;
                }
            }
        }
        return !modalTransition.isClosing() && super.mouseClicked(mouseX, mouseY, button);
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
        if (modalTransition.isClosing() || pendingActivationType != null) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_TAB) {
            int dir = (keyCode == GLFW.GLFW_KEY_TAB && Screen.hasShiftDown()) ? -1 : 1;
            stepFocus(dir);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_UP) {
            stepFocus(-1);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_HOME) {
            focusedIndex = 0;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_END) {
            focusedIndex = DISPLAY_ORDER.length - 1;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER || keyCode == GLFW.GLFW_KEY_SPACE) {
            if (focusedIndex >= 0 && focusedIndex < DISPLAY_ORDER.length && count(DISPLAY_ORDER[focusedIndex]) > 0) {
                triggerTicketPunch(focusedIndex);
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void stepFocus(int delta) {
        int n = DISPLAY_ORDER.length;
        if (focusedIndex < 0 || focusedIndex >= n) {
            focusedIndex = delta >= 0 ? 0 : (n - 1);
            return;
        }
        focusedIndex = (focusedIndex + delta + n) % n;
    }
}
