// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.renderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import org.agmas.noellesroles.content.entity.TrapperNetEntity;
public class TrapperNetEntityRenderer extends EntityRenderer<TrapperNetEntity> {
    private final BlockRenderDispatcher blockRenderer;
    public TrapperNetEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.blockRenderer = context.getBlockRenderDispatcher();
        this.shadowRadius = 0.2f;
    }
    @Override public void render(TrapperNetEntity entity, float yaw, float tickDelta, PoseStack matrices,
            MultiBufferSource vertexConsumers, int light) {
        matrices.pushPose();
        if (entity.isLanded()) {
            matrices.scale(1.8f, 1.0f, 1.8f);
            matrices.translate(-0.5, 0.0, -0.5);
        } else {
            matrices.translate(0.0, 0.25, 0.0);
            matrices.mulPose(Axis.YP.rotationDegrees((entity.tickCount + tickDelta) * 20.0f));
            matrices.translate(-0.5, -0.25, -0.5);
        }
        blockRenderer.renderSingleBlock(Blocks.COBWEB.defaultBlockState(), matrices, vertexConsumers,
                light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        matrices.popPose();
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }
    @Override public ResourceLocation getTextureLocation(TrapperNetEntity entity) { return TextureAtlas.LOCATION_BLOCKS; }
}
