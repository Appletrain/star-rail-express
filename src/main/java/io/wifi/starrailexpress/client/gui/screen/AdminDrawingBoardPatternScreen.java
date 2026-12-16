// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.SleeperButton;
import io.wifi.starrailexpress.util.DrawingBoardRecognizer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

@Environment(EnvType.CLIENT)
public class AdminDrawingBoardPatternScreen extends Screen {
    private static final int CANVAS_SIZE = 16;
    private static final int HEADER_H = 24;
    private static final int[] PALETTE = {
            0xFF000000, 0xFFFFFFFF, 0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFF00, 0xFFFF00FF, 0xFF00FFFF,
            0xFFFF8000, 0xFF8000FF, 0xFF808080, 0xFFC0C0C0, 0xFF800000, 0xFF008000, 0xFF000080, 0xFF804000,
    };
    private static final int BACKGROUND_WHITE = 16;
    private static final int BACKGROUND_WHITE_COLOR = 0xFFFFFFFF;

    private final AdminDrawingBoardScreen parentScreen;
    private final int[] categories;
    private int scrollOffset = 0;

    private int pixelSize = 5;
    private int previewSize = 80;
    private int colCount = 4;
    private int itemsPerPage = 8;
    private int panelX, panelY, panelW, panelH;

    private Button btnBack;
    private Button btnPrev;
    private Button btnNext;

    public AdminDrawingBoardPatternScreen(AdminDrawingBoardScreen parentScreen) {
        super(Component.translatable("starrailexpress.admin_drawing_board.view_templates"));
        this.parentScreen = parentScreen;
        this.categories = DrawingBoardRecognizer.getInstance().getAvailableCategories();
    }

    @Override
    protected void init() {
        super.init();
        boolean compact = this.height <= 295 || this.width <= 500;
        this.pixelSize = compact ? 4 : 5;
        this.previewSize = CANVAS_SIZE * pixelSize;

        this.panelW = Math.min(this.width - 16, compact ? 448 : 520);
        this.panelH = Math.min(this.height - 24, compact ? 236 : 292);
        this.panelX = (this.width - panelW) / 2;
        this.panelY = MinigameUI.solveInstrumentTop(this.height, panelH);

        int cellW = previewSize + 18;
        int cellH = previewSize + 24;
        this.colCount = Math.max(2, (panelW - 28) / cellW);
        int rowCount = Math.max(1, (panelH - HEADER_H - 36) / cellH);
        this.itemsPerPage = Math.max(1, colCount * rowCount);

        int footerY = panelY + panelH - 25;
        btnBack = new SleeperButton(
                panelX + panelW / 2 - 44, footerY, 88, 18,
                Component.translatable("starrailexpress.admin_drawing_board.back"),
                true,
                b -> {
                    if (minecraft != null) {
                        minecraft.setScreen(parentScreen);
                    }
                }
        );

        btnPrev = new SleeperButton(
                panelX + 14, footerY, 32, 18,
                Component.literal("<"), false,
                b -> {
                    if (scrollOffset > 0) {
                        scrollOffset = Math.max(0, scrollOffset - itemsPerPage);
                        rebuildPatternWidgets();
                    }
                }
        );
        btnNext = new SleeperButton(
                panelX + panelW - 46, footerY, 32, 18,
                Component.literal(">"), false,
                b -> {
                    if (scrollOffset + itemsPerPage < categories.length) {
                        scrollOffset += itemsPerPage;
                        rebuildPatternWidgets();
                    }
                }
        );
        rebuildPatternWidgets();
    }

    private void rebuildPatternWidgets() {
        clearWidgets();
        addRenderableWidget(btnBack);
        if (categories.length > itemsPerPage) {
            btnPrev.active = scrollOffset > 0;
            btnNext.active = scrollOffset + itemsPerPage < categories.length;
            addRenderableWidget(btnPrev);
            addRenderableWidget(btnNext);
        }

        int cellW = previewSize + 18;
        int cellH = previewSize + 24;
        int gridW = colCount * cellW;
        int startX = panelX + (panelW - gridW) / 2;
        int startY = panelY + HEADER_H + 8;

        int count = Math.min(itemsPerPage, Math.max(0, categories.length - scrollOffset));
        for (int i = 0; i < count; i++) {
            int categoryId = categories[scrollOffset + i];
            String name = Component.translatable(DrawingBoardRecognizer.getClosestCategoryTranslationKey(categoryId)).getString();
            int col = i % colCount;
            int row = i / colCount;
            int x = startX + col * cellW + 4;
            int y = startY + row * cellH;
            addRenderableWidget(new SleeperButton(
                    x, y + previewSize + 3, previewSize + 10, 16,
                    Component.literal(name), false,
                    b -> {
                        byte[][] pattern = DrawingBoardRecognizer.getInstance().getPatternForCategory(categoryId);
                        if (pattern != null && parentScreen != null) {
                            parentScreen.applyPattern(pattern);
                            if (minecraft != null) {
                                minecraft.setScreen(parentScreen);
                            }
                        }
                    }
            ));
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        SleeperModalChrome.drawBackdrop(g, this.width, this.height, 1.0f);
        MinigameUI.panel(g, panelX, panelY, panelX + panelW, panelY + panelH, HEADER_H, true);
        MinigameUI.drawHeaderTitle(g, this.font, this.title, panelX, panelY, panelW, HEADER_H);

        int cellW = previewSize + 18;
        int cellH = previewSize + 24;
        int gridW = colCount * cellW;
        int startX = panelX + (panelW - gridW) / 2;
        int startY = panelY + HEADER_H + 8;

        int count = Math.min(itemsPerPage, Math.max(0, categories.length - scrollOffset));
        for (int i = 0; i < count; i++) {
            int categoryId = categories[scrollOffset + i];
            byte[][] pattern = DrawingBoardRecognizer.getInstance().getPatternForCategory(categoryId);
            if (pattern == null) {
                continue;
            }
            int col = i % colCount;
            int row = i / colCount;
            int x = startX + col * cellW + 9;
            int y = startY + row * cellH;
            g.fill(x - 1, y - 1, x + previewSize + 1, y + previewSize + 1, SleeperModalChrome.BRASS_DIM);
            for (int py = 0; py < CANVAS_SIZE; py++) {
                for (int px = 0; px < CANVAS_SIZE; px++) {
                    int colorIndex = pattern[py][px] & 0xFF;
                    int color = colorIndex == BACKGROUND_WHITE
                            ? BACKGROUND_WHITE_COLOR
                            : (colorIndex < PALETTE.length ? PALETTE[colorIndex] : 0xFF000000);
                    g.fill(x + px * pixelSize, y + py * pixelSize,
                            x + (px + 1) * pixelSize, y + (py + 1) * pixelSize, color);
                }
            }
        }

        if (categories.length > itemsPerPage) {
            int currentPage = scrollOffset / itemsPerPage + 1;
            int totalPages = (int) Math.ceil((double) categories.length / itemsPerPage);
            String pageStr = currentPage + " / " + totalPages;
            NocturnalUiMotion.drawSafeString(
                    g, this.font, pageStr,
                    panelX + 54, panelY + panelH - 20,
                    SleeperModalChrome.TEXT_SECONDARY, false
            );
        }

        super.render(g, mouseX, mouseY, delta);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
