// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen.ingame;

import io.wifi.starrailexpress.cca.SREPlayerNoteComponent;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.SleeperButton;
import io.wifi.starrailexpress.network.original.NoteEditPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.Arrays;

/**
 * 「乘员随身棉浆便笺夹 (Passenger Cotton-Rag Stationery Holder)」
 *
 * <p>移除 {@code 0.9765628F} 非整数文字缩放、8 倍像素放大的便条贴图及原版灰石按钮，
 * 升级为 {@link SleeperModalChrome} 摩洛哥皮革黄铜夹板 + 陈年棉浆四行信笺 + {@code 1.0f} 锐利墨迹。</p>
 */
public class NoteScreen extends Screen {
    private static final int PAPER_TOP = 0xFFF3E9D2;
    private static final int PAPER_BOT = 0xFFE7D8B6;
    private static final int PAPER_BORDER = 0xFF8A6D46;
    private static final int PAPER_RULE = 0xFFCBB996;
    private static final int INK_ACTIVE = 0xFF23180E;
    private static final int INK_IDLE = 0xFF4A3724;

    private final ModalTransition modalTransition = SleeperModalChrome.newModalTransition();
    private final String[] text = new String[]{"", "", "", ""};
    private int currentRow;
    private @Nullable TextFieldHelper selectionManager;

    private Rect panelRect;
    private Rect closeBtnRect;
    private Rect slipRect;

    public NoteScreen() {
        super(Component.translatable("screen.sre.note.title"));
    }

