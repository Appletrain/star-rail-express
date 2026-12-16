// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.gui.screen.MinigameUI;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

@Environment(EnvType.CLIENT)
public class DetectiveInspectScreen extends AbstractContainerScreen<DetectiveInspectScreenHandler> {
    private static final int BACKGROUND_WIDTH = 188;
    private static final int BACKGROUND_HEIGHT = 104;

    public DetectiveInspectScreen(DetectiveInspectScreenHandler handler, Inventory inventory, Component title) {
        super(handler, inventory, title);
        this.imageWidth = BACKGROUND_WIDTH;
        this.imageHeight = BACKGROUND_HEIGHT;
        this.titleLabelY = 6;
        this.inventoryLabelY = -9999;
    }

    @Override
    protected void init() {
        super.init();
        this.inventoryLabelY = -9999;
    }

    @Override
    public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
        SleeperModalChrome.drawBackdrop(context, this.width, this.height, 1.0f);
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        this.renderTooltip(context, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float delta, int mouseX, int mouseY) {
        int x = this.leftPos - 6;
        int y = this.topPos - 4;
        int w = this.imageWidth;
        int h = this.imageHeight;
        MinigameUI.panel(g, x, y, x + w, y + h, 20, true);

        for (Slot slot : this.menu.slots) {
            int sx = this.leftPos + slot.x - 1;
            int sy = this.topPos + slot.y - 1;
            g.fill(sx, sy, sx + 18, sy + 18, 0xCC060A14);
            g.renderOutline(sx, sy, 18, 18, 0x888A6A35);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        String titleStr = SleeperModalChrome.truncatePlain(
                this.font, TrainHudChrome.cleanPlainText(this.title), 104);
        NocturnalUiMotion.drawSafeString(g, this.font, titleStr, 4, 2, SleeperModalChrome.TEXT_CHAMPAGNE, true);

        String readOnlyStr = TrainHudChrome.cleanPlainText(
                Component.translatable("screen.noellesroles.detective.read_only"));
        int rw = this.font.width(readOnlyStr);
        NocturnalUiMotion.drawSafeString(
                g, this.font, readOnlyStr, this.imageWidth - rw - 14, 2, SleeperModalChrome.BRASS_HI, false
        );
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.minecraft != null && this.minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
