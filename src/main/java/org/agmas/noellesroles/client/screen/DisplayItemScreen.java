// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;
import org.jspecify.annotations.NonNull;
@Environment(EnvType.CLIENT)
public class DisplayItemScreen extends AbstractPixelScreen {
    public DisplayItemScreen(ItemStack itemStack) { this(itemStack, null); }
    public DisplayItemScreen(ItemStack itemStack, Screen parent) {
        super(Component.empty());
        this.displayItem = itemStack;
        this.parent = parent;
    }
    @Override protected void init() {
        super.init();
        while (itemSize * (pixelSize + 1) < width) { ++pixelSize; }
    }
    @Override public void onClose() {
        if (parent != null && minecraft != null)
            minecraft.setScreen(parent);
        else
            super.onClose();
    }
    @Override public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (button == 0) {
            rotationY += (float) (deltaX * 0.5f);
            rotationX -= (float) (deltaY * 0.5f);
            rotationX = Math.clamp(rotationX, -180f, 360f);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }
    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmound, double verticalAmound) {
        scale *= (verticalAmound > 0) ? 1.1f : 0.9f;
        return true;
    }
    @Override public void render(@NonNull GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
        super.render(guiGraphics, mouseX, mouseY, delta);
        guiGraphics.enableScissor(0, 0, width, height);
        render3DItem(guiGraphics, mouseX, mouseY);
        guiGraphics.disableScissor();
    }
    private void render3DItem(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        PoseStack pose = guiGraphics.pose();
        pose.pushPose();
        pose.translate(centerX, centerY, 100);
        pose.scale(scale, scale, scale);
        pose.mulPose(Axis.XP.rotationDegrees(rotationX));
        pose.mulPose(Axis.YP.rotationDegrees(rotationY));
        setupLighting();
        ItemRenderer itemRenderer = Minecraft.getInstance().getItemRenderer();
        BakedModel model = itemRenderer.getModel(displayItem, null, null, 0);
        pose.pushPose();
        itemRenderer.render(displayItem, ItemDisplayContext.GUI, false, pose, guiGraphics.bufferSource(), 0xF000F0,
                OverlayTexture.NO_OVERLAY, model
        );
        pose.popPose();
        pose.popPose();
    }
    private void setupLighting() {
        RenderSystem.setShaderLights(new Vector3f(-0.2f, 1.0f, -0.3f), new Vector3f(-0.2f, 1.0f, -0.3f)
        );
    }
    private final Screen parent;
    private final ItemStack displayItem;
    private float rotationX = 180f;
    private float rotationY = 0f;
    private float scale = 50.0f;
    private static final int itemSize = 16;
}
