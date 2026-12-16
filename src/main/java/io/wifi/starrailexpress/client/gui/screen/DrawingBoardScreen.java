// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.SleeperButton;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.content.item.DrawingBoardItem;
import io.wifi.starrailexpress.network.DrawingBoardPayload;
import io.wifi.starrailexpress.util.DrawingBoardRecognizer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

@Environment(EnvType.CLIENT)
public class DrawingBoardScreen extends Screen {
    private static final int CANVAS_SIZE = 16;
    private static final int HEADER_H = 24;
    private static final int COLORS_PER_ROW = 4;

    protected final byte[][] canvas = new byte[CANVAS_SIZE][CANVAS_SIZE];
    protected int selectedColor = 0;
    protected int selectedTool = 0;
    protected ItemStack boardStack;

    private static final int[] PALETTE = {
            0xFF000000, 0xFFFFFFFF, 0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFF00, 0xFFFF00FF, 0xFF00FFFF,
            0xFFFF8000, 0xFF8000FF, 0xFF808080, 0xFFC0C0C0, 0xFF800000, 0xFF008000, 0xFF000080, 0xFF804000,
    };
    private static final int BACKGROUND_WHITE = 16;
    private static final int BACKGROUND_WHITE_COLOR = 0xFFFFFFFF;

    private int pixelSize = 12;
    private int canvasPixelSize = CANVAS_SIZE * 12;
    private int colorButtonSize = 18;
    private int panelX, panelY, panelW, panelH;
    private int canvasX, canvasY;
    protected int colorPanelX, colorPanelY;

    private Button btnClear;
    protected Button btnGenerate;
    private Button btnBrush;
    private Button btnEraser;
    protected Button btnClose;

    private boolean isDrawing = false;
    private int lastRecognizeResult = DrawingBoardRecognizer.UNKNOWN;
    private String lastRecognizeMessage = "";
    private String lastHint = "";
    private double lastSimilarityPercent = 0.0;
    private static final int FALLBACK_THRESHOLD = 4;
    private int consecutiveSameCategoryCount = 0;
    private int lastClosestCategory = DrawingBoardRecognizer.UNKNOWN;
    private boolean canvasModifiedSinceLastRecognize = false;
    private int displayClosestCategory = DrawingBoardRecognizer.UNKNOWN;

    public DrawingBoardScreen() {
        super(Component.translatable("starrailexpress.drawing_board.title"));
        for (int y = 0; y < CANVAS_SIZE; y++) {
            for (int x = 0; x < CANVAS_SIZE; x++) {
                canvas[y][x] = (byte) BACKGROUND_WHITE;
            }
        }
    }

    public DrawingBoardScreen(ItemStack stack) {
        this();
        this.boardStack = stack;
        if (stack != null && stack.getItem() instanceof DrawingBoardItem) {
            byte[][] savedPixels = DrawingBoardItem.getPixelData(stack);
            for (int y = 0; y < CANVAS_SIZE; y++) {
                for (int x = 0; x < CANVAS_SIZE; x++) {
                    canvas[y][x] = savedPixels[y][x];
                }
            }
            this.selectedColor = DrawingBoardItem.getSelectedColor(stack);
        }
    }

    @Override
    public void tick() {
        super.tick();
        var player = Minecraft.getInstance().player;
        if (player != null) {
            ItemStack mainHand = player.getMainHandItem();
            ItemStack offHand = player.getOffhandItem();
            if (!(mainHand.getItem() instanceof DrawingBoardItem) && !(offHand.getItem() instanceof DrawingBoardItem)) {
                this.onClose();
            }
        }
    }

    protected int rightColumnWidth() {
        return this.height <= 295 ? 168 : 182;
    }

