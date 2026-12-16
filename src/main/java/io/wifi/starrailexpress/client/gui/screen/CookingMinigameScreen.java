// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class CookingMinigameScreen extends Screen {
    private static final int PAN_WIDTH = 80;
    private static final int FOOD_SIZE = 24;
    private static final int TARGET_COUNT = 5;
    private static final int[] FOOD_BUFF_IDS = {1, 4, -1, 7, 6};
    private static final int[] FOOD_COLORS = {
            MinigameUI.GREEN, MinigameUI.BLUE, MinigameUI.RED, MinigameUI.YELLOW, 0xFFB888E0
    };
    private static final ResourceLocation PAN_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "noellesroles", "textures/gui/cooking/pan.png");

    private final Runnable onSuccess;
    private final Random rng = new Random();
    private ResourceLocation[] foodTextures;
    private float panX;
    private boolean movingLeft, movingRight;
    private final List<FoodItem> foods = new ArrayList<>();
    private int spawnTimer;
    private int targetType;
    private int caughtCount;
    private int spawnCount;
    private int uiTicks;

    public CookingMinigameScreen(BlockPos questPos, Runnable onSuccess) {
        super(Component.translatable("screen.starrailexpress.cooking_minigame"));
        this.onSuccess = onSuccess;
    }

    @Override
    protected void init() {
        super.init();
        panX = (this.width - PAN_WIDTH) / 2f;
        foods.clear();
        caughtCount = 0;
        spawnCount = 0;
        spawnTimer = 30;
        foodTextures = new ResourceLocation[FOOD_BUFF_IDS.length];
        for (int i = 0; i < FOOD_BUFF_IDS.length; i++) {
            foodTextures[i] = ResourceLocation.fromNamespaceAndPath(
                    "noellesroles", "textures/gui/cooking/buff" + FOOD_BUFF_IDS[i] + ".png");
        }
        pickTarget();
    }

    private void pickTarget() {
        targetType = rng.nextInt(foodTextures.length);
    }

    private int panY() {
        return Math.max(80, this.height - 52);
    }

    @Override
    public void tick() {
        super.tick();
        uiTicks++;
        if (foodTextures == null) {
            return;
        }
        if (movingLeft && panX > 12) {
            panX = Math.max(12, panX - 8);
        }
        if (movingRight && panX + PAN_WIDTH < this.width - 12) {
            panX = Math.min(this.width - 12 - PAN_WIDTH, panX + 8);
        }
        if (--spawnTimer <= 0) {
            spawnTimer = 18 + rng.nextInt(25);
            spawnCount++;
            int type = (spawnCount % 5 == 0) ? targetType : rng.nextInt(foodTextures.length);
            foods.add(new FoodItem(30 + rng.nextFloat() * Math.max(40, this.width - 84), -FOOD_SIZE, type));
        }
        for (FoodItem food : foods) {
            food.y += 6.5f;
        }
        List<FoodItem> toRemove = new ArrayList<>();
        int py = panY();
        for (FoodItem food : foods) {
            if (food.y + FOOD_SIZE >= py && food.y + FOOD_SIZE <= py + 20
                    && food.x + FOOD_SIZE > panX && food.x < panX + PAN_WIDTH) {
                if (food.type == targetType) {
                    caughtCount++;
                    if (caughtCount >= TARGET_COUNT) {
                        onSuccess.run();
                        onClose();
                        return;
                    }
                }
                toRemove.add(food);
            } else if (food.y > this.height) {
                toRemove.add(food);
            }
        }
        foods.removeAll(toRemove);
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        MinigameUI.dim(g, this.width, this.height);
        super.render(g, mouseX, mouseY, partialTick);
        if (foodTextures == null) {
            return;
        }

        int cardW = 152;
        int cardH = FOOD_SIZE + 20;
        int cardX = this.width / 2 - cardW / 2;
        int cardY = 8;
        MinigameUI.panel(g, cardX, cardY, cardX + cardW, cardY + cardH, 0, false);

        int iconX = cardX + 10;
        int iconY = cardY + 7;
        MinigameUI.drawWell(g, iconX - 2, iconY - 2, FOOD_SIZE + 4, FOOD_SIZE + 4);
        g.blit(foodTextures[targetType], iconX, iconY, 0, 0, FOOD_SIZE, FOOD_SIZE, FOOD_SIZE, FOOD_SIZE);

        String countStr = TrainHudChrome.cleanPlainText(
                Component.translatable("screen.starrailexpress.cooking_count", caughtCount, TARGET_COUNT));
        NocturnalUiMotion.drawSafeString(
                g, this.font, countStr,
                iconX + FOOD_SIZE + 10, cardY + 8, FOOD_COLORS[targetType], true
        );
        MinigameUI.progressBar(
                g, iconX + FOOD_SIZE + 10, cardY + 22, cardW - FOOD_SIZE - 28, 7,
                caughtCount / (float) TARGET_COUNT, FOOD_COLORS[targetType]
        );

        for (FoodItem food : foods) {
            g.blit(foodTextures[food.type],
                    (int) food.x, (int) food.y, 0, 0, FOOD_SIZE, FOOD_SIZE, FOOD_SIZE, FOOD_SIZE);
        }

        int py = panY();
        float glow = MinigameUI.pulse(uiTicks, 0.18f);
        MinigameUI.roundRect(g, (int) panX, py - 3, (int) panX + PAN_WIDTH, py,
                2, MinigameUI.withAlpha(MinigameUI.BRASS_HI, 0.24f + 0.22f * glow));
        g.blit(PAN_TEXTURE, (int) panX, py, 0, 0, PAN_WIDTH, 14, PAN_WIDTH, 14);

        String hintStr = TrainHudChrome.cleanPlainText(Component.translatable("screen.starrailexpress.cooking_hint"));
        int hintW = this.font.width(hintStr) + 20;
        int hintX = (this.width - hintW) / 2;
        int hintY = this.height - 26;
        MinigameUI.panel(g, hintX, hintY, hintX + hintW, hintY + 16, 0, false);
        NocturnalUiMotion.drawSafeString(
                g, this.font, hintStr,
                this.width / 2 - this.font.width(hintStr) / 2, hintY + 4, MinigameUI.WHITE, true
        );
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_A || keyCode == GLFW.GLFW_KEY_LEFT) {
            movingLeft = true;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_D || keyCode == GLFW.GLFW_KEY_RIGHT) {
            movingRight = true;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_A || keyCode == GLFW.GLFW_KEY_LEFT) {
            movingLeft = false;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_D || keyCode == GLFW.GLFW_KEY_RIGHT) {
            movingRight = false;
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static class FoodItem {
        float x, y;
        int type;

        FoodItem(float x, float y, int type) {
            this.x = x;
            this.y = y;
            this.type = type;
        }
    }
}
