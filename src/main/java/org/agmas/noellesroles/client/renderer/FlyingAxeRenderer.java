// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.renderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.content.entity.FlyingAxeEntity;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
public class FlyingAxeRenderer extends EntityRenderer<FlyingAxeEntity> {
    private static final float SPIN_DEG_PER_TICK = 40.0f;
    private final ItemRenderer itemRenderer;
    public FlyingAxeRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
        this.shadowRadius = 0.0f;
    }
    @Override public void render(FlyingAxeEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
            MultiBufferSource bufferSource, int packedLight) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && player.hasEffect(ModEffects.TIME_STOP)
                && !TimeStopEffect.canMovePlayers.contains(player.getUUID())) { return; }
        poseStack.pushPose();
        float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw - 90.0f));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        float spinTick = entity.isStuck() && entity.getStuckTick() >= 0
                ? entity.getStuckTick()
                : entity.tickCount + partialTick;
        poseStack.mulPose(Axis.ZP.rotationDegrees(spinTick * SPIN_DEG_PER_TICK));
        poseStack.scale(1.4f, 1.4f, 1.4f);
        this.itemRenderer.renderStatic(ModItems.THROWING_AXE.getDefaultInstance(), ItemDisplayContext.FIXED,
                packedLight, OverlayTexture.NO_OVERLAY, poseStack, bufferSource, entity.level(), entity.getId());
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }
    @SuppressWarnings("deprecation")
    @Override public ResourceLocation getTextureLocation(FlyingAxeEntity entity) { return TextureAtlas.LOCATION_BLOCKS; }
}
