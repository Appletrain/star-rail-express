// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.gui.screen.MinigameUI;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;
import org.jspecify.annotations.NonNull;

/**
 * 「证物与藏品三维检视台 (3D Evidence & Artifact Inspection Showcase)」
 *
 * <p>基于 {@link MinigameUI} 暗夜黄铜仪器底座与检视铭牌框封装三维可旋转缩放证物视图。</p>
 */
@Environment(EnvType.CLIENT)
public class DisplayItemScreen extends AbstractPixelScreen {
    private static final int ITEM_SIZE = 16;
    private static final int HEADER_H = 26;

    private final Screen parent;
    private final ItemStack displayItem;
    private float rotationX = 180.0f;
    private float rotationY = 0.0f;
    private float scale = 50.0f;
    private int frameX, frameY, frameW, frameH;

    public DisplayItemScreen(ItemStack itemStack) {
        this(itemStack, null);
    }

    public DisplayItemScreen(ItemStack itemStack, Screen parent) {
        super(itemStack != null && !itemStack.isEmpty() ? itemStack.getHoverName() : Component.empty());
        this.displayItem = itemStack != null ? itemStack : ItemStack.EMPTY;
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        while (ITEM_SIZE * (pixelSize + 1) < width) {
            ++pixelSize;
        }
        boolean compact = this.height <= 285 || this.width <= 500;
        this.frameW = Math.min(compact ? 256 : 300, Math.max(200, this.width - 36));
        this.frameH = Math.min(compact ? 196 : 228, Math.max(156, this.height - 44));
        this.frameX = (this.width - this.frameW) / 2;
        this.frameY = MinigameUI.solveInstrumentTop(this.height, this.frameH);
        this.addRenderableWidget(new MinigameUI.BrassButton(
                frameX + frameW - 22, frameY + 5, 16, 16,
                Component.literal("×"), b -> onClose()
        ));
    }

    @Override
    public void onClose() {
        if (parent != null && minecraft != null) {
            minecraft.setScreen(parent);
        } else {
            super.onClose();
        }
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (button == 0) {
            rotationY += (float) (deltaX * 0.5f);
            rotationX -= (float) (deltaY * 0.5f);
            rotationX = Math.clamp(rotationX, -180f, 360f);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scale = Mth.clamp(scale * ((verticalAmount > 0) ? 1.1f : 0.9f), 16.0f, 140.0f);
        return true;
    }

    @Override
    public void render(@NonNull GuiGraphics g, int mouseX, int mouseY, float delta) {
        MinigameUI.dim(g, width, height);
        MinigameUI.panel(g, frameX, frameY, frameX + frameW, frameY + frameH, HEADER_H);
        int wellX = frameX + 8;
        int wellY = frameY + HEADER_H + 6;
        int wellW = frameW - 16;
        int wellH = frameH - HEADER_H - 14;

        String headerTitle = SleeperModalChrome.truncatePlain(
                this.font,
                TrainHudChrome.cleanPlainText(this.title),
                frameW - 44
        );
        if (!headerTitle.isEmpty()) {
            NocturnalUiMotion.drawSafeString(
                    g, this.font, headerTitle,
                    frameX + 12, frameY + 9,
                    SleeperModalChrome.TEXT_CHAMPAGNE, true
            );
        }

        g.enableScissor(wellX + 2, wellY + 2, wellX + wellW - 2, wellY + wellH - 2);
        try {
            render3DItem(g, wellX + wellW / 2, wellY + wellH / 2);
        } finally {
            g.disableScissor();
        }
        super.render(g, mouseX, mouseY, delta);
    }

    private void render3DItem(GuiGraphics guiGraphics, int cx, int cy) {
        if (displayItem.isEmpty()) {
            return;
        }
        PoseStack pose = guiGraphics.pose();
        pose.pushPose();
        pose.translate(cx, cy, 100);
        pose.scale(scale, scale, scale);
        pose.mulPose(Axis.XP.rotationDegrees(rotationX));
        pose.mulPose(Axis.YP.rotationDegrees(rotationY));
        setupLighting();
        ItemRenderer itemRenderer = Minecraft.getInstance().getItemRenderer();
        BakedModel model = itemRenderer.getModel(displayItem, null, null, 0);
        pose.pushPose();
        itemRenderer.render(displayItem, ItemDisplayContext.GUI, false, pose, guiGraphics.bufferSource(), 0xF000F0,
                OverlayTexture.NO_OVERLAY, model);
        pose.popPose();
        pose.popPose();
        guiGraphics.flush();
    }

    private void setupLighting() {
        RenderSystem.setShaderLights(new Vector3f(-0.2f, 1.0f, -0.3f), new Vector3f(-0.2f, 1.0f, -0.3f));
    }
}
