// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.ScrollController;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.util.PinYinUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.game.roles.innocence.fool.FoolOpenTarotVoteS2CPacket.CandidateEntry;
import org.agmas.noellesroles.game.roles.innocence.fool.FoolTarotVoteC2SPacket;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.ToIntFunction;

/**
 * 「愚者塔罗秘仪裁决台 (Fool's Arcana Tarot Ballot Console)」
 *
 * <p>升级至 {@link SleeperModalChrome}：配备内凹吉洛施拼音搜索槽（支持中文、全拼、首字母与 UUID）、
 * 双边检票缺口穿孔塔罗选票存根卡、罗马数字阿卡那印记、平滑滚轮与 {@code 6px} 丝绒羽化，完整适配 {@code 480x270}。</p>
 */
@Environment(EnvType.CLIENT)
public class FoolTarotVoteScreen extends Screen {
    public static final int SCROLLBAR_VELVET_GAP_PX = 5;
    public static final int VELVET_FEATHER_PX = 14;
    public static final int VELVET_FEATHER_LIP_PX = 3;
    public static final int VELVET_FEATHER_GRADIENT_PX = 11;
    public static final int VELVET_FEATHER_SOLID = 0xFF070C16;
    public static final int VELVET_FEATHER_OPAQUE = 0xF6070C16;
    public static final int VELVET_FEATHER_CLEAR = 0x00070C16;
    public static final int MIN_SCROLLBAR_THUMB_PX = 16;
    public static final int STUB_WIDTH_PX = 36;
    public static final int CANDIDATE_STUB_GAP_PX = 6;
    private static final String[] ROMAN_ARCANA = {
            "0", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII", "XIII", "XIV", "XV"
    };

