// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.renderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import org.agmas.noellesroles.content.entity.YouluAnchorEntity;
import org.agmas.noellesroles.init.ModItems;
@Environment(EnvType.CLIENT)
public class YouluAnchorRenderer extends EntityRenderer<YouluAnchorEntity> {
    private final ItemRenderer itemRenderer;
    public YouluAnchorRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
        this.shadowRadius = 0.0f;
    }
    @Override public void render(YouluAnchorEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !entity.isVisibleTo(client.player)) { return; }
        poseStack.pushPose();
        float floatOffset = (float) Math.sin((entity.tickCount + partialTick) * 0.12) * 0.15f;
        poseStack.translate(0, 0.35 + floatOffset, 0);
        poseStack.mulPose(client.getEntityRenderDispatcher().cameraOrientation());
        float pulse = (float) Math.sin((entity.tickCount + partialTick) * 0.15) * 0.08f + 1.0f;
        float baseScale = 0.5f;
        float finalScale = baseScale * pulse;
        poseStack.scale(finalScale, finalScale, finalScale);
        this.itemRenderer.renderStatic(ModItems.YOULU_ANCHOR.getDefaultInstance(), ItemDisplayContext.FIXED, packedLight,
                OverlayTexture.NO_OVERLAY, poseStack, bufferSource, entity.level(), entity.getId());
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }
    @SuppressWarnings("deprecation")
    @Override public ResourceLocation getTextureLocation(YouluAnchorEntity entity) { return TextureAtlas.LOCATION_BLOCKS; }
}
