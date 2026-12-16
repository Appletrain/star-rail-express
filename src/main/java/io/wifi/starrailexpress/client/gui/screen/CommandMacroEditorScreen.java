// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.client.commandmacro.CommandMacroStorage;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.SleeperButton;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 「快捷指令脚本编辑匣 (Command Macro Script Editor Console)」
 *
 * <p>升级至 {@link SleeperModalChrome} 午夜摩洛哥深蓝皮革 + 双层 45° 拉丝黄铜切角外框与
 * {@link SleeperButton}，完整适配 {@code 480x270} 且零二次模糊。</p>
 */
public class CommandMacroEditorScreen extends Screen {
    private final Screen parent;
    private final List<CommandMacroStorage.MacroScript> scripts;
    private final CommandMacroStorage.MacroScript script;
    private final ModalTransition modalTransition = SleeperModalChrome.newModalTransition();

    private EditBox nameBox;
    private EditBox groupBox;
    private EditBox cmdBox;
    private final List<EditBox> commandBoxes = new ArrayList<>();
    private final List<EditBox> delayBoxes = new ArrayList<>();
    CommandSuggestions commandSuggestions;

    private Rect panelRect;
    private Rect closeBtnRect;
    private Rect trayRect;
    private int topFieldY;
    private int listLabelY;

    public CommandMacroEditorScreen(Screen parent, List<CommandMacroStorage.MacroScript> scripts,
                                    CommandMacroStorage.MacroScript script) {
        super(Component.literal("编辑脚本"));
        this.parent = parent;
        this.scripts = scripts;
        this.script = script;
    }

    private void computeLayout() {
        boolean compact = this.height <= 285 || this.width <= 500;
        int safeTop = compact ? 6 : 14;
        int safeBottom = Math.max(safeTop + 194, this.height - (compact ? 24 : 28));
        int panelW = Math.min(compact ? 436 : 464, Math.max(320, this.width - 16));
        int panelH = Math.min(compact ? 236 : 284, safeBottom - safeTop);
        int panelX = (this.width - panelW) / 2;
        int panelY = safeTop + Math.max(0, (safeBottom - safeTop - panelH) / 2);

        this.panelRect = new Rect(panelX, panelY, panelW, panelH);
        this.closeBtnRect = new Rect(panelX + panelW - 22, panelY + 5, 16, 16);
        int padX = 12;
        this.topFieldY = panelY + SleeperModalChrome.HEADER_HEIGHT + 16;
        this.listLabelY = this.topFieldY + 22;
        int trayTop = this.listLabelY + 11;
        this.trayRect = new Rect(panelX + padX, trayTop, panelW - padX * 2,
                Math.max(66, panelH - (trayTop - panelY) - 32));
    }

    @Override
    protected void init() {
        super.init();
        this.clearWidgets();
        commandBoxes.clear();
        delayBoxes.clear();
        computeLayout();

        int halfW = (trayRect.w() - 8) / 2;
        nameBox = new EditBox(this.font, trayRect.x(), topFieldY, halfW, 18, Component.literal("脚本名"));
        nameBox.setTextColor(SleeperModalChrome.TEXT_CHAMPAGNE);
        nameBox.setValue(script.name == null ? "" : script.name);
        addRenderableWidget(nameBox);

        groupBox = new EditBox(this.font, trayRect.x() + halfW + 8, topFieldY, halfW, 18, Component.literal("分组"));
        groupBox.setTextColor(SleeperModalChrome.TEXT_CHAMPAGNE);
        groupBox.setValue(script.group == null ? "默认分组" : script.group);
        addRenderableWidget(groupBox);

        int delayW = 58;
        int cmdW = Math.max(120, trayRect.w() - 14 - delayW - 6);
        int y = trayRect.y() + 5;
        for (int i = 0; i < Math.max(1, script.commands.size()); i++) {
            if (y + 18 > trayRect.bottom() - 4) {
                break;
            }
            String cmd = i < script.commands.size() ? script.commands.get(i).command : "";
            int delay = i < script.commands.size() ? script.commands.get(i).delayMs : 1000;
            cmdBox = new EditBox(this.font, trayRect.x() + 6, y, cmdW, 17, Component.literal("命令"));
            cmdBox.setMaxLength(20000);
            cmdBox.setTextColor(SleeperModalChrome.TEXT_CHAMPAGNE);
            cmdBox.setValue(cmd == null ? "" : cmd);
            addRenderableWidget(cmdBox);
            commandBoxes.add(cmdBox);

            EditBox delayBox = new EditBox(this.font, trayRect.x() + 6 + cmdW + 6, y, delayW, 17, Component.literal("间隔ms"));
            delayBox.setMaxLength(200000);
            delayBox.setTextColor(SleeperModalChrome.TEXT_CHAMPAGNE);
            delayBox.setValue(String.valueOf(delay));
            addRenderableWidget(delayBox);
            delayBoxes.add(delayBox);
            y += 21;
        }

        int btnY = panelRect.bottom() - 25;
        addRenderableWidget(new SleeperButton(
                trayRect.x(), btnY, 92, 19,
                Component.literal("+ 添加指令"),
                false, b -> {
                    syncBoxesToScript();
                    script.commands.add(new CommandMacroStorage.MacroCommand("", 1000));
                    init();
                }
        ));
        addRenderableWidget(new SleeperButton(
                trayRect.right() - 146, btnY, 70, 19,
                Component.literal("保存"),
                true, b -> {
                    applyChanges();
                    CommandMacroStorage.save(scripts);
                    if (this.minecraft != null) {
                        this.minecraft.setScreen(parent);
                    }
                }
        ));
        addRenderableWidget(new SleeperButton(
                trayRect.right() - 70, btnY, 70, 19,
                Component.literal("取消"),
                false, b -> onClose()
        ));
    }

