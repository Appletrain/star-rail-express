// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.SleeperButton;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.gui.screen.MinigameUI;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedHandledScreen;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * 「乘务快件电报收发台 · 发件终端 (Courier Express Telegram Dispatch Desk)」
 *
 * <p>彻底根除黑字原版灰石按钮 与二次高斯模糊，统一于 {@link SleeperModalChrome}
 * 午夜摩洛哥深蓝皮革黄铜主匣 + 陈年棉浆电报纸笺（{@code #F3E9D2 -> #E7D8B6}）+ 双层切角黄铜按钮。</p>
 */
@Environment(EnvType.CLIENT)
public class CourierScreen extends Screen {
    private static final int LINE_COUNT = 7;
    private static final int MAX_CHARS = 36;
    private static final int PAPER_TOP = 0xFFF3E9D2;
    private static final int PAPER_BOT = 0xFFE7D8B6;
    private static final int PAPER_BORDER = 0xFF8A6D46;
    private static final int PAPER_RULE = 0xFFCBB996;
    private static final int PAPER_MARGIN_RED = 0xAA9E4442;
    private static final int INK_ACTIVE = 0xFF23180E;
    private static final int INK_IDLE = 0xFF4A3724;

    private final InteractionHand hand;
    private final ModalTransition modalTransition = SleeperModalChrome.newModalTransition();
    private final String[] lines = new String[]{"", "", "", "", "", "", ""};
    private int currentRow;
    private @Nullable TextFieldHelper textField;
    private int selectedEffect;
    private int selectedItemSlot = -1;
    private Button effectBtn, itemBtn, confirmBtn;
    private boolean showingItems;

    // Optional deterministic audit preview state (6 passenger recipients + parcel preview)
    private final List<String> auditRecipients = new ArrayList<>();
    private int auditSelectedRecipientIndex = 0;
    private @Nullable ItemStack auditParcelPreview = null;

    private Rect panelRect;
    private Rect closeBtnRect;
    private Rect slipRect;
    private @Nullable Rect rosterRect;

    public CourierScreen(InteractionHand hand) {
        super(Component.translatable("screen.noellesroles.courier.title"));
        this.hand = hand;
    }

    public void seedAuditDispatchPreview(
            List<String> telegramLines,
            List<String> mockRecipients,
            int selectedRecipientIdx,
            int effectIndex,
            @Nullable ItemStack parcelStack
    ) {
        for (int i = 0; i < LINE_COUNT; i++) {
            this.lines[i] = (telegramLines != null && i < telegramLines.size() && telegramLines.get(i) != null)
                    ? telegramLines.get(i)
                    : "";
        }
        this.currentRow = Math.min(LINE_COUNT - 1, telegramLines != null ? Math.max(0, telegramLines.size() - 1) : 0);
        this.auditRecipients.clear();
        if (mockRecipients != null) {
            this.auditRecipients.addAll(mockRecipients);
        }
        this.auditSelectedRecipientIndex = Math.max(0, Math.min(selectedRecipientIdx, Math.max(0, this.auditRecipients.size() - 1)));
        this.selectedEffect = Math.floorMod(effectIndex, 4);
        this.auditParcelPreview = parcelStack;
        if (this.width > 0 && this.height > 0) {
            init();
        }
    }

    private String getFullMessage() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < LINE_COUNT; i++) {
            if (i > 0) {
                sb.append('\n');
            }
            sb.append(lines[i]);
        }
        return sb.toString().trim();
    }

    private void computeLayout() {
        boolean compact = this.height <= 285 || this.width <= 500;
        boolean hasRosterSide = !auditRecipients.isEmpty();
        int targetW = hasRosterSide ? (compact ? 420 : 456) : (compact ? 304 : 326);
        int panelW = Math.min(targetW, Math.max(264, this.width - 20));
        int safeTop = compact ? 8 : 16;
        int safeBottom = Math.max(safeTop + 180, this.height - 28);
        int targetH = compact ? 214 : 230;
        int panelH = Math.min(targetH, safeBottom - safeTop);
        int panelX = (this.width - panelW) / 2;
        int panelY = safeTop + Math.max(0, (safeBottom - safeTop - panelH) / 2);

        this.panelRect = new Rect(panelX, panelY, panelW, panelH);
        this.closeBtnRect = new Rect(panelX + panelW - 22, panelY + 5, 16, 16);

        int padX = compact ? 10 : 12;
        int bodyTop = panelY + SleeperModalChrome.HEADER_HEIGHT + (compact ? 5 : 7);
        int footerReserve = compact ? 46 : 50;
        int bodyH = Math.max(106, panelH - SleeperModalChrome.HEADER_HEIGHT - footerReserve - (compact ? 8 : 12));

        if (hasRosterSide) {
            int rosterW = compact ? 136 : 152;
            int slipW = panelW - padX * 2 - rosterW - 8;
            this.slipRect = new Rect(panelX + padX, bodyTop, slipW, bodyH);
            this.rosterRect = new Rect(slipRect.right() + 8, bodyTop, rosterW, bodyH);
        } else {
            this.slipRect = new Rect(panelX + padX, bodyTop, panelW - padX * 2, bodyH);
            this.rosterRect = null;
        }
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        computeLayout();

        if (minecraft != null) {
            int maxSlipTextW = Math.max(110, slipRect.w() - 32);
            textField = new TextFieldHelper(
                    () -> lines[currentRow],
                    s -> lines[currentRow] = s,
                    TextFieldHelper.createClipboardGetter(minecraft),
                    TextFieldHelper.createClipboardSetter(minecraft),
                    s -> minecraft.font.width(s) <= Math.min(MAX_CHARS * 6, maxSlipTextW)
            );
        }

        boolean compact = this.height <= 285;
        int btnH = compact ? 18 : 20;
        int row1Y = slipRect.bottom() + (compact ? 4 : 5);
        int row2Y = row1Y + btnH + (compact ? 3 : 4);

        int halfW = (slipRect.w() - 6) / 2;
        effectBtn = new SleeperButton(
                slipRect.x(), row1Y, halfW, btnH,
                getEffectLabel(), false, b -> cycleEffect()
        );
        addRenderableWidget(effectBtn);

        itemBtn = new SleeperButton(
                slipRect.x() + halfW + 6, row1Y, slipRect.w() - halfW - 6, btnH,
                Component.translatable("screen.noellesroles.courier.item_btn"), false,
                b -> showingItems = !showingItems
        );
        addRenderableWidget(itemBtn);

        int confirmW = rosterRect != null ? Math.min(148, panelRect.w() - 24) : Math.min(136, slipRect.w());
        int confirmX = rosterRect != null
                ? (rosterRect.x() + (rosterRect.w() - Math.min(confirmW, rosterRect.w())) / 2)
                : (slipRect.x() + (slipRect.w() - confirmW) / 2);
        int actualConfirmW = rosterRect != null ? rosterRect.w() : confirmW;
        int actualConfirmY = rosterRect != null ? row1Y : row2Y;
        int actualConfirmH = rosterRect != null ? (btnH * 2 + (compact ? 3 : 4)) : btnH;
        if (rosterRect != null) {
            actualConfirmH = btnH;
            actualConfirmY = row2Y;
        }
        confirmBtn = new SleeperButton(
                confirmX, actualConfirmY, actualConfirmW, actualConfirmH,
                Component.translatable("screen.noellesroles.courier.confirm"), true,
                b -> confirmSend()
        );
        addRenderableWidget(confirmBtn);
    }

    private Component getEffectLabel() {
        return switch (selectedEffect) {
            case 1 -> Component.translatable("screen.noellesroles.courier.effect.san");
            case 2 -> Component.translatable("screen.noellesroles.courier.effect.speed");
            case 3 -> Component.translatable("screen.noellesroles.courier.effect.disguise");
            default -> Component.translatable("screen.noellesroles.courier.effect.none");
        };
    }

    private void cycleEffect() {
        selectedEffect = (selectedEffect + 1) % 4;
        if (effectBtn != null) {
            effectBtn.setMessage(getEffectLabel());
        }
    }

    private void confirmSend() {
        String msg = getFullMessage();
        if (msg.isEmpty() && selectedEffect == 0 && selectedItemSlot < 0 && auditParcelPreview == null) {
            return;
        }
        Minecraft.getInstance().setScreen(new CourierPlayerSelectScreen(hand, msg, selectedEffect, selectedItemSlot));
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (textField == null) {
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        if (keyCode == GLFW.GLFW_KEY_UP && currentRow > 0) {
            currentRow--;
            textField.setCursorToEnd();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_DOWN && currentRow < LINE_COUNT - 1) {
            currentRow++;
            textField.setCursorToEnd();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            if (currentRow < LINE_COUNT - 1) {
                currentRow++;
                textField.setCursorToEnd();
            }
            return true;
        }
        if (textField.keyPressed(keyCode)) {
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (textField != null) {
            textField.charTyped(chr);
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int btn) {
        if (btn == 0 && closeBtnRect != null && closeBtnRect.contains(mx, my)) {
            onClose();
            return true;
        }
        if (showingItems && minecraft != null && minecraft.player != null && slipRect != null) {
            int trayW = 9 * 20 + 8;
            int sx = slipRect.x() + (slipRect.w() - trayW) / 2 + 4;
            int sy = slipRect.bottom() - 28;
            for (int i = 0; i < 9; i++) {
                int ix = sx + i * 20;
                if (mx >= ix && mx <= ix + 18 && my >= sy && my <= sy + 18) {
                    ItemStack s = minecraft.player.getInventory().getItem(i);
                    if (!s.isEmpty() && !isFilteredItem(s)) {
                        selectedItemSlot = i;
                        showingItems = false;
                    }
                    return true;
                }
            }
        }
        if (btn == 0 && rosterRect != null && rosterRect.contains(mx, my) && !auditRecipients.isEmpty()) {
            int rowStart = rosterRect.y() + 18;
            int rowStep = 15;
            int clicked = (int) ((my - rowStart) / rowStep);
            if (clicked >= 0 && clicked < Math.min(6, auditRecipients.size())) {
                auditSelectedRecipientIndex = clicked;
                return true;
            }
        }
        if (btn == 0 && slipRect != null && slipRect.contains(mx, my)) {
            int lineStart = slipRect.y() + 16;
            int linePitch = Math.max(12, (slipRect.h() - 20) / LINE_COUNT);
            int clickedRow = (int) ((my - lineStart) / linePitch);
            if (clickedRow >= 0 && clickedRow < LINE_COUNT && textField != null) {
                currentRow = clickedRow;
                textField.setCursorToEnd();
                return true;
            }
        }
        return super.mouseClicked(mx, my, btn);
    }

    @Override
    public void renderBackground(@NotNull GuiGraphics g, int mouseX, int mouseY, float delta) {
        // Strict no-op to prevent 1.21 double-blur.
    }

    @Override
    public void render(@NotNull GuiGraphics g, int mouseX, int mouseY, float delta) {
        if (panelRect == null) {
            computeLayout();
        }
        modalTransition.update(Util.getMillis(), SleeperModalChrome.isLowMotion());
        SleeperModalChrome.drawBackdrop(g, this.width, this.height, modalTransition);
        SleeperModalChrome.beginModalContent(g, modalTransition);
        try {
            SleeperModalChrome.drawModalFrame(
                    g, this.font, panelRect, closeBtnRect, this.title, false, mouseX, mouseY
            );
            renderTelegramSlip(g);
            if (rosterRect != null) {
                renderRecipientAndParcelPreview(g, mouseX, mouseY);
            }
            super.render(g, mouseX, mouseY, delta);
            if (showingItems && minecraft != null && minecraft.player != null) {
                renderParcelPickerOverlay(g);
            }
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }

    private void renderTelegramSlip(GuiGraphics g) {
        Rect s = slipRect;
        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(s.x(), s.y(), s.w(), s.h(), 3.0f, PAPER_TOP, PAPER_BOT);
        geo.strokeChamferOctagonRing(s.x(), s.y(), s.w(), s.h(), 3.0f, 1.0f, PAPER_BORDER, PAPER_BORDER, 0xFF6B5334);
        // Double crimson-wax left telegraph margin line
        geo.rect(s.x() + 16, s.y() + 5, s.x() + 17, s.bottom() - 5, PAPER_MARGIN_RED);
        geo.rect(s.x() + 18.5f, s.y() + 5, s.x() + 19.2f, s.bottom() - 5, 0x559E4442);
        geo.end();

        String stamp = TrainHudChrome.cleanPlainText(Component.translatable("screen.sre.courier.telegram_header"));
        NocturnalUiMotion.drawSafeString(g, this.font, stamp, s.x() + 23, s.y() + 4, 0xFF7A5B3A, false);

        int linePitch = Math.max(12, (s.h() - 20) / LINE_COUNT);
        int baseLineY = s.y() + 16;
        for (int i = 0; i < LINE_COUNT; i++) {
            int ruleY = baseLineY + (i + 1) * linePitch - 2;
            g.fill(s.x() + 22, ruleY, s.right() - 10, ruleY + 1, PAPER_RULE);
            if (currentRow == i) {
                NocturnalUiMotion.drawSafeString(g, this.font, "\u25B8", s.x() + 7, ruleY - 9, 0xFF8F3836, false);
            }
            String rowText = SleeperModalChrome.truncatePlain(this.font, lines[i], s.w() - 34);
            NocturnalUiMotion.drawSafeString(
                    g, this.font, rowText,
                    s.x() + 23, ruleY - 9,
                    currentRow == i ? INK_ACTIVE : INK_IDLE, false
            );
        }

        if (textField != null && currentRow >= 0 && currentRow < LINE_COUNT) {
            boolean blink = SleeperModalChrome.isLowMotion() || ((Util.getMillis() / 380L) % 2L == 0L);
            if (blink) {
                String curStr = SleeperModalChrome.truncatePlain(this.font, lines[currentRow], s.w() - 34);
                int cursorX = Math.min(s.right() - 10, s.x() + 23 + this.font.width(curStr));
                int cursorRuleY = baseLineY + (currentRow + 1) * linePitch - 2;
                g.fill(cursorX, cursorRuleY - 9, cursorX + 1, cursorRuleY, INK_ACTIVE);
            }
        }
    }

    private void renderRecipientAndParcelPreview(GuiGraphics g, int mouseX, int mouseY) {
        Rect r = rosterRect;
        if (r == null) {
            return;
        }
        MinigameUI.drawWell(g, r.x(), r.y(), r.w(), r.h());
        String hdr = TrainHudChrome.cleanPlainText(Component.translatable("screen.sre.courier.recipient_list"));
        NocturnalUiMotion.drawSafeString(g, this.font, hdr, r.x() + 7, r.y() + 5, SleeperModalChrome.BRASS_HI, true);

        int maxShown = Math.min(6, auditRecipients.size());
        int rowStart = r.y() + 18;
        int rowStep = Math.max(13, Math.min(15, (r.h() - 22) / Math.max(1, maxShown)));
        for (int i = 0; i < maxShown; i++) {
            int ry = rowStart + i * rowStep;
            boolean sel = (i == auditSelectedRecipientIndex);
            boolean hov = mouseX >= r.x() + 4 && mouseX < r.right() - 4 && mouseY >= ry && mouseY < ry + rowStep - 1;
            int bg = sel ? 0xDD223661 : (hov ? 0xAA162442 : 0x660A1120);
            int bdr = sel ? SleeperModalChrome.BRASS_HI : 0x558A6A35;
            VectorBatch geo = VectorBatch.begin(g);
            geo.fillChamferOctagon(r.x() + 4, ry, r.w() - 8, rowStep - 2, 2.0f, bg);
            geo.strokeChamferOctagonRing(r.x() + 4, ry, r.w() - 8, rowStep - 2, 2.0f, 0.75f, bdr, bdr, bdr);
            geo.end();
            String name = SleeperModalChrome.truncatePlain(this.font, auditRecipients.get(i), r.w() - 26);
            TrainHudChrome.drawMicroDiamond(g, r.x() + 10, ry + (rowStep - 2) / 2,
                    sel ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.BRASS_DIM);
            NocturnalUiMotion.drawSafeString(
                    g, this.font, name,
                    r.x() + 16, ry + (rowStep - 10) / 2,
                    sel ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_CHAMPAGNE, sel
            );
        }

        // Parcel attachment slot badge below roster well
        if (auditParcelPreview != null && !auditParcelPreview.isEmpty()) {
            int slotX = r.x();
            int slotY = slipRect.bottom() + (this.height <= 285 ? 4 : 5);
            int slotH = this.height <= 285 ? 18 : 20;
            MinigameUI.drawWell(g, slotX, slotY, r.w(), slotH);
            g.pose().pushPose();
            g.pose().translate(slotX + 3, slotY + (slotH - 16) / 2.0f, 0.0f);
            g.renderFakeItem(auditParcelPreview, 0, 0);
            g.pose().popPose();
            String pName = SleeperModalChrome.truncatePlain(
                    this.font, TrainHudChrome.cleanPlainText(auditParcelPreview.getHoverName()), r.w() - 26);
            NocturnalUiMotion.drawSafeString(
                    g, this.font, pName,
                    slotX + 22, slotY + (slotH - 8) / 2,
                    SleeperModalChrome.TEXT_CHAMPAGNE, false
            );
        }
    }

    private void renderParcelPickerOverlay(GuiGraphics g) {
        int trayW = 9 * 20 + 12;
        int trayH = 38;
        int tx = slipRect.x() + (slipRect.w() - trayW) / 2;
        int ty = slipRect.bottom() - trayH - 4;
        MinigameUI.panel(g, tx, ty, tx + trayW, ty + trayH, 0, false);
        String pickTitle = TrainHudChrome.cleanPlainText(Component.translatable("screen.noellesroles.courier.pick_item"));
        NocturnalUiMotion.drawSafeString(g, this.font, pickTitle, tx + 6, ty + 4, SleeperModalChrome.BRASS_HI, true);

        int sx = tx + 6;
        int sy = ty + 15;
        for (int i = 0; i < 9; i++) {
            int ix = sx + i * 20;
            boolean sel = (selectedItemSlot == i);
            g.fill(ix, sy, ix + 18, sy + 18, sel ? 0xEE243A68 : 0xCC080D1A);
            g.renderOutline(ix, sy, 18, 18, sel ? SleeperModalChrome.BRASS_HI : 0x888A6A35);
            ItemStack s = minecraft.player.getInventory().getItem(i);
            if (!s.isEmpty() && !isFilteredItem(s)) {
                g.renderItem(s, ix + 1, sy + 1);
                g.renderItemDecorations(font, s, ix + 1, sy + 1);
            }
        }
    }

    private boolean isFilteredItem(ItemStack stack) {
        if (stack.isEmpty()) {
            return true;
        }
        if (stack.getItem() instanceof org.agmas.noellesroles.content.item.CourierMailItem) {
            return true;
        }
        for (var predicate : LimitedHandledScreen.NotAllowItemTakePredicates) {
            if (predicate.test(stack)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
