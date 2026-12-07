// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.renderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.SREClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.content.block.scene.BreakingBridgeBlock;
import org.agmas.noellesroles.content.block_entity.scene.BreakingBridgeBlockEntity;
import org.jetbrains.annotations.NotNull;
public class BreakingBridgeBlockEntityRenderer implements BlockEntityRenderer<BreakingBridgeBlockEntity> {
    private final BlockRenderDispatcher blockRenderer;
    private static final double MAX_RENDER_DISTANCE_SQ = 64.0 * 64.0;
    private static final double MAX_RENDER_DISTANCE_LQ = 32.0 * 32.0;
    public BreakingBridgeBlockEntityRenderer(BlockEntityRendererProvider.@NotNull Context ctx) {
        ctx.getBlockEntityRenderDispatcher();
        blockRenderer = ctx.getBlockRenderDispatcher();
    }
    private boolean shouldRender(@NotNull BreakingBridgeBlockEntity entity) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || entity.getLevel() == null) { return false; }
        double distanceSq = player.distanceToSqr(entity.getBlockPos().getX() + 0.5, entity.getBlockPos().getY() + 0.5,
                entity.getBlockPos().getZ() + 0.5);
        if (SREClientConfig.instance().ultraPerfMode) { return distanceSq <= MAX_RENDER_DISTANCE_LQ; }
        return distanceSq <= MAX_RENDER_DISTANCE_SQ;
    }
    @Override public void render(@NotNull BreakingBridgeBlockEntity entity, float tickDelta, PoseStack matrices,
            MultiBufferSource vertexConsumers, int light, int overlay) {
        if (!shouldRender(entity)) { return; }
        int setstage = entity.breakingStage;
        int stage = setstage;
        if (entity.nowTime >= 0 && entity.breakingTime > 0) {
            float percent = (float) entity.nowTime / (float) entity.breakingTime;
            stage = (int) ((float) setstage + percent * (10f - setstage));
        }
        if (stage < 0 || stage > 10) { stage = 0; }
        var blockState = entity.getBlockState();
        if (blockState.getOptionalValue(BreakingBridgeBlock.BROKEN).orElse(false)) { return; }
        BlockState stateToRender = entity.displayState != null ? entity.displayState : blockState;
        if (stateToRender != null) {
            {
                RenderShape renderShape = blockState.getRenderShape();
                switch (renderShape) {
                    case MODEL:
                        blockRenderer.renderSingleBlock(stateToRender, matrices, vertexConsumers, light, overlay);
                        break;
                    default:
                        BakedModel model = blockRenderer.getBlockModel(stateToRender);
                        long seed = stateToRender.getSeed(entity.getBlockPos());
                        for (var renderType : RenderType.chunkBufferLayers())
                            if (ItemBlockRenderTypes.getChunkRenderType(stateToRender) == renderType)
                                blockRenderer.getModelRenderer().tesselateBlock(entity.getLevel(), model, stateToRender,
                                        entity.getBlockPos(), matrices, vertexConsumers.getBuffer(renderType), false,
                                        RandomSource.create(), seed, OverlayTexture.NO_OVERLAY);
                        break;
                }
            }
            {
                if (stage > 0 && stage < 10) {
                    int textureIndex = Math.min(stage, 9);
                    RenderType crack = ModelBakery.DESTROY_TYPES.get(textureIndex);
                    VertexConsumer crackConsumer = vertexConsumers.getBuffer(crack);
                    SheetedDecalTextureGenerator decalBuffer = new SheetedDecalTextureGenerator(crackConsumer, matrices.last(),
                            1.0f);
                    blockRenderer.renderBreakingTexture(stateToRender, entity.getBlockPos(), entity.getLevel(), matrices,
                            decalBuffer);
                }
            }
        }
    }
}
