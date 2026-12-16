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
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.content.item.CourierMailData;
import org.agmas.noellesroles.content.item.CourierMailItem;
import org.agmas.noellesroles.packet.CourierMailReceiveC2SPacket;
import org.agmas.noellesroles.packet.CourierMailReplyC2SPacket;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 「乘务快件电报收发台 · 签收与回执终端 (Courier Express Telegram Receipt & Reply Desk)」
 *
 * <p>彻底消除 与二次高斯模糊，采用 {@link SleeperModalChrome}
 * 午夜摩洛哥皮革黄铜主匣 + 陈年棉浆电报纸笺（{@code #F3E9D2 -> #E7D8B6}）+ {@link SleeperButton}。</p>
 */
@Environment(EnvType.CLIENT)
public class CourierMailReceiveScreen extends Screen {
    private static final int REPLY_LINES = 5;
    private static final int PAPER_TOP = 0xFFF3E9D2;
    private static final int PAPER_BOT = 0xFFE7D8B6;
    private static final int PAPER_BORDER = 0xFF8A6D46;
    private static final int PAPER_RULE = 0xFFCBB996;
    private static final int INK_PRIMARY = 0xFF2B1F14;
    private static final int INK_MUTED = 0xFF5C4732;

    private final InteractionHand hand;
    private final ModalTransition modalTransition = SleeperModalChrome.newModalTransition();
    private final String message;
    private final int effect;
    private final boolean hasItem;
    private final String attachName;
    private final boolean isReplyItem;

    private boolean claimed;
    private boolean showingReply;
    private final String[] replyLines = new String[]{"", "", "", "", ""};
    private int replyRow;
    private @Nullable TextFieldHelper replyField;
    private int replyItemSlot = -1;
    private boolean showingItems;
    private int tickCounter;

    private Rect panelRect;
    private Rect closeBtnRect;
    private Rect slipRect;

    public CourierMailReceiveScreen(InteractionHand hand) {
        super(Component.translatable("screen.noellesroles.courier.receive"));
        this.hand = hand;
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            ItemStack stack = mc.player.getItemInHand(hand);
            this.message = CourierMailData.getMessage(stack);
            this.effect = CourierMailData.getEffect(stack);
            this.hasItem = CourierMailData.hasAttached(stack);
            this.attachName = CourierMailData.getAttachmentName(stack);
            this.isReplyItem = CourierMailData.isReply(stack);
            this.claimed = CourierMailData.isClaimed(stack);
            if (!isReplyItem && this.claimed) {
                this.showingReply = true;
            }
            if (!isReplyItem && CourierMailData.isReplyMode(stack)) {
                this.claimed = true;
                this.showingReply = true;
            }
        } else {
            this.message = "";
            this.effect = 0;
            this.hasItem = false;
            this.attachName = "";
            this.isReplyItem = false;
        }
    }

    private void computeLayout() {
        boolean compact = this.height <= 285 || this.width <= 500;
        int panelW = Math.min(compact ? 302 : 324, Math.max(256, this.width - 20));
        int safeTop = compact ? 8 : 16;
        int safeBottom = Math.max(safeTop + 175, this.height - 28);
        int panelH = Math.min(compact ? 204 : 218, safeBottom - safeTop);
        int panelX = (this.width - panelW) / 2;
        int panelY = safeTop + Math.max(0, (safeBottom - safeTop - panelH) / 2);

        this.panelRect = new Rect(panelX, panelY, panelW, panelH);
        this.closeBtnRect = new Rect(panelX + panelW - 22, panelY + 5, 16, 16);
        int padX = compact ? 10 : 12;
        int slipTop = panelY + SleeperModalChrome.HEADER_HEIGHT + (compact ? 5 : 7);
        int slipH = panelH - SleeperModalChrome.HEADER_HEIGHT - (compact ? 36 : 40);
        this.slipRect = new Rect(panelX + padX, slipTop, panelW - padX * 2, Math.max(100, slipH));
    }

    @Override
    public void tick() {
        if (++tickCounter % 20 == 0 && minecraft != null && minecraft.player != null) {
            ItemStack stack = minecraft.player.getItemInHand(hand);
            if (stack.isEmpty() || !(stack.getItem() instanceof CourierMailItem)) {
                onClose();
            }
        }
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        computeLayout();

        boolean compact = this.height <= 285;
        int btnH = compact ? 18 : 20;
        int btnY = slipRect.bottom() + (compact ? 5 : 6);

        if (showingReply) {
            if (minecraft != null) {
                int maxLineW = Math.max(110, slipRect.w() - 36);
                replyField = new TextFieldHelper(
                        () -> replyLines[replyRow],
                        s -> replyLines[replyRow] = s,
                        TextFieldHelper.createClipboardGetter(minecraft),
                        TextFieldHelper.createClipboardSetter(minecraft),
                        s -> minecraft.font.width(s) <= maxLineW
                );
            }
            int halfW = (slipRect.w() - 8) / 2;
            addRenderableWidget(new SleeperButton(
                    slipRect.x(), btnY, halfW, btnH,
                    Component.translatable("screen.noellesroles.courier.reply_item"),
                    false, b -> showingItems = !showingItems
            ));
            addRenderableWidget(new SleeperButton(
                    slipRect.x() + halfW + 8, btnY, slipRect.w() - halfW - 8, btnH,
                    Component.translatable("screen.noellesroles.courier.confirm"),
                    true, b -> sendReply()
            ));
            return;
        }
        if (!claimed) {
            int btnW = Math.min(148, slipRect.w());
            int bx = slipRect.x() + (slipRect.w() - btnW) / 2;
            if (isReplyItem) {
                addRenderableWidget(new SleeperButton(
                        bx, btnY, btnW, btnH,
                        Component.translatable("screen.noellesroles.courier.claim"),
                        true, b -> claim()
                ));
            } else {
                addRenderableWidget(new SleeperButton(
                        bx, btnY, btnW, btnH,
                        Component.translatable("screen.noellesroles.courier.claim_reply"),
                        true, b -> claimAndReply()
                ));
            }
        }
    }

    private void claim() {
        ClientPlayNetworking.send(new CourierMailReceiveC2SPacket(hand == InteractionHand.MAIN_HAND));
        claimed = true;
        if (isReplyItem && minecraft != null && minecraft.player != null) {
            minecraft.player.getItemInHand(hand).shrink(1);
        }
        onClose();
    }

    private void claimAndReply() {
        ClientPlayNetworking.send(new CourierMailReceiveC2SPacket(hand == InteractionHand.MAIN_HAND));
        claimed = true;
        if (minecraft != null && minecraft.player != null) {
            ItemStack stack = minecraft.player.getItemInHand(hand);
            CourierMailData.setReplyMode(stack, true);
        }
        showingReply = true;
        clearWidgets();
        init();
    }

    private void sendReply() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < REPLY_LINES; i++) {
            if (i > 0) {
                sb.append('\n');
            }
            sb.append(replyLines[i]);
        }
        byte[] msgBytes = sb.toString().trim().getBytes(StandardCharsets.UTF_8);
        ClientPlayNetworking.send(new CourierMailReplyC2SPacket(hand == InteractionHand.MAIN_HAND, msgBytes, replyItemSlot));
        onClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (showingReply && replyField != null) {
            if (keyCode == GLFW.GLFW_KEY_UP && replyRow > 0) {
                replyRow--;
                replyField.setCursorToEnd();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_DOWN && replyRow < REPLY_LINES - 1) {
                replyRow++;
                replyField.setCursorToEnd();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                if (replyRow < REPLY_LINES - 1) {
                    replyRow++;
                    replyField.setCursorToEnd();
                }
                return true;
            }
            if (replyField.keyPressed(keyCode)) {
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (showingReply && replyField != null) {
            replyField.charTyped(chr);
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
            int trayW = 9 * 20 + 12;
            int sx = slipRect.x() + (slipRect.w() - trayW) / 2 + 6;
            int sy = slipRect.bottom() - 27;
            for (int i = 0; i < 9; i++) {
                int ix = sx + i * 20;
                if (mx >= ix && mx <= ix + 18 && my >= sy && my <= sy + 18) {
                    ItemStack s = minecraft.player.getInventory().getItem(i);
                    if (!s.isEmpty() && !isFiltered(s)) {
                        replyItemSlot = i;
                        showingItems = false;
                    }
                    return true;
                }
            }
        }
        if (btn == 0 && showingReply && slipRect != null && slipRect.contains(mx, my) && replyField != null) {
            int clicked = (int) ((my - (slipRect.y() + 20)) / 15);
            if (clicked >= 0 && clicked < REPLY_LINES) {
                replyRow = clicked;
                replyField.setCursorToEnd();
                return true;
            }
        }
        return super.mouseClicked(mx, my, btn);
    }

    @Override
    public void renderBackground(@NotNull GuiGraphics g, int mouseX, int mouseY, float delta) {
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

            Rect s = slipRect;
            VectorBatch geo = VectorBatch.begin(g);
            geo.fillChamferGradientOctagon(s.x(), s.y(), s.w(), s.h(), 3.0f, PAPER_TOP, PAPER_BOT);
            geo.strokeChamferOctagonRing(s.x(), s.y(), s.w(), s.h(), 3.0f, 1.0f, PAPER_BORDER, PAPER_BORDER, 0xFF6B5334);
            geo.rect(s.x() + 16, s.y() + 5, s.x() + 17, s.bottom() - 5, 0xAA9E4442);
            geo.end();

            if (showingReply) {
                String hdr = TrainHudChrome.cleanPlainText(Component.translatable("screen.noellesroles.courier.reply"));
                NocturnalUiMotion.drawSafeString(g, this.font, hdr, s.x() + 22, s.y() + 6, 0xFF7A5B3A, false);
                for (int i = 0; i < REPLY_LINES; i++) {
                    int ruleY = s.y() + 30 + i * 15;
                    g.fill(s.x() + 21, ruleY, s.right() - 10, ruleY + 1, PAPER_RULE);
                    if (replyRow == i) {
                        NocturnalUiMotion.drawSafeString(g, this.font, "\u25B8", s.x() + 7, ruleY - 9, 0xFF8F3836, false);
                    }
                    String line = SleeperModalChrome.truncatePlain(this.font, replyLines[i], s.w() - 34);
                    NocturnalUiMotion.drawSafeString(
                            g, this.font, line, s.x() + 22, ruleY - 9,
                            replyRow == i ? INK_PRIMARY : INK_MUTED, false
                    );
                }
            } else {
                int drawY = s.y() + 10;
                for (String line : splitMessage(message, 34)) {
                    if (drawY > s.bottom() - 40) {
                        break;
                    }
                    NocturnalUiMotion.drawSafeString(g, this.font, line, s.x() + 22, drawY, INK_PRIMARY, false);
                    drawY += 12;
                }
                g.fill(s.x() + 20, s.bottom() - 34, s.right() - 10, s.bottom() - 33, PAPER_RULE);
                String effKey = switch (effect) {
                    case 1 -> "item.noellesroles.courier_mail.effect.san";
                    case 2 -> "item.noellesroles.courier_mail.effect.speed";
                    case 3 -> "item.noellesroles.courier_mail.effect.disguise";
                    default -> null;
                };
                if (effKey != null) {
                    String effStr = "\u2726 " + TrainHudChrome.cleanPlainText(Component.translatable(effKey));
                    NocturnalUiMotion.drawSafeString(g, this.font, effStr, s.x() + 22, s.bottom() - 28, 0xFF356B45, false);
                }
                if (hasItem) {
                    String name = attachName.isEmpty()
                            ? TrainHudChrome.cleanPlainText(Component.translatable("screen.noellesroles.courier.has_attached"))
                            : attachName;
                    NocturnalUiMotion.drawSafeString(g, this.font, "\u25C6 " + name, s.x() + 22, s.bottom() - 15, INK_MUTED, false);
                }
            }

            super.render(g, mouseX, mouseY, delta);

            if (showingReply && showingItems && minecraft != null && minecraft.player != null) {
                int trayW = 9 * 20 + 12;
                int trayH = 38;
                int tx = s.x() + (s.w() - trayW) / 2;
                int ty = s.bottom() - trayH - 4;
                MinigameUI.panel(g, tx, ty, tx + trayW, ty + trayH, 0, false);
                String pickStr = TrainHudChrome.cleanPlainText(Component.translatable("screen.noellesroles.courier.pick_item"));
                NocturnalUiMotion.drawSafeString(g, this.font, pickStr, tx + 6, ty + 4, SleeperModalChrome.BRASS_HI, true);
                int sx = tx + 6;
                int sy = ty + 15;
                for (int i = 0; i < 9; i++) {
                    int ix = sx + i * 20;
                    boolean sel = (replyItemSlot == i);
                    g.fill(ix, sy, ix + 18, sy + 18, sel ? 0xEE243A68 : 0xCC080D1A);
                    g.renderOutline(ix, sy, 18, 18, sel ? SleeperModalChrome.BRASS_HI : 0x888A6A35);
                    ItemStack st = minecraft.player.getInventory().getItem(i);
                    if (!st.isEmpty() && !isFiltered(st)) {
                        g.renderItem(st, ix + 1, sy + 1);
                        g.renderItemDecorations(font, st, ix + 1, sy + 1);
                    }
                }
            }
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }

    private static List<String> splitMessage(String msg, int len) {
        List<String> lines = new ArrayList<>();
        if (msg == null) {
            return List.of("");
        }
        for (String part : msg.split("\n")) {
            if (part.isEmpty()) {
                lines.add("");
                continue;
            }
            for (int i = 0; i < part.length(); i += len) {
                lines.add(part.substring(i, Math.min(i + len, part.length())));
            }
        }
        return lines.isEmpty() ? List.of("") : lines;
    }

    private boolean isFiltered(ItemStack stack) {
        if (stack.isEmpty()) {
            return true;
        }
        if (stack.getItem() instanceof CourierMailItem) {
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
