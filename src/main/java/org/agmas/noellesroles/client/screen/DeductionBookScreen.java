// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.SleeperButton;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.roles.innocence.great_detective.DetectiveClue;
import org.agmas.noellesroles.game.roles.innocence.great_detective.GreatDetectivePlayerComponent;
import org.agmas.noellesroles.packet.GreatDetectiveRevealC2SPacket;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.UUID;

/**
 * 「大侦探刑侦推理手账 (Great Detective Deduction Casebook)」
 *
 * <p>移除拉伸贴图 {@code deduction_book.png}、原版 {@code PageButton} 与非整数文字缩放
 * （{@code 1.3f / 0.95f / 0.9f / 0.85f}），统一为 {@link SleeperModalChrome} 摩洛哥皮套黄铜外框 +
 * 陈年棉浆刑侦内页 + {@code 1.0f} 整数像素排版。</p>
 */
public class DeductionBookScreen extends Screen {
    private static final int PAPER_TOP = 0xFFF3E9D2;
    private static final int PAPER_BOT = 0xFFE7D8B6;
    private static final int PAPER_BORDER = 0xFF8A6D46;
    private static final int PAPER_RULE = 0xFFCBB996;
    private static final int INK_TITLE = 0xFF3A2716;
    private static final int INK_BODY = 0xFF2B1F14;
    private static final int INK_MUTED = 0xFF6E5840;

    private final ModalTransition modalTransition = SleeperModalChrome.newModalTransition();
    private int page = 0;
    private UUID currentKiller = null;

    private Rect panelRect;
    private Rect closeBtnRect;
    private Rect pageSheetRect;
    private Button backButton;
    private Button forwardButton;
    private Button revealButton;

    public DeductionBookScreen() {
        super(Component.translatable("screen.noellesroles.great_detective.title"));
    }

    private GreatDetectivePlayerComponent component() {
        if (minecraft == null || minecraft.player == null) {
            return null;
        }
        return GreatDetectivePlayerComponent.KEY.getNullable(minecraft.player);
    }

    private void computeLayout() {
        boolean compact = this.height <= 285 || this.width <= 500;
        int panelW = Math.min(compact ? 324 : 352, Math.max(260, this.width - 20));
        int safeTop = compact ? 8 : 16;
        int safeBottom = Math.max(safeTop + 175, this.height - 28);
        int panelH = Math.min(compact ? 210 : 228, safeBottom - safeTop);
        int panelX = (this.width - panelW) / 2;
        int panelY = safeTop + Math.max(0, (safeBottom - safeTop - panelH) / 2);

        this.panelRect = new Rect(panelX, panelY, panelW, panelH);
        this.closeBtnRect = new Rect(panelX + panelW - 22, panelY + 5, 16, 16);
        int padX = compact ? 10 : 12;
        int sheetTop = panelY + SleeperModalChrome.HEADER_HEIGHT + (compact ? 5 : 6);
        int sheetH = panelH - SleeperModalChrome.HEADER_HEIGHT - (compact ? 34 : 38);
        this.pageSheetRect = new Rect(panelX + padX, sheetTop, panelW - padX * 2, Math.max(104, sheetH));
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        computeLayout();
        clampPage();
        createButtons();
    }

    @Override
    public void resize(Minecraft minecraft, int width, int height) {
        super.resize(minecraft, width, height);
        clearWidgets();
        computeLayout();
        clampPage();
        createButtons();
    }

    private void createButtons() {
        boolean compact = this.height <= 285;
        int btnH = compact ? 18 : 20;
        int btnY = pageSheetRect.bottom() + (compact ? 4 : 6);

        this.backButton = this.addRenderableWidget(new SleeperButton(
                pageSheetRect.x(), btnY, 44, btnH,
                Component.literal("<"), false, b -> pageBack()
        ));
        this.forwardButton = this.addRenderableWidget(new SleeperButton(
                pageSheetRect.right() - 44, btnY, 44, btnH,
                Component.literal(">"), false, b -> pageForward()
        ));
        int midW = Math.max(96, pageSheetRect.w() - 104);
        this.revealButton = this.addRenderableWidget(new SleeperButton(
                pageSheetRect.x() + (pageSheetRect.w() - midW) / 2, btnY, midW, btnH,
                Component.translatable("screen.noellesroles.great_detective.target_situation"),
                true, b -> triggerReveal()
        ));
        updateButtonVisibility();
    }

    private void triggerReveal() {
        if (currentKiller != null) {
            ClientPlayNetworking.send(new GreatDetectiveRevealC2SPacket(currentKiller));
        }
    }

    private void updateButtonVisibility() {
        List<UUID> killers = getKillerList();
        if (backButton != null) {
            backButton.active = page > 0;
        }
        if (forwardButton != null) {
            forwardButton.active = page < killers.size() - 1;
        }
        GreatDetectivePlayerComponent comp = component();
        boolean canReveal = false;
        if (comp != null && !killers.isEmpty() && page >= 0 && page < killers.size()) {
            UUID k = killers.get(page);
            List<DetectiveClue> clues = comp.getClues(k);
            canReveal = clues.size() >= 3 && !comp.hasRevealedDistance(k);
        }
        if (revealButton != null) {
            revealButton.visible = canReveal;
            revealButton.active = canReveal;
        }
    }

