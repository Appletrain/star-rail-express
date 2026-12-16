// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.client.commandmacro.CommandMacroExecutor;
import io.wifi.starrailexpress.client.commandmacro.CommandMacroStorage;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.SleeperButton;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 「列车长快捷指令脚本调度匣 (Trainmaster Command Macro Console)」
 *
 * <p>升级至 {@link SleeperModalChrome} 午夜摩洛哥深蓝皮革 + 双层 45° 拉丝黄铜切角外框与
 * {@link SleeperButton}，根除原版灰石按钮、二次模糊与 {@code 480x270} 右侧裁切溢出。</p>
 */
public class CommandMacroScreen extends Screen {
    private static final int ROW_STEP = 22;

    private final List<CommandMacroStorage.MacroScript> scripts;
    private final ModalTransition modalTransition = SleeperModalChrome.newModalTransition();
    private String selectedGroup = "全部";
    private int pageOffset = 0;

    private Rect panelRect;
    private Rect closeBtnRect;
    private Rect trayRect;

    public CommandMacroScreen() {
        super(Component.literal("快捷指令脚本"));
        this.scripts = CommandMacroStorage.load();
    }

    private void computeLayout() {
        boolean compact = this.height <= 285 || this.width <= 500;
        int safeTop = compact ? 6 : 14;
        int safeBottom = Math.max(safeTop + 194, this.height - (compact ? 24 : 28));
        int panelW = Math.min(compact ? 436 : 468, Math.max(320, this.width - 16));
        int panelH = Math.min(compact ? 236 : 288, safeBottom - safeTop);
        int panelX = (this.width - panelW) / 2;
        int panelY = safeTop + Math.max(0, (safeBottom - safeTop - panelH) / 2);

        this.panelRect = new Rect(panelX, panelY, panelW, panelH);
        this.closeBtnRect = new Rect(panelX + panelW - 22, panelY + 5, 16, 16);
        int padX = 12;
        int trayTop = panelY + SleeperModalChrome.HEADER_HEIGHT + 28;
        this.trayRect = new Rect(panelX + padX, trayTop, panelW - padX * 2, Math.max(88, panelH - (trayTop - panelY) - 12));
    }

    @Override
    protected void init() {
        super.init();
        this.clearWidgets();
        computeLayout();

        Set<String> groupSet = new LinkedHashSet<>();
        groupSet.add("全部");
        for (CommandMacroStorage.MacroScript script : scripts) {
            groupSet.add(script.group == null || script.group.isBlank() ? "默认分组" : script.group);
        }
        List<String> groups = new ArrayList<>(groupSet);
        if (!groups.contains(selectedGroup)) {
            selectedGroup = "全部";
        }

        int barY = panelRect.y() + SleeperModalChrome.HEADER_HEIGHT + 5;
        int groupBtnW = Math.min(176, trayRect.w() - 104);
        addRenderableWidget(new SleeperButton(
                trayRect.x(), barY, groupBtnW, 18,
                Component.literal("分组: " + selectedGroup),
                false, b -> {
                    int idx = (groups.indexOf(selectedGroup) + 1) % groups.size();
                    selectedGroup = groups.get(idx);
                    pageOffset = 0;
                    init();
                }
        ));

        addRenderableWidget(new SleeperButton(
                trayRect.right() - 92, barY, 92, 18,
                Component.literal("+ 新建脚本"),
                true, b -> {
                    CommandMacroStorage.MacroScript script = CommandMacroStorage.createDefaultScript();
                    scripts.add(script);
                    CommandMacroStorage.save(scripts);
                    if (this.minecraft != null) {
                        this.minecraft.setScreen(new CommandMacroEditorScreen(this, scripts, script));
                    }
                }
        ));

        List<CommandMacroStorage.MacroScript> filtered = filteredScripts();
        int maxRows = Math.max(1, (trayRect.h() - 12) / ROW_STEP);
        int maxOffset = Math.max(0, filtered.size() - maxRows);
        pageOffset = Mth.clamp(pageOffset, 0, maxOffset);

        int y = trayRect.y() + 6;
        int actionW = 42;
        int gap = 4;
        int mainW = Math.max(110, trayRect.w() - 12 - (actionW * 3 + gap * 3));
        int startX = trayRect.x() + 6;

        for (int i = pageOffset; i < Math.min(filtered.size(), pageOffset + maxRows); i++) {
            CommandMacroStorage.MacroScript script = filtered.get(i);
            int rowY = y;
            String groupTag = (script.group == null || script.group.isBlank()) ? "默认分组" : script.group;
            addRenderableWidget(new SleeperButton(
                    startX, rowY, mainW, 19,
                    Component.literal(script.name + " [" + groupTag + "]"),
                    false, b -> CommandMacroExecutor.execute(script)
            ));
            int editX = startX + mainW + gap;
            addRenderableWidget(new SleeperButton(
                    editX, rowY, actionW, 19,
                    Component.literal("编辑"),
                    false, b -> {
                        if (this.minecraft != null) {
                            this.minecraft.setScreen(new CommandMacroEditorScreen(this, scripts, script));
                        }
                    }
            ));
            int runX = editX + actionW + gap;
            addRenderableWidget(new SleeperButton(
                    runX, rowY, actionW, 19,
                    Component.literal("执行"),
                    true, b -> CommandMacroExecutor.execute(script)
            ));
            int delX = runX + actionW + gap;
            addRenderableWidget(new SleeperButton(
                    delX, rowY, actionW, 19,
                    Component.literal("删除"),
                    false, b -> {
                        scripts.remove(script);
                        CommandMacroStorage.save(scripts);
                        init();
                    }
            ));
            y += ROW_STEP;
        }
    }

    private List<CommandMacroStorage.MacroScript> filteredScripts() {
        return scripts.stream()
                .filter(s -> {
                    String g = (s.group == null || s.group.isBlank()) ? "默认分组" : s.group;
                    return "全部".equals(selectedGroup) || selectedGroup.equals(g);
                })
                .sorted(Comparator.comparing(s -> s.name == null ? "" : s.name))
                .toList();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        List<CommandMacroStorage.MacroScript> filtered = filteredScripts();
        int maxRows = Math.max(1, (trayRect.h() - 12) / ROW_STEP);
        if (filtered.size() > maxRows) {
            int next = Mth.clamp(pageOffset + (scrollY < 0 ? 1 : -1), 0, filtered.size() - maxRows);
            if (next != pageOffset) {
                pageOffset = next;
                init();
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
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

            VectorBatch tray = VectorBatch.begin(g);
            tray.fillChamferGradientOctagon(trayRect.x(), trayRect.y(), trayRect.w(), trayRect.h(),
                    3.0f, 0xD8050912, 0xE6081020);
            tray.strokeChamferOctagonRing(trayRect.x(), trayRect.y(), trayRect.w(), trayRect.h(),
                    3.0f, 1.0f, 0x778A6A35, 0x558A6A35, SleeperModalChrome.BRASS_DARK);
            tray.end();

            if (filteredScripts().isEmpty()) {
                String empty = "当前分组暂无快捷指令脚本";
                NocturnalUiMotion.drawSafeString(
                        g, this.font, empty,
                        trayRect.x() + (trayRect.w() - this.font.width(empty)) / 2,
                        trayRect.y() + (trayRect.h() - 8) / 2,
                        SleeperModalChrome.TEXT_MUTED, false
                );
            }

            super.render(g, mouseX, mouseY, partialTick);
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }
}