    private void syncBoxesToScript() {
        if (nameBox != null) {
            script.name = nameBox.getValue();
        }
        if (groupBox != null) {
            script.group = groupBox.getValue();
        }
        for (int i = 0; i < commandBoxes.size(); i++) {
            String cmd = commandBoxes.get(i).getValue();
            int delay = 1000;
            try {
                delay = Integer.parseInt(delayBoxes.get(i).getValue().trim());
            } catch (Exception ignored) {
            }
            if (i < script.commands.size()) {
                script.commands.set(i, new CommandMacroStorage.MacroCommand(cmd, Math.max(0, delay)));
            } else {
                script.commands.add(new CommandMacroStorage.MacroCommand(cmd, Math.max(0, delay)));
            }
        }
    }

    private void applyChanges() {
        script.name = nameBox.getValue().isBlank() ? "未命名脚本" : nameBox.getValue();
        script.group = groupBox.getValue().isBlank() ? "默认分组" : groupBox.getValue();
        script.commands.clear();
        for (int i = 0; i < commandBoxes.size(); i++) {
            String cmd = commandBoxes.get(i).getValue().trim();
            if (cmd.isEmpty()) {
                continue;
            }
            int delay = 0;
            try {
                delay = Integer.parseInt(delayBoxes.get(i).getValue().trim());
            } catch (Exception ignored) {
            }
            script.commands.add(new CommandMacroStorage.MacroCommand(cmd, Math.max(0, delay)));
        }
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(parent);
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
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (panelRect == null) {
            computeLayout();
        }
        long nowMs = Util.getMillis();
        modalTransition.update(nowMs, SleeperModalChrome.isLowMotion());
        SleeperModalChrome.drawBackdrop(g, this.width, this.height, modalTransition);
        SleeperModalChrome.beginModalContent(g, modalTransition);
        try {
            SleeperModalChrome.drawModalFrame(
                    g, this.font, panelRect, closeBtnRect, this.title, false, mouseX, mouseY
            );

            int halfW = (trayRect.w() - 8) / 2;
            NocturnalUiMotion.drawSafeString(g, this.font, "脚本名称", trayRect.x(), topFieldY - 10,
                    SleeperModalChrome.TEXT_SECONDARY, false);
            NocturnalUiMotion.drawSafeString(g, this.font, "分组", trayRect.x() + halfW + 8, topFieldY - 10,
                    SleeperModalChrome.TEXT_SECONDARY, false);
            NocturnalUiMotion.drawSafeString(g, this.font, "命令 (可填 /tp 等)", trayRect.x() + 6, listLabelY,
                    SleeperModalChrome.TEXT_MUTED, false);
            NocturnalUiMotion.drawSafeString(g, this.font, "间隔 ms", trayRect.right() - 62, listLabelY,
                    SleeperModalChrome.TEXT_MUTED, false);

            VectorBatch tray = VectorBatch.begin(g);
            tray.fillChamferGradientOctagon(trayRect.x(), trayRect.y(), trayRect.w(), trayRect.h(),
                    3.0f, 0xD8050912, 0xE6081020);
            tray.strokeChamferOctagonRing(trayRect.x(), trayRect.y(), trayRect.w(), trayRect.h(),
                    3.0f, 1.0f, 0x778A6A35, 0x558A6A35, SleeperModalChrome.BRASS_DARK);
            tray.end();

            super.render(g, mouseX, mouseY, partialTick);
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }
}