    private void clampPage() {
        List<UUID> killers = getKillerList();
        if (killers.isEmpty()) {
            page = 0;
        } else {
            page = Math.max(0, Math.min(page, killers.size() - 1));
        }
    }

    private List<UUID> getKillerList() {
        GreatDetectivePlayerComponent comp = component();
        return comp == null ? List.of() : comp.getKillerOrder();
    }

    private void pageForward() {
        List<UUID> killers = getKillerList();
        if (page < killers.size() - 1) {
            page++;
            updateButtonVisibility();
        }
    }

    private void pageBack() {
        if (page > 0) {
            page--;
            updateButtonVisibility();
        }
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        if (panelRect == null) {
            computeLayout();
        }
        clampPage();
        updateButtonVisibility();

        modalTransition.update(Util.getMillis(), SleeperModalChrome.isLowMotion());
        SleeperModalChrome.drawBackdrop(g, this.width, this.height, modalTransition);
        SleeperModalChrome.beginModalContent(g, modalTransition);
        try {
            SleeperModalChrome.drawModalFrame(
                    g, this.font, panelRect, closeBtnRect, this.title, false, mouseX, mouseY
            );

            Rect s = pageSheetRect;
            VectorBatch geo = VectorBatch.begin(g);
            geo.fillChamferGradientOctagon(s.x(), s.y(), s.w(), s.h(), 3.0f, PAPER_TOP, PAPER_BOT);
            geo.strokeChamferOctagonRing(s.x(), s.y(), s.w(), s.h(), 3.0f, 1.0f, PAPER_BORDER, PAPER_BORDER, 0xFF6B5334);
            geo.rect(s.x() + 14, s.y() + 5, s.x() + 15, s.bottom() - 5, 0x889E4442);
            geo.end();

            GreatDetectivePlayerComponent comp = component();
            List<UUID> killers = getKillerList();
            currentKiller = null;

            if (killers.isEmpty() || comp == null) {
                String emptyStr = TrainHudChrome.cleanPlainText(
                        Component.translatable("screen.noellesroles.great_detective.empty"));
                NocturnalUiMotion.drawSafeString(
                        g, this.font, emptyStr,
                        s.x() + (s.w() - this.font.width(emptyStr)) / 2,
                        s.y() + (s.h() - 8) / 2,
                        INK_MUTED, false
                );
            } else {
                UUID killer = killers.get(page);
                currentKiller = killer;

                String suspectStr = TrainHudChrome.cleanPlainText(
                        Component.translatable("screen.noellesroles.great_detective.suspect", page + 1, killers.size()));
                NocturnalUiMotion.drawSafeString(g, this.font, suspectStr, s.x() + 20, s.y() + 8, INK_TITLE, false);
                g.fill(s.x() + 18, s.y() + 19, s.right() - 10, s.y() + 20, PAPER_RULE);

                List<DetectiveClue> clues = comp.getClues(killer);
                int lineY = s.y() + 25;
                for (DetectiveClue clue : clues) {
                    if (lineY > s.bottom() - 24) {
                        break;
                    }
                    String clueText = "\u25C6 " + TrainHudChrome.cleanPlainText(DeductionClueText.render(clue));
                    for (var wrapped : this.font.split(Component.literal(clueText), s.w() - 30)) {
                        if (lineY > s.bottom() - 22) {
                            break;
                        }
                        g.drawString(this.font, wrapped, s.x() + 20, lineY,
                                NocturnalUiMotion.modulateArgb(INK_BODY), false);
                        lineY += 11;
                    }
                    lineY += 2;
                }

                // Bottom status line inside stationery page
                if (clues.size() >= 3 && comp.hasRevealedDistance(killer)) {
                    int dist = comp.getRevealedDistance(killer);
                    Component distComp = dist < 0
                            ? Component.translatable("screen.noellesroles.great_detective.distance_unknown")
                            : Component.translatable("screen.noellesroles.great_detective.distance", dist);
                    String distStr = TrainHudChrome.cleanPlainText(distComp);
                    int distCol = dist < 0 ? 0xFF9E3836 : 0xFF28694B;
                    NocturnalUiMotion.drawSafeString(
                            g, this.font, distStr,
                            s.x() + (s.w() - this.font.width(distStr)) / 2,
                            s.bottom() - 14, distCol, false
                    );
                } else if (clues.size() < 3) {
                    String needStr = TrainHudChrome.cleanPlainText(
                            Component.translatable("screen.noellesroles.great_detective.need_more", 3 - clues.size()));
                    NocturnalUiMotion.drawSafeString(
                            g, this.font, needStr,
                            s.x() + (s.w() - this.font.width(needStr)) / 2,
                            s.bottom() - 14, INK_MUTED, false
                    );
                }
            }

            super.render(g, mouseX, mouseY, delta);
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && closeBtnRect != null && closeBtnRect.contains(mouseX, mouseY)) {
            onClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (super.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_PAGE_UP) {
            pageBack();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_RIGHT || keyCode == GLFW.GLFW_KEY_PAGE_DOWN) {
            pageForward();
            return true;
        }
        return false;
    }
}
