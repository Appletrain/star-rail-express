// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.gui.screen.MinigameUI;
import io.wifi.starrailexpress.content.item.CocktailItem;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.ModDataComponentTypes;
import org.agmas.noellesroles.init.ModItems;

@Environment(EnvType.CLIENT)
public class ChefStartGameScreen extends Screen {
    private static final int PANEL_W = 264;
    private static final int PANEL_H = 132;
    private static final int HEADER_H = 24;
    private static final int BUTTON_WIDTH = 124;
    private static final int BUTTON_HEIGHT = 22;

    Button btn;
    Component textWidget2;
    boolean hasItem = false;
    private int panelLeft, panelTop;

    public ChefStartGameScreen() {
        super(Component.translatable("screen.noellesroles.chef.title"));
    }

    @Override
    protected void init() {
        super.init();
        hasItem = false;
        panelLeft = (this.width - PANEL_W) / 2;
        panelTop = MinigameUI.solveInstrumentTop(this.height, PANEL_H);

        int buttonX = this.width / 2 - BUTTON_WIDTH / 2;
        int buttonY = panelTop + HEADER_H + 34;

        if (this.minecraft != null && this.minecraft.player != null
                && SREItemUtils.countItem(this.minecraft.player, ModItems.FOOD_STUFF) >= 2
                && SREItemUtils.countItem(this.minecraft.player, food -> {
                    if (food.getItem() instanceof CocktailItem) {
                        return false;
                    }
                    if (food.has(ModDataComponentTypes.COOKED)) {
                        return false;
                    }
                    return food.has(DataComponents.FOOD);
                }) >= 1) {
            hasItem = true;
        }

        btn = new MinigameUI.BrassButton(
                buttonX, buttonY, BUTTON_WIDTH, BUTTON_HEIGHT,
                Component.translatable("screen.noellesroles.chef.start"),
                true, null,
                bbtn -> {
                    if (hasItem && this.minecraft != null) {
                        this.minecraft.setScreen(new CookingGameScreen());
                    }
                }
        );
        textWidget2 = Component.translatable("screen.noellesroles.chef.not_enough_food_stuff");
        if (!hasItem) {
            btn.active = false;
            btn.setTooltip(Tooltip.create(textWidget2));
        }
        this.addRenderableWidget(btn);
    }

    @Override
    public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        MinigameUI.dim(g, this.width, this.height);
        MinigameUI.panel(g, panelLeft, panelTop, panelLeft + PANEL_W, panelTop + PANEL_H, HEADER_H);
        MinigameUI.drawHeaderTitle(g, this.font, this.title, panelLeft, panelTop, PANEL_W, HEADER_H);
        MinigameUI.drawCloseMicroButton(g, panelLeft + PANEL_W - 21, panelTop + 4, 16, mouseX, mouseY);

        super.render(g, mouseX, mouseY, delta);

        if (!hasItem && textWidget2 != null) {
            String warn = SleeperModalChrome.truncatePlain(
                    this.font, TrainHudChrome.cleanPlainText(textWidget2), PANEL_W - 28);
            NocturnalUiMotion.drawSafeString(
                    g, this.font, warn,
                    this.width / 2 - this.font.width(warn) / 2,
                    panelTop + PANEL_H - 26,
                    SleeperModalChrome.TEXT_DANGER_SOFT, false
            );
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && mouseX >= panelLeft + PANEL_W - 21 && mouseX < panelLeft + PANEL_W - 5
                && mouseY >= panelTop + 4 && mouseY < panelTop + 20) {
            onClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