    @Override
    protected void init() {
        super.init();
        boolean compact = this.height <= 295 || this.width <= 500;
        this.pixelSize = compact ? 10 : 13;
        this.canvasPixelSize = CANVAS_SIZE * pixelSize;
        this.colorButtonSize = compact ? 15 : 18;

        int rightColW = rightColumnWidth();
        this.panelW = Math.min(this.width - 16, canvasPixelSize + rightColW + 34);
        this.panelH = Math.min(this.height - 24, HEADER_H + canvasPixelSize + (compact ? 42 : 52));
        this.panelX = (this.width - panelW) / 2;
        this.panelY = MinigameUI.solveInstrumentTop(this.height, panelH);

        this.canvasX = panelX + 12;
        this.canvasY = panelY + HEADER_H + 8;
        this.colorPanelX = canvasX + canvasPixelSize + 12;
        this.colorPanelY = canvasY + 12;

        int paletteBlockH = COLORS_PER_ROW * (colorButtonSize + 3);
        int btnY = colorPanelY + paletteBlockH + (compact ? 6 : 10);
        int btnH = compact ? 17 : 19;
        int gapX = 4;
        int halfW = (rightColW - gapX) / 2;

        btnBrush = new SleeperButton(colorPanelX, btnY, halfW, btnH,
                Component.translatable("starrailexpress.drawing_board.brush"), false, b -> {
            selectedTool = 0;
            updateToolButtons();
        });
        addRenderableWidget(btnBrush);

        btnEraser = new SleeperButton(colorPanelX + halfW + gapX, btnY, rightColW - halfW - gapX, btnH,
                Component.translatable("starrailexpress.drawing_board.eraser"), false, b -> {
            selectedTool = 1;
            updateToolButtons();
        });
        addRenderableWidget(btnEraser);

        int row2Y = btnY + btnH + 4;
        btnClear = new SleeperButton(colorPanelX, row2Y, halfW, btnH,
                Component.translatable("starrailexpress.drawing_board.clear"), false, b -> clearCanvas());
        addRenderableWidget(btnClear);

        btnGenerate = new SleeperButton(colorPanelX + halfW + gapX, row2Y, rightColW - halfW - gapX, btnH,
                Component.translatable("starrailexpress.drawing_board.confirm"), true, b -> generateItem());
        addRenderableWidget(btnGenerate);

        int row3Y = row2Y + btnH + 4;
        btnClose = new SleeperButton(colorPanelX, row3Y, rightColW, btnH,
                Component.translatable("starrailexpress.drawing_board.close"), false, b -> onClose());
        addRenderableWidget(btnClose);

        updateToolButtons();
    }

    private void updateToolButtons() {
        btnBrush.setMessage(Component.translatable(selectedTool == 0
                ? "starrailexpress.drawing_board.brush_selected"
                : "starrailexpress.drawing_board.brush"));
        btnEraser.setMessage(Component.translatable(selectedTool == 1
                ? "starrailexpress.drawing_board.eraser_selected"
                : "starrailexpress.drawing_board.eraser"));
    }

    private void clearCanvas() {
        for (int y = 0; y < CANVAS_SIZE; y++) {
            for (int x = 0; x < CANVAS_SIZE; x++) {
                canvas[y][x] = (byte) BACKGROUND_WHITE;
            }
        }
        lastRecognizeResult = DrawingBoardRecognizer.UNKNOWN;
        lastRecognizeMessage = "";
        lastHint = "";
        consecutiveSameCategoryCount = 0;
        lastClosestCategory = DrawingBoardRecognizer.UNKNOWN;
        canvasModifiedSinceLastRecognize = false;
    }

