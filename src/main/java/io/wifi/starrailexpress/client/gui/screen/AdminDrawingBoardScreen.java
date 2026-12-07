// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen;
import io.wifi.starrailexpress.content.item.AdminDrawingBoardItem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
@Environment(EnvType.CLIENT)
public class AdminDrawingBoardScreen extends DrawingBoardScreen {
    private Button btnViewTemplates;
    private Button btnExportTemplate;
    public AdminDrawingBoardScreen(ItemStack stack) { super(stack); }
    @Override protected void init() {
        super.init();
        int btnX = colorPanelX;
        int btnY = colorPanelY + (4 * 20) + 20;
        int BUTTON_HEIGHT = 20;
        int BUTTON_WIDTH = 80;
        removeWidget(btnClose);
        if (btnGenerate != null) removeWidget(btnGenerate);
        btnGenerate = Button.builder(Component.translatable("starrailexpress.drawing_board.confirm"), b -> generateItem())
                .bounds(btnX, btnY + (BUTTON_HEIGHT + 5) * 3, BUTTON_WIDTH, BUTTON_HEIGHT).build();
        addRenderableWidget(btnGenerate);
        btnViewTemplates = Button.builder(Component.translatable("starrailexpress.admin_drawing_board.view_templates"), b -> {
            assert minecraft != null;
            minecraft.setScreen(new AdminDrawingBoardPatternScreen(this));
        }).bounds(btnX, btnY + (BUTTON_HEIGHT + 5) * 4, BUTTON_WIDTH, BUTTON_HEIGHT).build();
        addRenderableWidget(btnViewTemplates);
        btnExportTemplate = Button.builder(Component.translatable("starrailexpress.admin_drawing_board.export_template"), b -> {
            exportTemplate();
        }).bounds(btnX, btnY + (BUTTON_HEIGHT + 5) * 5, BUTTON_WIDTH, BUTTON_HEIGHT).build();
        addRenderableWidget(btnExportTemplate);
        btnClose = Button.builder(Component.translatable("starrailexpress.drawing_board.close"), b -> onClose())
                .bounds(btnX, btnY + (BUTTON_HEIGHT + 5) * 6, BUTTON_WIDTH, BUTTON_HEIGHT).build();
        addRenderableWidget(btnClose);
    }
    private byte[][] getCurrentPixels() {
        byte[][] pixels = new byte[16][16];
        for (int y = 0; y < 16; y++) { System.arraycopy(canvas[y], 0, pixels[y], 0, 16); }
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
        assert minecraft != null;
        minecraft.keyboardHandler.setClipboard(patternCode);
        if (minecraft.player != null) {
            net.minecraft.network.chat.Component header = Component
                    .translatable("starrailexpress.admin_drawing_board.template_copied")
                    .withStyle(style -> style.withColor(net.minecraft.network.chat.TextColor.fromRgb(0x00FF00)));
            net.minecraft.network.chat.Component codeComponent = Component.literal(patternCode)
                    .withStyle(style -> style.withColor(net.minecraft.network.chat.TextColor.fromRgb(0xAAAAAA))
                            .withClickEvent(new net.minecraft.network.chat.ClickEvent(
                                    net.minecraft.network.chat.ClickEvent.Action.COPY_TO_CLIPBOARD, patternCode)));
            minecraft.player.displayClientMessage(header, false);
            minecraft.player.displayClientMessage(codeComponent, false);
        }
    }
    @Override public void tick() {
        super.tick();
        var player = Minecraft.getInstance().player;
        if (player != null) {
            ItemStack mainHand = player.getMainHandItem();
            ItemStack offHand = player.getOffhandItem();
            if (!(mainHand.getItem() instanceof AdminDrawingBoardItem) && !(offHand.getItem() instanceof AdminDrawingBoardItem)) {
                this.onClose();
            }
        }
    }
    @Override public boolean isPauseScreen() { return false; }
}