    public record TarotBallotLayout(
            Rect panel,
            Rect header,
            Rect closeBtn,
            Rect searchWell,
            Rect searchEditBox,
            Rect searchClearHit,
            Rect chronoPlaque,
            Rect tray,
            Rect viewport,
            Rect scrollbarRail,
            Rect footer,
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

    private final List<CandidateEntry> candidates;
    private final int durationSeconds;
    private final ModalTransition modalTransition = SleeperModalChrome.newModalTransition();
    private final ScrollController scrollController = new ScrollController();
    private final Map<UUID, String> auditCandidateNames = new HashMap<>();
    private final List<CandidateEntry> filteredCandidates = new ArrayList<>();

    private long openTime;
    private @Nullable EditBox searchWidget;
    private String searchQuery = "";
    private TarotBallotLayout layout;
    private float pendingAuditScrollFraction = -1.0f;

    public FoolTarotVoteScreen(List<CandidateEntry> candidates, int durationSeconds) {
        super(Component.translatable("screen.noellesroles.fool.vote.title"));
        this.candidates = candidates != null ? List.copyOf(candidates) : List.of();
        this.durationSeconds = Math.max(0, durationSeconds);
    }

    public static TarotBallotLayout solveTarotLayout(int screenW, int screenH) {
        boolean compact = screenH <= 285 || screenW <= 500;
        int safeTop = compact ? 8 : 16;
        int safeBottom = Math.max(safeTop + 175, screenH - 28);

        int panelW = Math.max(288, Math.min(compact ? 436 : 472, screenW - 20));
        int panelH = Math.max(186, Math.min(compact ? 228 : 280, safeBottom - safeTop));
        int panelX = (screenW - panelW) / 2;
        int panelY = safeTop + Math.max(0, (safeBottom - safeTop - panelH) / 2);

        Rect panel = new Rect(panelX, panelY, panelW, panelH);
        Rect header = new Rect(panelX, panelY, panelW, SleeperModalChrome.HEADER_HEIGHT);
        Rect closeBtn = new Rect(panelX + panelW - 22, panelY + 5, 16, 16);

        int padX = compact ? 10 : 14;
        int barY = panelY + SleeperModalChrome.HEADER_HEIGHT + (compact ? 4 : 6);
        int chronoW = compact ? 74 : 88;
        Rect chronoPlaque = new Rect(panelX + panelW - padX - chronoW, barY, chronoW, SleeperModalChrome.SEARCH_HEIGHT);

        int searchW = Math.max(120, chronoPlaque.x() - 6 - (panelX + padX));
        Rect searchWell = new Rect(panelX + padX, barY, searchW, SleeperModalChrome.SEARCH_HEIGHT);
        Rect searchEdit = new Rect(
                searchWell.x() + SleeperModalChrome.SEARCH_TEXT_LEFT_INSET,
                searchWell.y() + 5,
                Math.max(40, searchWell.w() - SleeperModalChrome.SEARCH_TEXT_LEFT_INSET - 18),
                10
        );
        Rect searchClear = new Rect(searchWell.right() - 16, searchWell.y() + 2, 14, 14);

        int footerH = compact ? 15 : 17;
        int footerY = panelY + panelH - (compact ? 5 : 6) - footerH;
        Rect footer = new Rect(panelX + padX, footerY, panelW - padX * 2, footerH);

        int trayY = searchWell.bottom() + (compact ? 4 : 5);
        int trayH = Math.max(64, footerY - (compact ? 4 : 5) - trayY);
        Rect tray = new Rect(panelX + padX, trayY, panelW - padX * 2, trayH);

        int railW = 3;
        Rect scrollbarRail = new Rect(tray.right() - 4 - railW, tray.y() + 4, railW, Math.max(20, tray.h() - 8));
        int vpX = tray.x() + 5;
        int vpW = Math.max(120, scrollbarRail.x() - SCROLLBAR_VELVET_GAP_PX - vpX);
        Rect viewport = new Rect(vpX, tray.y() + 4, vpW, Math.max(40, tray.h() - 8));

        int cols = vpW >= 332 ? 2 : 1;
        int gapX = compact ? 6 : 8;
        int gapY = compact ? 4 : 5;
        int cardW = cols == 2 ? ((vpW - gapX) / 2) : vpW;
        int cardH = compact ? 28 : 31;

        return new TarotBallotLayout(
                panel, header, closeBtn, searchWell, searchEdit, searchClear, chronoPlaque,
                tray, viewport, scrollbarRail, footer, cols, cardW, cardH, gapX, gapY, compact
        );
    }

    public static boolean matchesTarotCandidateQuery(@Nullable String query, String candidateName, UUID candidateId) {
        if (query == null || query.isBlank()) {
            return true;
        }
        String q = query.trim();
        String lowerQ = q.toLowerCase(Locale.ROOT);
        if (candidateName != null) {
            if (candidateName.toLowerCase(Locale.ROOT).contains(lowerQ) || PinYinUtils.contains(q, candidateName)) {
                return true;
            }
        }
        return candidateId != null && candidateId.toString().toLowerCase(Locale.ROOT).contains(lowerQ);
    }

    public void setAuditCandidateNames(Map<UUID, String> names) {
        this.auditCandidateNames.clear();
        if (names != null) {
            this.auditCandidateNames.putAll(names);
        }
        applyFilter();
    }

    public void setAuditSearchQuery(String query) {
        this.searchQuery = query != null ? query.trim() : "";
        if (this.searchWidget != null) {
            this.searchWidget.setValue(this.searchQuery);
        }
        this.scrollController.reset();
        applyFilter();
    }

    public List<CandidateEntry> filteredCandidatesForTest() {
        applyFilter();
        return List.copyOf(filteredCandidates);
    }

    public void setAuditInitialScrollFraction(float fraction) {
        this.pendingAuditScrollFraction = Mth.clamp(fraction, 0.0f, 1.0f);
        if (this.layout != null) {
            float maxScroll = Math.max(0.0f, layout.contentHeight(filteredCandidates.size()) - layout.viewport().h());
            if (maxScroll > 0.5f) {
                scrollController.snapTo(maxScroll * this.pendingAuditScrollFraction, maxScroll);
            }
        }
    }

    public float scrollOffsetForTest() {
        return scrollController.offset();
    }

    public void simulateLayoutForTest(int screenW, int screenH) {
        this.width = screenW;
        this.height = screenH;
        this.layout = solveTarotLayout(screenW, screenH);
        applyFilter();
    }

    public static int computeScrollbarThumbHeight(int railHeight, int viewportHeight, int contentHeight) {
        return io.wifi.starrailexpress.content.vote.client.VoteScreen.computeScrollbarThumbHeight(
                railHeight, viewportHeight, contentHeight
        );
    }

    public static String fitTarotCandidateText(
            @Nullable String rawName,
            int textLeft,
            int stubLeft,
            ToIntFunction<String> widthFn,
            BiFunction<String, Integer, String> substrFn
    ) {
        int maxNameW = Math.max(0, stubLeft - CANDIDATE_STUB_GAP_PX - textLeft);
        return NocturnalUiMotion.ellipsizeThreeDots(rawName, maxNameW, widthFn, substrFn);
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        this.openTime = Util.getMillis();
        this.layout = solveTarotLayout(this.width, this.height);

        this.searchWidget = SleeperModalChrome.createSearchEditBox(
                this.font,
                layout.searchEditBox(),
                Component.translatable("screen.noellesroles.search.placeholder")
        );
        this.searchWidget.setValue(this.searchQuery);
        this.searchWidget.setResponder(text -> {
            this.searchQuery = text != null ? text.trim() : "";
            this.scrollController.reset();
            applyFilter();
        });
        this.addRenderableWidget(this.searchWidget);
        applyFilter();
    }

    private void applyFilter() {
        filteredCandidates.clear();
        for (CandidateEntry entry : this.candidates) {
            String name = resolvePlayerNameString(entry.candidateId());
            if (matchesTarotCandidateQuery(this.searchQuery, name, entry.candidateId())) {
                filteredCandidates.add(entry);
            }
        }
        if (this.layout != null) {
            float maxScroll = Math.max(0.0f, layout.contentHeight(filteredCandidates.size()) - layout.viewport().h());
            if (this.pendingAuditScrollFraction >= 0.0f && maxScroll > 0.5f) {
                scrollController.snapTo(maxScroll * this.pendingAuditScrollFraction, maxScroll);
            } else {
                scrollController.clampToMax(maxScroll);
            }
        }
    }

    private void submitVote(UUID candidateUuid) {
        try {
            if (this.minecraft != null && this.minecraft.getConnection() != null) {
                ClientPlayNetworking.send(new FoolTarotVoteC2SPacket(candidateUuid));
            }
        } catch (Throwable ignored) {
        }
        if (this.minecraft != null) {
            this.minecraft.setScreen(null);
        }
    }

    private String resolvePlayerNameString(UUID playerUuid) {
        String override = auditCandidateNames.get(playerUuid);
        if (override != null && !override.isBlank()) {
            return override;
        }
        try {
            Minecraft client = Minecraft.getInstance();
            if (client != null && client.getConnection() != null) {
                PlayerInfo playerInfo = client.getConnection().getPlayerInfo(playerUuid);
                if (playerInfo != null && playerInfo.getProfile() != null && playerInfo.getProfile().getName() != null) {
                    return playerInfo.getProfile().getName();
                }
            }
        } catch (Throwable ignored) {
        }
        String fallback = playerUuid.toString();
        return fallback.substring(0, Math.min(8, fallback.length()));
    }

    @Override
    public void onClose() {
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (this.layout == null) {
            this.layout = solveTarotLayout(this.width, this.height);
        }
        long nowMs = Util.getMillis();
        modalTransition.update(nowMs, SleeperModalChrome.isLowMotion());
        int contentH = layout.contentHeight(filteredCandidates.size());
        float maxScroll = Math.max(0.0f, contentH - layout.viewport().h());
        scrollController.update(nowMs, maxScroll, SleeperModalChrome.isLowMotion(), layout.rowPitch());

        SleeperModalChrome.drawBackdrop(g, this.width, this.height, modalTransition);
        SleeperModalChrome.beginModalContent(g, modalTransition);
        try {
            SleeperModalChrome.drawModalFrame(
                    g, this.font, layout.panel(), layout.closeBtn(), this.title, false, mouseX, mouseY
            );

            boolean noMatch = !this.searchQuery.isEmpty() && filteredCandidates.isEmpty();
            SleeperModalChrome.drawSearchWell(
                    g, this.font, layout.searchWell(), layout.searchClearHit(), this.searchWidget, noMatch, mouseX, mouseY
            );
            drawChronoPlaque(g, nowMs);
            drawTarotTray(g, mouseX, mouseY, contentH, maxScroll);

            // Footer subtitle
            Rect f = layout.footer();
            String sub = SleeperModalChrome.truncatePlain(
                    this.font,
                    TrainHudChrome.cleanPlainText(Component.translatable("screen.noellesroles.fool.vote.subtitle")),
                    f.w() - 12
            );
            NocturnalUiMotion.drawSafeString(
                    g, this.font, sub,
                    f.x() + (f.w() - this.font.width(sub)) / 2,
                    f.y() + (f.h() - 8) / 2,
                    SleeperModalChrome.TEXT_MUTED, false
            );

            super.render(g, mouseX, mouseY, partialTick);
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }

    private void drawChronoPlaque(GuiGraphics g, long nowMs) {
        Rect cp = layout.chronoPlaque();
        int elapsed = this.openTime > 0L ? (int) ((nowMs - this.openTime) / 1000L) : 0;
        int remain = Math.max(0, this.durationSeconds - elapsed);
        String clock = String.format(Locale.ROOT, "%02d:%02d", remain / 60, remain % 60);
        int col = remain <= 8 ? 0xFFE26666 : SleeperModalChrome.BRASS_HI;

        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(cp.x(), cp.y(), cp.w(), cp.h(), 2.5f, 0xCC070C18, 0xD80A1122);
        geo.strokeChamferOctagonRing(cp.x(), cp.y(), cp.w(), cp.h(), 2.5f, 0.85f,
                0x888A6A35, 0x668A6A35, SleeperModalChrome.BRASS_DARK);
        geo.end();

        TrainHudChrome.drawMicroDiamond(g, cp.x() + 7, cp.y() + cp.h() / 2, col);
        NocturnalUiMotion.drawSafeString(
                g, this.font, clock,
                cp.x() + 13 + Math.max(0, (cp.w() - 18 - this.font.width(clock)) / 2),
                cp.y() + (cp.h() - 8) / 2,
                col, true
        );
    }

    private void drawTarotTray(GuiGraphics g, int mouseX, int mouseY, int contentH, float maxScroll) {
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

        if (filteredCandidates.isEmpty()) {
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
            for (int i = 0; i < filteredCandidates.size(); i++) {
                int col = i % layout.columns();
                int row = i / layout.columns();
                int cx = vp.x() + col * (layout.cardW() + layout.gapX());
                int cy = vp.y() + row * layout.rowPitch() - scrollPx;
                if (cy + layout.cardH() < vp.y() || cy > vp.bottom()) {
                    continue;
                }
                CandidateEntry entry = filteredCandidates.get(i);
                boolean hov = vp.contains(mouseX, mouseY)
                        && mouseX >= cx && mouseX < cx + layout.cardW()
                        && mouseY >= cy && mouseY < cy + layout.cardH();
                final int arcanaIdx = i;
                SleeperModalChrome.renderStaggeredCard(
                        g, modalTransition, Math.min(arcanaIdx, 10),
                        () -> drawTarotTicketCard(g, entry, arcanaIdx, cx, cy, layout.cardW(), layout.cardH(), hov)
                );
            }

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
            Rect rail = layout.scrollbarRail();
            g.fill(rail.x(), rail.y(), rail.right(), rail.bottom(), 0x88050811);
            int thumbH = computeScrollbarThumbHeight(rail.h(), vp.h(), contentH);
            int travel = Math.max(1, rail.h() - thumbH);
            int thumbY = rail.y() + Math.round((scrollController.offset() / maxScroll) * travel);
            g.fillGradient(rail.x(), thumbY, rail.right(), thumbY + thumbH,
                    SleeperModalChrome.BRASS_HI, SleeperModalChrome.BRASS_DIM);
        }
    }

    private void drawTarotTicketCard(
            GuiGraphics g, CandidateEntry entry, int orderIndex, int x, int y, int w, int h, boolean hovered
    ) {
        boolean alive = entry.alive();
        int topBg = hovered ? 0xFF283C6C : (alive ? 0xFF1A2849 : 0xFF101729);
        int botBg = hovered ? 0xFF172546 : (alive ? 0xFF0F182F : 0xFF0A0E1B);
        int border = hovered ? SleeperModalChrome.BRASS_HI : (alive ? 0x998A6A35 : 0x556E6452);
        int arcanaAccent = alive ? SleeperModalChrome.FACTION_NEUTRAL_COLOR : 0xFF6B7384;
        float notchR = 2.8f;
        float notchCy = y + h * 0.5f;
        int stubW = 36;

        VectorBatch geo = VectorBatch.begin(g);
        geo.fillTicketGradientDualNotch(x, y, w, h, 2.6f, notchR, topBg, botBg);
        geo.fillRightStubWithNotch(x + w - stubW, y + 1.0f, stubW - 1.0f, h - 2.0f, 1.8f, x + w, notchCy, notchR,
                hovered ? 0xCC162442 : 0xAA0A1120);
        geo.leftSpineSplitAroundNotch(x + 0.9f, y + 0.9f, 3.0f, h - 1.8f, 1.8f, notchCy, notchR + 0.8f,
                hovered ? SleeperModalChrome.BRASS_HI : arcanaAccent, SleeperModalChrome.BRASS_DARK);
        // Perforation dots separating main ballot from tarot tally stub
        int perfX = x + w - stubW;
        for (int py = y + 4; py < y + h - 3; py += 4) {
            geo.rect(perfX - 0.4f, py, perfX + 0.4f, py + 1.8f, 0x66D0A658);
        }
        geo.ticketOutlineDualNotch(x, y, w, h, 2.6f, notchR, hovered ? 1.05f : 0.85f, border, border, SleeperModalChrome.BRASS_DARK);
        geo.end();

        // Avatar / miniature passenger emblem
        int faceX = x + 8;
        int faceY = y + (h - 16) / 2;
        g.fill(faceX - 1, faceY - 1, faceX + 17, faceY + 17, hovered ? SleeperModalChrome.BRASS_HI : 0x888A6A35);
        PlayerInfo info = (minecraft != null && minecraft.getConnection() != null)
                ? minecraft.getConnection().getPlayerInfo(entry.candidateId())
                : null;
        if (info != null) {
            PlayerFaceRenderer.draw(g, info.getSkin(), faceX, faceY, 16);
        } else {
            g.fill(faceX, faceY, faceX + 16, faceY + 16, 0xFF141F36);
            g.fill(faceX + 5, faceY + 3, faceX + 11, faceY + 8,
                    alive ? SleeperModalChrome.TEXT_CHAMPAGNE : 0xFF6B7384);
            g.fill(faceX + 3, faceY + 9, faceX + 13, faceY + 15, arcanaAccent);
        }

        String roman = ROMAN_ARCANA[orderIndex % ROMAN_ARCANA.length];
        String name = resolvePlayerNameString(entry.candidateId());
        int textLeft = faceX + 21;
        int stubLeft = x + w - stubW;
        String fitName = fitTarotCandidateText(name, textLeft, stubLeft, this.font::width, this.font::plainSubstrByWidth);

        NocturnalUiMotion.drawSafeString(
                g, this.font, fitName,
                textLeft, y + 5,
                hovered ? SleeperModalChrome.BRASS_HI : (alive ? SleeperModalChrome.TEXT_CHAMPAGNE : SleeperModalChrome.TEXT_MUTED),
                alive
        );
        String arcanaSub = "ARCANA " + roman;
        NocturnalUiMotion.drawSafeString(
                g, this.font, arcanaSub,
                textLeft, y + h - 14,
                arcanaAccent, false
        );

        // Right stub vote tally
        String votesStr = TrainHudChrome.cleanPlainText(
                Component.translatable("screen.noellesroles.fool.vote.entry_votes", entry.voteCount()));
        String fitVotes = SleeperModalChrome.truncatePlain(this.font, votesStr, stubW - 6);
        NocturnalUiMotion.drawSafeString(
                g, this.font, fitVotes,
                x + w - stubW + (stubW - this.font.width(fitVotes)) / 2 - 1,
                y + (h - 8) / 2,
                entry.voteCount() > 0 ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_SECONDARY,
                entry.voteCount() > 0
        );
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (layout == null) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (button == 0 && layout.closeBtn().contains(mouseX, mouseY)) {
            onClose();
            return true;
        }
        if (button == 0 && !this.searchQuery.isEmpty() && layout.searchClearHit().contains(mouseX, mouseY)) {
            setAuditSearchQuery("");
            return true;
        }
        if (button == 0 && layout.searchWell().contains(mouseX, mouseY) && this.searchWidget != null) {
            this.setFocused(this.searchWidget);
            this.searchWidget.setFocused(true);
            return super.mouseClicked(mouseX, mouseY, button);
        }
        int contentH = layout.contentHeight(filteredCandidates.size());
        if (button == 0 && scrollController.mouseClickedTrack(
                mouseX, mouseY, layout.scrollbarRail(), false, layout.viewport().h(), contentH)) {
            return true;
        }
        Rect vp = layout.viewport();
        if (button == 0 && vp.contains(mouseX, mouseY)) {
            int scrollPx = Math.round(scrollController.offset());
            for (int i = 0; i < filteredCandidates.size(); i++) {
                int col = i % layout.columns();
                int row = i / layout.columns();
                int cx = vp.x() + col * (layout.cardW() + layout.gapX());
                int cy = vp.y() + row * layout.rowPitch() - scrollPx;
                if (mouseX >= cx && mouseX < cx + layout.cardW() && mouseY >= cy && mouseY < cy + layout.cardH()) {
                    submitVote(filteredCandidates.get(i).candidateId());
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (layout != null && scrollController.mouseDraggedTrack(
                mouseX, mouseY, layout.scrollbarRail(), false, layout.viewport().h(),
                layout.contentHeight(filteredCandidates.size()))) {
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
        if (layout != null) {
            float maxScroll = Math.max(0.0f, layout.contentHeight(filteredCandidates.size()) - layout.viewport().h());
            scrollController.scrollBy(scrollY, layout.rowPitch(), maxScroll, Util.getMillis());
        }
        return true;
    }
}
