// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.ConfigCompact.ui;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.SleeperButton;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.utils.client.betterrender.OptimizedTextRenderer;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.mixin.SkinManagerAccessor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class ClientUtilScreen extends Screen {
    Screen parent;

    static int WIDE_BUTTON_WIDTH = 256;
    static int SMALL_BUTTON_WIDTH = 126;
    static final int BUTTON_HEIGHT = 18;
    static final int MARGIN = 4;
    static int COLUMN_COUNT = 2;

    private final ModalTransition modalTransition = new ModalTransition();
    private boolean transitionInitialized = false;

    private @Nullable Rect modalRect;
    private @Nullable Rect closeBtnRect;
    private @Nullable Rect subtitleRect;
    private @Nullable Rect trayRect;
    private final List<RowEntry> staggeredRows = new ArrayList<>();

    private record RowEntry(int rowOrder, SleeperButton button) {
    }

    public ClientUtilScreen(Screen parent) {
        super(Component.translatable("screen.starrailexpress.client_utils"));
        this.parent = parent;
    }

    public ModalTransition modalTransition() {
        return modalTransition;
    }

    public void seekModalTransitionForAudit(float normalizedPhase, boolean exiting) {
        SleeperModalChrome.registerActiveTransition(modalTransition);
        modalTransition.seekForAudit(normalizedPhase, exiting);
    }

    private void requestClose() {
        clearFocus();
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
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(parent);
        }
    }

    public final Button openScreenButton(Component component, Supplier<Screen> supplier) {
        return new SleeperButton(0, 0, SMALL_BUTTON_WIDTH, BUTTON_HEIGHT, component, false, button -> {
            Screen scr = supplier.get();
            if (scr != null && scr != this && this.minecraft != null) {
                this.minecraft.setScreen(scr);
            }
        });
    }

    public final Button simpleButton(Component component, Consumer<Button> runner) {
        return new SleeperButton(0, 0, SMALL_BUTTON_WIDTH, BUTTON_HEIGHT, component, false, runner::accept);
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
        staggeredRows.clear();

        boolean compact = this.height <= 290;
        int padX = compact ? 11 : 13;
        int trayInset = 4;
        int rowH = compact ? 18 : 20;
        int rowGap = compact ? 4 : 5;
        int colGap = 4;

        int modalW = Math.min(Math.max(228, this.width - 20), compact ? 278 : 296);
        int trayW = modalW - padX * 2;
        int innerW = trayW - trayInset * 2;
        int halfW = (innerW - colGap) / 2;

        WIDE_BUTTON_WIDTH = innerW;
        SMALL_BUTTON_WIDTH = halfW;
        COLUMN_COUNT = 2;

        int headerGap = compact ? 4 : 6;
        int subtitleH = compact ? 10 : 12;
        int subtitleGap = compact ? 3 : 4;
        int trayPadV = compact ? 5 : 6;
        int contentRows = 2;
        int trayH = trayPadV * 2 + contentRows * rowH + (contentRows - 1) * rowGap;
        int footerGap = compact ? 5 : 6;
        int bottomPad = compact ? 5 : 7;

        int modalH = SleeperModalChrome.HEADER_HEIGHT
                + headerGap + subtitleH + subtitleGap
                + trayH + footerGap + rowH + bottomPad;

        int safeTop = 16;
        int safeBottom = Math.max(safeTop + modalH, this.height - 26);
        int modalX = (this.width - modalW) / 2;
        int modalY = Math.max(8, safeTop + Math.max(0, (safeBottom - safeTop - modalH) / 2));

        this.modalRect = new Rect(modalX, modalY, modalW, modalH);
        this.closeBtnRect = new Rect(modalX + modalW - 22, modalY + 5, 16, 16);

        int yCursor = modalY + SleeperModalChrome.HEADER_HEIGHT + headerGap;
        this.subtitleRect = new Rect(modalX + padX, yCursor, trayW, subtitleH);
        yCursor += subtitleH + subtitleGap;

        this.trayRect = new Rect(modalX + padX, yCursor, trayW, trayH);
        int innerX = trayRect.x() + trayInset;
        int rowY = trayRect.y() + trayPadV;

        // Row 0: Reload Resource Packs (Primary full width)
        SleeperButton reloadBtn = new SleeperButton(
                innerX, rowY, innerW, rowH,
                Component.translatable("screen.starrailexpress.client_utils.reload_resourcepack"),
                true,
                b -> {
                    if (this.minecraft != null) {
                        this.minecraft.reloadResourcePacks();
                    }
                }
        );
        registerRowButton(0, reloadBtn);
        rowY += rowH + rowGap;

        // Row 1: Clear Chat | Clear Online Skin Cache
        SleeperButton clearChatBtn = (SleeperButton) simpleButton(
                Component.translatable("screen.starrailexpress.client_utils.clear_chat"),
                b -> {
                    if (this.minecraft == null || this.minecraft.gui == null || this.minecraft.gui.getChat() == null) {
                        return;
                    }
                    this.minecraft.gui.getChat().clearMessages(false);
                }
        );
        placeButton(clearChatBtn, innerX, rowY, halfW, rowH);
        registerRowButton(1, clearChatBtn);

        SleeperButton clearSkinsBtn = (SleeperButton) simpleButton(
                Component.translatable("screen.starrailexpress.client_utils.clear_skins"),
                b -> {
                    var client = this.minecraft;
                    if (client == null || client.player == null) {
                        return;
                    }
                    SkinManager skinManager = client.getSkinManager();
                    SkinManagerAccessor accessor = (SkinManagerAccessor) skinManager;
                    var cache = accessor.getSkinCache();
                    ArrayList<SkinManager.CacheKey> allKeys = new ArrayList<>(cache.asMap().keySet());
                    for (SkinManager.CacheKey key : allKeys) {
                        cache.invalidate(key);
                    }
                    cache.cleanUp();
                    SRE.LOGGER.info("Skin caches cleared by user.");
                }
        );
        placeButton(clearSkinsBtn, innerX + halfW + colGap, rowY, innerW - halfW - colGap, rowH);
        registerRowButton(1, clearSkinsBtn);

        // Row 2: Back Button
        int actionY = trayRect.bottom() + footerGap;
        int backW = Math.min(trayW, 156);
        int backX = modalX + (modalW - backW) / 2;
        SleeperButton backBtn = new SleeperButton(
                backX, actionY, backW, rowH,
                Component.translatable("gui.back"),
                false,
                b -> requestClose()
        );
        registerRowButton(2, backBtn);
    }

    private static void placeButton(Button btn, int x, int y, int w, int h) {
        btn.setX(x);
        btn.setY(y);
        btn.setWidth(w);
        btn.setHeight(h);
    }

    private void registerRowButton(int rowOrder, SleeperButton btn) {
        this.addWidget(btn);
        this.staggeredRows.add(new RowEntry(rowOrder, btn));
    }

    @Override
    public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
        // Suppress vanilla 1.21 Gaussian blur; anti-banding dithered backdrop is drawn in render()
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long now = Util.getMillis();
        modalTransition.update(now, SleeperModalChrome.isLowMotion());
        if (modalTransition.isCloseCompleted()) {
            return;
        }
        SleeperModalChrome.drawBackdrop(g, this.width, this.height, modalTransition);
        if (modalRect == null || closeBtnRect == null || trayRect == null) {
            return;
        }

        SleeperModalChrome.beginModalContent(g, modalTransition);
        try {
            SleeperModalChrome.drawModalFrame(
                    g, this.font, modalRect, closeBtnRect, this.title, parent != null, mouseX, mouseY);

            if (subtitleRect != null) {
                String sub = SleeperModalChrome.truncatePlain(
                        this.font,
                        TrainHudChrome.cleanPlainText(Component.translatable("screen.starrailexpress.client_utils.subtitle")),
                        subtitleRect.w() - 6);
                NocturnalUiMotion.drawSafeString(
                        g, this.font, sub,
                        subtitleRect.x() + (subtitleRect.w() - this.font.width(sub)) / 2,
                        subtitleRect.y() + 1,
                        SleeperModalChrome.TEXT_SECONDARY, false);
            }

            SleeperModalChrome.drawRecessedTray(g, trayRect);

            for (RowEntry entry : staggeredRows) {
                SleeperModalChrome.renderStaggeredCard(g, modalTransition, entry.rowOrder(),
                        () -> entry.button().render(g, mouseX, mouseY, delta));
            }
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int btn) {
        if (btn == 0 && closeBtnRect != null && closeBtnRect.contains(mx, my)) {
            requestClose();
            return true;
        }
        if (modalTransition.isClosing()) {
            return true;
        }
        return super.mouseClicked(mx, my, btn);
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
        if (modalTransition.isClosing()) {
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