    private void computeLayout() {
        boolean compact = this.height <= 285;
        int panelW = Math.min(264, Math.max(220, this.width - 24));
        int panelH = compact ? 168 : 180;
        int safeTop = compact ? 8 : 16;
        int safeBottom = Math.max(safeTop + 140, this.height - 28);
        int panelX = (this.width - panelW) / 2;
        int panelY = safeTop + Math.max(0, (safeBottom - safeTop - panelH) / 2);

        this.panelRect = new Rect(panelX, panelY, panelW, panelH);
        this.closeBtnRect = new Rect(panelX + panelW - 22, panelY + 5, 16, 16);
        int padX = 14;
        int slipTop = panelY + SleeperModalChrome.HEADER_HEIGHT + 8;
        int slipH = panelH - SleeperModalChrome.HEADER_HEIGHT - 38;
        this.slipRect = new Rect(panelX + padX, slipTop, panelW - padX * 2, slipH);
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        computeLayout();

        int btnY = slipRect.bottom() + 6;
        int halfW = (slipRect.w() - 8) / 2;
        this.addRenderableWidget(new SleeperButton(
                slipRect.x(), btnY, halfW, 19,
                Component.translatable("sre.gui.reset"), false, button -> this.resetEditing()
        ));
        this.addRenderableWidget(new SleeperButton(
                slipRect.x() + halfW + 8, btnY, slipRect.w() - halfW - 8, 19,
                CommonComponents.GUI_DONE, true, button -> this.finishEditing()
        ));

        if (this.minecraft == null) {
            return;
        }
        this.selectionManager = new TextFieldHelper(
                () -> this.text[this.currentRow],
                this::setCurrentRowMessage,
                TextFieldHelper.createClipboardGetter(this.minecraft),
                TextFieldHelper.createClipboardSetter(this.minecraft),
                string -> this.minecraft.font.width(string) <= 90
        );
        if (this.minecraft.player == null) {
            return;
        }
        SREPlayerNoteComponent component = SREPlayerNoteComponent.KEY.get(this.minecraft.player);
        System.arraycopy(component.text, 0, this.text, 0, Math.min(component.text.length, this.text.length));
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.selectionManager == null) {
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        if (keyCode == GLFW.GLFW_KEY_UP) {
            this.currentRow = (this.currentRow - 1) & 3;
            this.selectionManager.setCursorToEnd();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            this.currentRow = (this.currentRow + 1) & 3;
            this.selectionManager.setCursorToEnd();
            return true;
        }
        return this.selectionManager.keyPressed(keyCode) || super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (this.selectionManager != null) {
            this.selectionManager.charTyped(chr);
        }
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && closeBtnRect != null && closeBtnRect.contains(mouseX, mouseY)) {
            finishEditing();
            return true;
        }
        if (button == 0 && slipRect != null && slipRect.contains(mouseX, mouseY) && selectionManager != null) {
            int lineStep = Math.max(16, (slipRect.h() - 20) / 4);
            int clicked = (int) ((mouseY - (slipRect.y() + 14)) / lineStep);
            if (clicked >= 0 && clicked < 4) {
                this.currentRow = clicked;
                this.selectionManager.setCursorToEnd();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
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

            Rect s = slipRect;
            VectorBatch geo = VectorBatch.begin(g);
            // Brass top clip holding the cotton-rag note slip
            int clipW = 44;
            int clipX = s.x() + (s.w() - clipW) / 2;
            geo.fillChamferGradientOctagon(s.x(), s.y(), s.w(), s.h(), 3.0f, PAPER_TOP, PAPER_BOT);
            geo.strokeChamferOctagonRing(s.x(), s.y(), s.w(), s.h(), 3.0f, 1.0f, PAPER_BORDER, PAPER_BORDER, 0xFF6B5334);
            geo.fillChamferGradientOctagon(clipX, s.y() - 3, clipW, 7, 2.0f, SleeperModalChrome.BRASS_HI, SleeperModalChrome.BRASS_DIM);
            geo.strokeChamferOctagonRing(clipX, s.y() - 3, clipW, 7, 2.0f, 0.8f,
                    SleeperModalChrome.BRASS_HI, SleeperModalChrome.BRASS, SleeperModalChrome.BRASS_DARK);
            geo.end();

            renderStationeryLines(g, s);
            super.render(g, mouseX, mouseY, delta);
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }

    private void renderStationeryLines(GuiGraphics g, Rect s) {
        int lineStep = Math.max(16, (s.h() - 20) / 4);
        int centerX = s.x() + s.w() / 2;
        boolean blink = SleeperModalChrome.isLowMotion() || ((Util.getMillis() / 360L) % 2L == 0L);

        int cursorPos = selectionManager != null ? selectionManager.getCursorPos() : -1;
        int selPos = selectionManager != null ? selectionManager.getSelectionPos() : -1;

        for (int row = 0; row < 4; row++) {
            int ruleY = s.y() + 14 + (row + 1) * lineStep - 3;
            g.fill(s.x() + 16, ruleY, s.right() - 16, ruleY + 1, PAPER_RULE);

            String raw = text[row] != null ? text[row] : "";
            String shaped = this.font.isBidirectional() ? this.font.bidirectionalShaping(raw) : raw;
            int textW = this.font.width(shaped);
            int textX = centerX - textW / 2;
            int textY = ruleY - 10;

            if (row == currentRow) {
                NocturnalUiMotion.drawSafeString(g, this.font, "\u25B8", s.x() + 7, textY, 0xFF8F3836, false);
            }
            NocturnalUiMotion.drawSafeString(
                    g, this.font, shaped, textX, textY,
                    row == currentRow ? INK_ACTIVE : INK_IDLE, false
            );

            if (row == currentRow && cursorPos >= 0) {
                int clampedCur = Math.min(cursorPos, raw.length());
                int curOffset = this.font.width(raw.substring(0, clampedCur));
                int cx = textX + curOffset;
                if (blink) {
                    if (clampedCur >= raw.length()) {
                        NocturnalUiMotion.drawSafeString(g, this.font, "_", cx, textY, INK_ACTIVE, false);
                    } else {
                        g.fill(cx, textY - 1, cx + 1, textY + 9, INK_ACTIVE);
                    }
                }
                if (selPos != cursorPos && selPos >= 0) {
                    int a = Math.min(cursorPos, selPos);
                    int b = Math.max(cursorPos, selPos);
                    int sx1 = textX + this.font.width(raw.substring(0, Math.min(a, raw.length())));
                    int sx2 = textX + this.font.width(raw.substring(0, Math.min(b, raw.length())));
                    g.fill(RenderType.guiTextHighlight(), Math.min(sx1, sx2), textY - 1, Math.max(sx1, sx2), textY + 9, 0x662952A3);
                }
            }
        }
    }

    @Override
    public void onClose() {
        this.finishEditing();
    }

    @Override
    public void removed() {
        try {
            if (this.minecraft != null && this.minecraft.getConnection() != null) {
                ClientPlayNetworking.send(new NoteEditPayload(this.text[0], this.text[1], this.text[2], this.text[3]));
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void setCurrentRowMessage(String message) {
        this.text[this.currentRow] = message;
        if (this.minecraft == null || this.minecraft.player == null) {
            return;
        }
        SREPlayerNoteComponent.KEY.get(this.minecraft.player).setNote(this.text[0], this.text[1], this.text[2], this.text[3]);
    }

    private void resetEditing() {
        Arrays.fill(this.text, "");
        if (this.minecraft == null || this.minecraft.player == null) {
            return;
        }
        SREPlayerNoteComponent.KEY.get(this.minecraft.player).setNote(this.text[0], this.text[1], this.text[2], this.text[3]);
    }

    private void finishEditing() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(null);
        }
    }
}