    protected void generateItem() {
        int coloredCount = 0;
        for (int y = 0; y < CANVAS_SIZE; y++) {
            for (int x = 0; x < CANVAS_SIZE; x++) {
                if ((canvas[y][x] & 0xFF) != BACKGROUND_WHITE) {
                    coloredCount++;
                }
            }
        }
        if (coloredCount < 7) {
            lastRecognizeMessage = Component.translatable("starrailexpress.drawing_board.recognize.too_few").getString();
            lastRecognizeResult = DrawingBoardRecognizer.UNKNOWN;
            lastHint = "";
            return;
        }
        DrawingBoardRecognizer.RecognizeResult result = DrawingBoardRecognizer.getInstance().recognizeWithHint(canvas);
        int recognizedCategory = result.category;
        if (recognizedCategory == DrawingBoardRecognizer.UNKNOWN) {
            int closestCategory = result.closestCategory;
            displayClosestCategory = closestCategory;
            if (closestCategory != DrawingBoardRecognizer.UNKNOWN) {
                if (closestCategory == lastClosestCategory && canvasModifiedSinceLastRecognize) {
                    consecutiveSameCategoryCount++;
                    if (consecutiveSameCategoryCount >= FALLBACK_THRESHOLD) {
                        recognizedCategory = closestCategory;
                    }
                } else if (closestCategory != lastClosestCategory) {
                    consecutiveSameCategoryCount = 1;
                    lastClosestCategory = closestCategory;
                    canvasModifiedSinceLastRecognize = false;
                }
            } else {
                consecutiveSameCategoryCount = 0;
                lastClosestCategory = DrawingBoardRecognizer.UNKNOWN;
                canvasModifiedSinceLastRecognize = false;
            }
        } else {
            consecutiveSameCategoryCount = 0;
            lastClosestCategory = DrawingBoardRecognizer.UNKNOWN;
            canvasModifiedSinceLastRecognize = false;
            displayClosestCategory = DrawingBoardRecognizer.UNKNOWN;
        }
        lastRecognizeResult = recognizedCategory;
        lastHint = result.hint;
        lastSimilarityPercent = result.similarity;
        if (recognizedCategory == DrawingBoardRecognizer.UNKNOWN) {
            lastRecognizeMessage = Component.translatable("starrailexpress.drawing_board.recognize.fail").getString();
        } else {
            lastRecognizeMessage = Component.translatable("starrailexpress.drawing_board.recognize.success").getString();
            saveCanvas();
            ClientPlayNetworking.send(new DrawingBoardPayload.DrawBoardRecognizePayload(recognizedCategory));
            onClose();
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
        MinigameUI.drawCloseMicroButton(g, panelX + panelW - 21, panelY + 4, 16, mouseX, mouseY);

        // Brass canvas bezel
        g.fill(canvasX - 2, canvasY - 2, canvasX + canvasPixelSize + 2, canvasY + canvasPixelSize + 2, SleeperModalChrome.BRASS_DIM);
        g.fill(canvasX - 1, canvasY - 1, canvasX + canvasPixelSize + 1, canvasY + canvasPixelSize + 1, 0xFF0A0F1D);

        for (int y = 0; y < CANVAS_SIZE; y++) {
            for (int x = 0; x < CANVAS_SIZE; x++) {
                int colorIndex = canvas[y][x] & 0xFF;
                int color = colorIndex == BACKGROUND_WHITE
                        ? BACKGROUND_WHITE_COLOR
                        : (colorIndex < PALETTE.length ? PALETTE[colorIndex] : 0xFF000000);
                g.fill(canvasX + x * pixelSize, canvasY + y * pixelSize,
                        canvasX + (x + 1) * pixelSize, canvasY + (y + 1) * pixelSize, color);
            }
        }

        int outlineColor = 0xAA6A8FC8;
        for (int y = 0; y < CANVAS_SIZE; y++) {
            for (int x = 0; x < CANVAS_SIZE; x++) {
                if ((canvas[y][x] & 0xFF) != 1) {
                    continue;
                }
                int px = canvasX + x * pixelSize;
                int py = canvasY + y * pixelSize;
                if (y > 0 && (canvas[y - 1][x] & 0xFF) == BACKGROUND_WHITE) {
                    g.fill(px, py, px + pixelSize, py + 1, outlineColor);
                }
                if (y < CANVAS_SIZE - 1 && (canvas[y + 1][x] & 0xFF) == BACKGROUND_WHITE) {
                    g.fill(px, py + pixelSize - 1, px + pixelSize, py + pixelSize, outlineColor);
                }
                if (x > 0 && (canvas[y][x - 1] & 0xFF) == BACKGROUND_WHITE) {
                    g.fill(px, py, px + 1, py + pixelSize, outlineColor);
                }
                if (x < CANVAS_SIZE - 1 && (canvas[y][x + 1] & 0xFF) == BACKGROUND_WHITE) {
                    g.fill(px + pixelSize - 1, py, px + pixelSize, py + pixelSize, outlineColor);
                }
            }
        }

        for (int i = 0; i <= CANVAS_SIZE; i++) {
            int pos = canvasX + i * pixelSize;
            g.fill(pos, canvasY, pos + 1, canvasY + canvasPixelSize, 0x30000000);
            pos = canvasY + i * pixelSize;
            g.fill(canvasX, pos, canvasX + canvasPixelSize, pos + 1, 0x30000000);
        }

        String paletteTitle = TrainHudChrome.cleanPlainText(
                Component.translatable("starrailexpress.drawing_board.color_palette"));
        NocturnalUiMotion.drawSafeString(g, this.font, paletteTitle, colorPanelX, canvasY, SleeperModalChrome.TEXT_CHAMPAGNE, true);

        int pitch = colorButtonSize + 3;
        for (int i = 0; i < PALETTE.length; i++) {
            int row = i / COLORS_PER_ROW;
            int col = i % COLORS_PER_ROW;
            int bx = colorPanelX + col * pitch;
            int by = colorPanelY + row * pitch;
            int bdr = i == selectedColor ? SleeperModalChrome.BRASS_HI : 0xFF47371F;
            g.fill(bx - 1, by - 1, bx + colorButtonSize + 1, by + colorButtonSize + 1, bdr);
            g.fill(bx, by, bx + colorButtonSize, by + colorButtonSize, PALETTE[i]);
        }

        int infoY = canvasY + canvasPixelSize + 5;
        String toolStr = TrainHudChrome.cleanPlainText(Component.translatable("starrailexpress.drawing_board.tool",
                selectedTool == 0
                        ? Component.translatable("starrailexpress.drawing_board.brush").getString()
                        : Component.translatable("starrailexpress.drawing_board.eraser").getString()));
        NocturnalUiMotion.drawSafeString(g, this.font, toolStr, canvasX, infoY, SleeperModalChrome.TEXT_SECONDARY, false);

        if (!lastRecognizeMessage.isEmpty()) {
            int msgCol = lastRecognizeResult != DrawingBoardRecognizer.UNKNOWN ? MinigameUI.GREEN : MinigameUI.RED;
            String combinedMsg = lastRecognizeMessage;
            if (lastRecognizeResult == DrawingBoardRecognizer.UNKNOWN && !lastHint.isEmpty()) {
                String hintText = Component.translatable(lastHint).getString();
                String simText = String.format(" (%.0f%%)", lastSimilarityPercent);
                combinedMsg = combinedMsg + " · " + hintText + simText;
                if (displayClosestCategory != DrawingBoardRecognizer.UNKNOWN) {
                    String catName = Component.translatable(
                            DrawingBoardRecognizer.getClosestCategoryTranslationKey(displayClosestCategory)).getString();
                    combinedMsg = combinedMsg + " [" + catName + "]";
                }
            }
            String fitMsg = SleeperModalChrome.truncatePlain(this.font, combinedMsg, panelW - 24);
            NocturnalUiMotion.drawSafeString(g, this.font, fitMsg, canvasX, infoY + 11, msgCol, false);
        } else {
            String hintStr = SleeperModalChrome.truncatePlain(
                    this.font,
                    TrainHudChrome.cleanPlainText(Component.translatable("starrailexpress.drawing_board.hint")),
                    panelW - 24
            );
            NocturnalUiMotion.drawSafeString(g, this.font, hintStr, canvasX, infoY + 11, SleeperModalChrome.TEXT_MUTED, false);
        }

        super.render(g, mouseX, mouseY, delta);

        int hoverColor = getColorAtMouse(mouseX, mouseY);
        if (hoverColor >= 0) {
            String tip = "#" + String.format("%06X", PALETTE[hoverColor] & 0xFFFFFF);
            g.renderTooltip(this.font, Component.literal(tip), mouseX, mouseY);
        }
    }

    private int getColorAtMouse(int mouseX, int mouseY) {
        int pitch = colorButtonSize + 3;
        if (mouseX >= colorPanelX && mouseX < colorPanelX + COLORS_PER_ROW * pitch
                && mouseY >= colorPanelY && mouseY < colorPanelY + 4 * pitch) {
            int col = (mouseX - colorPanelX) / pitch;
            int row = (mouseY - colorPanelY) / pitch;
            if (row >= 0 && col >= 0 && row < 4 && col < 4) {
                return row * COLORS_PER_ROW + col;
            }
        }
        return -1;
    }

    private int getPixelAtMouse(int mouseX, int mouseY) {
        if (mouseX < canvasX || mouseY < canvasY) {
            return -1;
        }
        int px = (mouseX - canvasX) / pixelSize;
        int py = (mouseY - canvasY) / pixelSize;
        if (px >= 0 && px < CANVAS_SIZE && py >= 0 && py < CANVAS_SIZE) {
            return py * CANVAS_SIZE + px;
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && mouseX >= panelX + panelW - 21 && mouseX < panelX + panelW - 5
                && mouseY >= panelY + 4 && mouseY < panelY + 20) {
            saveCanvas();
            onClose();
            return true;
        }
        int colorIndex = getColorAtMouse((int) mouseX, (int) mouseY);
        if (colorIndex >= 0) {
            selectedColor = colorIndex;
            return true;
        }
        int pixelIndex = getPixelAtMouse((int) mouseX, (int) mouseY);
        if (pixelIndex >= 0) {
            int x = pixelIndex % CANVAS_SIZE;
            int y = pixelIndex / CANVAS_SIZE;
            if (button == 0) {
                canvas[y][x] = (byte) (selectedTool == 0 ? selectedColor : BACKGROUND_WHITE);
                canvasModifiedSinceLastRecognize = true;
                isDrawing = true;
                return true;
            } else if (button == 1) {
                canvas[y][x] = (byte) BACKGROUND_WHITE;
                canvasModifiedSinceLastRecognize = true;
                isDrawing = true;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (isDrawing) {
            isDrawing = false;
            saveCanvas();
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        int pixelIndex = getPixelAtMouse((int) mouseX, (int) mouseY);
        if (pixelIndex >= 0) {
            int x = pixelIndex % CANVAS_SIZE;
            int y = pixelIndex / CANVAS_SIZE;
            if (button == 0) {
                canvas[y][x] = (byte) (selectedTool == 0 ? selectedColor : BACKGROUND_WHITE);
            } else if (button == 1) {
                canvas[y][x] = (byte) BACKGROUND_WHITE;
            }
            canvasModifiedSinceLastRecognize = true;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int delta = (int) verticalAmount;
        if (delta > 0) {
            selectedColor = (selectedColor + 1) % 16;
        } else if (delta < 0) {
            selectedColor = (selectedColor + 15) % 16;
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256) {
            saveCanvas();
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    protected void saveCanvas() {
        if (boardStack != null && boardStack.getItem() instanceof DrawingBoardItem) {
            DrawingBoardItem.savePixelData(boardStack, canvas);
            DrawingBoardItem.setSelectedColor(boardStack, selectedColor);
        }
        byte[] pixels = new byte[256];
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                pixels[y * 16 + x] = canvas[y][x];
            }
        }
        ClientPlayNetworking.send(new DrawingBoardPayload.DrawBoardSavePayload(selectedColor, pixels));
    }

    protected void applyPattern(byte[][] pattern) {
        for (int y = 0; y < CANVAS_SIZE; y++) {
            for (int x = 0; x < CANVAS_SIZE; x++) {
                canvas[y][x] = pattern[y][x];
            }
        }
        canvasModifiedSinceLastRecognize = true;
        lastRecognizeResult = DrawingBoardRecognizer.UNKNOWN;
        lastRecognizeMessage = "";
        lastHint = "";
        consecutiveSameCategoryCount = 0;
        lastClosestCategory = DrawingBoardRecognizer.UNKNOWN;
        saveCanvas();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
