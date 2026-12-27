// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.ConfigCompact.ui;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.SleeperButton;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.util.SREClientUtils;
import io.wifi.utils.client.betterrender.OptimizedTextRenderer;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.noellesroles.client.screen.RoleIntroScreenRegistry;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import pro.fazeclan.river.stupid_express.StupidExpressConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class SettingMenuScreen extends Screen {
    Screen parent;
    boolean isFromPausingScreen = false;
    public boolean showSettings = true;

    static int WIDE_BUTTON_WIDTH = 288;
    static int SMALL_BUTTON_WIDTH = 142;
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

    public record SettingModalGeometry(Rect modal, Rect closeBtn, Rect subtitle, Rect tray, int wideButtonW, int halfButtonW, int rowH) {
    }

    public static SettingModalGeometry solveSettingModalGeometry(int screenW, int screenH) {
        boolean compact = screenH <= 290;
        boolean ultraCompact = screenH < 252;
        int padX = compact ? 10 : 12;
        int trayInset = 4;
        int rowH = ultraCompact ? 16 : (compact ? 18 : 20);
        int rowGap = ultraCompact ? 2 : (compact ? 3 : 4);
        int colGap = 4;

        int modalW = Math.min(Math.max(240, screenW - 20), compact ? 316 : 336);
        int trayW = modalW - padX * 2;
        int innerW = trayW - trayInset * 2;
        int halfW = (innerW - colGap) / 2;

        int headerGap = compact ? 3 : 5;
        int subtitleH = compact ? 10 : 12;
        int subtitleGap = compact ? 3 : 4;
        int trayPadV = compact ? 4 : 6;
        int contentRows = 5;
        int trayH = trayPadV * 2 + contentRows * rowH + (contentRows - 1) * rowGap;
        int footerGap = compact ? 4 : 6;
        int bottomPad = compact ? 5 : 7;

        int modalH = SleeperModalChrome.HEADER_HEIGHT
                + headerGap + subtitleH + subtitleGap
                + trayH + footerGap + rowH + bottomPad;

        int safeTop = ultraCompact ? 8 : 16;
        int safeBottom = Math.max(safeTop + modalH, screenH - (compact ? 24 : 28));
        int modalX = (screenW - modalW) / 2;
        int modalY = Math.max(6, safeTop + Math.max(0, (safeBottom - safeTop - modalH) / 2));

        Rect modal = new Rect(modalX, modalY, modalW, modalH);
        Rect closeBtn = new Rect(modalX + modalW - 22, modalY + 5, 16, 16);
        int yCursor = modalY + SleeperModalChrome.HEADER_HEIGHT + headerGap;
        Rect subtitle = new Rect(modalX + padX, yCursor, trayW, subtitleH);
        yCursor += subtitleH + subtitleGap;
        Rect tray = new Rect(modalX + padX, yCursor, trayW, trayH);
        return new SettingModalGeometry(modal, closeBtn, subtitle, tray, innerW, halfW, rowH);
    }

    public SettingMenuScreen(Screen parent, boolean isFromPausingScreen) {
        this(parent);
        this.isFromPausingScreen = isFromPausingScreen;
    }

    public SettingMenuScreen(Screen parent) {
        super(Component.translatable("screen.starrailexpress.settings"));
        if (this.minecraft == null) {
            this.minecraft = Minecraft.getInstance();
        }
        if (this.minecraft != null && this.minecraft.level != null) {
            if (!this.minecraft.isSingleplayer()) {
                if (!this.minecraft.isLocalServer()) {
                    if (this.minecraft.getCurrentServer() != null) {
                        if (this.minecraft.player != null) {
                            if (!this.minecraft.player.hasPermissions(2)) {
                                showSettings = false;
                            }
                        }
                    }
                }
            }
        }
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

    private SleeperButton createConfigButton(Component label, Supplier<Screen> supplier, boolean restricted) {
        SleeperButton btn = (SleeperButton) openScreenButton(label, supplier);
        if (restricted && !showSettings) {
            btn.active = false;
            btn.setTooltip(Tooltip.create(
                    Component.translatable("screen.starrailexpress.settings.unable").withStyle(ChatFormatting.RED)));
        }
        return btn;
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
        boolean ultraCompact = this.height < 252;
        int padX = compact ? 10 : 12;
        int trayInset = 4;
        int rowGap = ultraCompact ? 2 : (compact ? 3 : 4);
        int colGap = 4;
        int trayPadV = compact ? 4 : 6;
        int footerGap = compact ? 4 : 6;

        SettingModalGeometry geom = solveSettingModalGeometry(this.width, this.height);
        this.modalRect = geom.modal();
        this.closeBtnRect = geom.closeBtn();
        this.subtitleRect = geom.subtitle();
        this.trayRect = geom.tray();

        int innerW = geom.wideButtonW();
        int halfW = geom.halfButtonW();
        int rowH = geom.rowH();

        WIDE_BUTTON_WIDTH = innerW;
        SMALL_BUTTON_WIDTH = halfW;
        COLUMN_COUNT = 2;

        int innerX = trayRect.x() + trayInset;
        int rowY = trayRect.y() + trayPadV;

        // Row 0: Role, Modifier & Item Archive (Full width primary)
        SleeperButton introBtn = new SleeperButton(
                innerX, rowY, innerW, rowH,
                Component.translatable("screen.starrailexpress.settings.introduction"),
                true,
                b -> RoleIntroScreenRegistry.open(this.minecraft, this)
        );
        registerRowButton(0, introBtn);
        rowY += rowH + rowGap;

        // Row 1: Client Settings | Client Utilities
        SleeperButton clientCfgBtn = createConfigButton(
                Component.translatable("screen.starrailexpress.settings.client"),
                () -> SREClientConfig.HANDLER.generateGui().generateScreen(this),
                false
        );
        placeButton(clientCfgBtn, innerX, rowY, halfW, rowH);
        registerRowButton(1, clientCfgBtn);

        SleeperButton clientUtilBtn = createConfigButton(
                Component.translatable("screen.starrailexpress.client_utils"),
                () -> new ClientUtilScreen(this),
                false
        );
        placeButton(clientUtilBtn, innerX + halfW + colGap, rowY, innerW - halfW - colGap, rowH);
        registerRowButton(1, clientUtilBtn);
        rowY += rowH + rowGap;

        // Row 2: StarRailExpress General | NoellesRoles
        SleeperButton tmmBtn = createConfigButton(
                Component.translatable("screen.starrailexpress.settings.tmm"),
                () -> showSettings ? SREConfig.HANDLER.generateGui().generateScreen(this) : null,
                true
        );
        placeButton(tmmBtn, innerX, rowY, halfW, rowH);
        registerRowButton(2, tmmBtn);

        SleeperButton nrBtn = createConfigButton(
                Component.translatable("screen.starrailexpress.settings.noellesroles"),
                () -> showSettings ? NoellesRolesConfig.HANDLER.generateGui().generateScreen(this) : null,
                true
        );
        placeButton(nrBtn, innerX + halfW + colGap, rowY, innerW - halfW - colGap, rowH);
        registerRowButton(2, nrBtn);
        rowY += rowH + rowGap;

        // Row 3: HarpyModLoader | Stupid Express
        SleeperButton hmlBtn = createConfigButton(
                Component.translatable("screen.starrailexpress.settings.harpymodloader"),
                () -> showSettings ? HarpyModLoaderConfig.HANDLER.generateGui().generateScreen(this) : null,
                true
        );
        placeButton(hmlBtn, innerX, rowY, halfW, rowH);
        registerRowButton(3, hmlBtn);

        SleeperButton seBtn = createConfigButton(
                Component.translatable("screen.starrailexpress.settings.stupid_express"),
                () -> showSettings ? StupidExpressConfig.HANDLER.generateGui().generateScreen(this) : null,
                true
        );
        placeButton(seBtn, innerX + halfW + colGap, rowY, innerW - halfW - colGap, rowH);
        registerRowButton(3, seBtn);
        rowY += rowH + rowGap;

        // Row 4: Role & Modifier Enable Manager (Full width)
        SleeperButton roleMgrBtn = createConfigButton(
                Component.translatable("screen.starrailexpress.settings.role_modifier"),
                () -> showSettings ? RoleManageConfigUI.getScreen(this) : null,
                true
        );
        placeButton(roleMgrBtn, innerX, rowY, innerW, rowH);
        registerRowButton(4, roleMgrBtn);

        // Row 5: Footer Return Actions
        int actionY = trayRect.bottom() + footerGap;
        int trayW = trayRect.w();
        int modalX = modalRect.x();
        int modalW = modalRect.w();
        if (isFromPausingScreen && !(parent instanceof PauseScreen)) {
            int actionHalfW = (trayW - colGap) / 2;
            SleeperButton backPauseBtn = new SleeperButton(
                    modalX + padX, actionY, actionHalfW, rowH,
                    Component.translatable("screen.starrailexpress.settings.backpausing"),
                    false,
                    b -> {
                        if (this.minecraft != null) {
                            SREClientUtils.setScreenIgnoreMixins(this.minecraft, new PauseScreen(true));
                        }
                    }
            );
            registerRowButton(5, backPauseBtn);

            SleeperButton backBtn = new SleeperButton(
                    modalX + padX + actionHalfW + colGap, actionY, trayW - actionHalfW - colGap, rowH,
                    Component.translatable("gui.back"),
                    false,
                    b -> requestClose()
            );
            registerRowButton(5, backBtn);
        } else {
            int backW = Math.min(trayW, 172);
            int backX = modalX + (modalW - backW) / 2;
            SleeperButton backBtn = new SleeperButton(
                    backX, actionY, backW, rowH,
                    Component.translatable("gui.back"),
                    false,
                    b -> requestClose()
            );
            registerRowButton(5, backBtn);
        }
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
                        TrainHudChrome.cleanPlainText(Component.translatable("screen.starrailexpress.settings.subtitle")),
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
