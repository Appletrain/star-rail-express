// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.client.gui.SleeperModalChrome.SleeperButton;
import io.wifi.starrailexpress.content.item.AdminDrawingBoardItem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.item.ItemStack;

@Environment(EnvType.CLIENT)
public class AdminDrawingBoardScreen extends DrawingBoardScreen {
    private Button btnViewTemplates;
    private Button btnExportTemplate;

    public AdminDrawingBoardScreen(ItemStack stack) {
        super(stack);
    }

    @Override
    protected void init() {
        super.init();
        boolean compact = this.height <= 295;
        int rightColW = rightColumnWidth();
        int gapX = 4;
        int halfW = (rightColW - gapX) / 2;
        int btnH = compact ? 16 : 18;
        int closeY = btnClose != null ? btnClose.getY() : (colorPanelY + 120);

        if (btnClose != null) {
            removeWidget(btnClose);
        }

        btnViewTemplates = new SleeperButton(
                colorPanelX, closeY, halfW, btnH,
                Component.translatable("starrailexpress.admin_drawing_board.view_templates"),
                false,
                b -> {
                    if (minecraft != null) {
                        minecraft.setScreen(new AdminDrawingBoardPatternScreen(this));
                    }
                }
        );
        addRenderableWidget(btnViewTemplates);

        btnExportTemplate = new SleeperButton(
                colorPanelX + halfW + gapX, closeY, rightColW - halfW - gapX, btnH,
                Component.translatable("starrailexpress.admin_drawing_board.export_template"),
                false,
                b -> exportTemplate()
        );
        addRenderableWidget(btnExportTemplate);

        btnClose = new SleeperButton(
                colorPanelX, closeY + btnH + 3, rightColW, btnH,
                Component.translatable("starrailexpress.drawing_board.close"),
                false,
                b -> onClose()
        );
        addRenderableWidget(btnClose);
    }

    private byte[][] getCurrentPixels() {
        byte[][] pixels = new byte[16][16];
        for (int y = 0; y < 16; y++) {
            System.arraycopy(canvas[y], 0, pixels[y], 0, 16);
        }
        return pixels;
    }

    private void exportTemplate() {
        byte[][] pixels = getCurrentPixels();
        StringBuilder sb = new StringBuilder();
        sb.append("byte[][] p = createEmptyCanvas();\n");
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int color = pixels[y][x] & 0xFF;
                if (color != 16) {
                    sb.append("p[").append(y).append("][").append(x).append("] = ").append(color).append(";\n");
                }
            }
        }
        sb.append("// pattern code end");
        String patternCode = sb.toString();
        if (minecraft == null) {
            return;
        }
        minecraft.keyboardHandler.setClipboard(patternCode);
        if (minecraft.player != null) {
            Component header = Component
                    .translatable("starrailexpress.admin_drawing_board.template_copied")
                    .withStyle(style -> style.withColor(TextColor.fromRgb(MinigameUI.GREEN & 0x00FFFFFF)));
            Component codeComponent = Component.literal(patternCode)
                    .withStyle(style -> style.withColor(TextColor.fromRgb(0xAAAAAA))
                            .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, patternCode)));
            minecraft.player.displayClientMessage(header, false);
            minecraft.player.displayClientMessage(codeComponent, false);
        }
    }

    @Override
    public void tick() {
        super.tick();
        var player = Minecraft.getInstance().player;
        if (player != null) {
            ItemStack mainHand = player.getMainHandItem();
            ItemStack offHand = player.getOffhandItem();
            if (!(mainHand.getItem() instanceof AdminDrawingBoardItem)
                    && !(offHand.getItem() instanceof AdminDrawingBoardItem)) {
                this.onClose();
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
