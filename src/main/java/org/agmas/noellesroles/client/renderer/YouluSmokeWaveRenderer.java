// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.renderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.content.entity.YouluSmokeWaveEntity;
@Environment(EnvType.CLIENT)
public class YouluSmokeWaveRenderer extends EntityRenderer<YouluSmokeWaveEntity> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("minecraft",
            "textures/block/white_concrete.png");
    private static final int APPEAR_TICKS = 12;
    private static final float DISSIPATION_START = 0.80f;
    private static final float MAX_RADIUS_MULTIPLIER = 2.5f;
    private static final int[] FADE_TARGET_COLOR = {180, 180, 185};
    private static final float INNER_DISSIPATE_SPEED = 1.15f;
    public YouluSmokeWaveRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
    }
    @Override public void render(YouluSmokeWaveEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
            MultiBufferSource bufferSource, int packedLight) {
        poseStack.pushPose();
        float radius = entity.getRadius();
        float pulse = (float) Math.sin((entity.tickCount + partialTick) * 0.05) * 0.03f + 1.0f;
        float appearProgress = Math.min(1.0f, (entity.tickCount + partialTick) / APPEAR_TICKS);
        float appearAlpha = smoothstep(appearProgress);
        float distTraveled = entity.getMaxDistance() - (float) entity.getRemainingDistance();
        float travelProgress = Math.min(1.0f, distTraveled / entity.getMaxDistance());
        float d = computeDissipationProgress(travelProgress);
        float radiusMultiplier = 1.0f + (MAX_RADIUS_MULTIPLIER - 1.0f) * d * d;
        float lerp = smoothstep(d);
        int outerR = lerpColor(25, FADE_TARGET_COLOR[0], lerp);
        int outerG = lerpColor(25, FADE_TARGET_COLOR[1], lerp);
        int outerB = lerpColor(30, FADE_TARGET_COLOR[2], lerp);
        float outerAlpha = 170 * (1.0f - lerp) * appearAlpha;
        VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityTranslucent(TEXTURE));
        SphereRenderHelper.renderSphere(poseStack, consumer, radius * pulse * radiusMultiplier, 14, 28,
                outerR, outerG, outerB, clampAlpha(outerAlpha), packedLight);
        float innerLerp = smoothstep(Math.min(1.0f, d * INNER_DISSIPATE_SPEED));
        int innerR = lerpColor(15, FADE_TARGET_COLOR[0], innerLerp);
        int innerG = lerpColor(15, FADE_TARGET_COLOR[1], innerLerp);
        int innerB = lerpColor(18, FADE_TARGET_COLOR[2], innerLerp);
        float innerAlpha = 220 * (1.0f - innerLerp) * appearAlpha;
        SphereRenderHelper.renderSphere(poseStack, consumer, radius * 0.9f * pulse * radiusMultiplier, 12, 24,
                innerR, innerG, innerB, clampAlpha(innerAlpha), packedLight);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }
    private static float computeDissipationProgress(float travelProgress) {
        if (travelProgress <= DISSIPATION_START) return 0f;
        float d = (travelProgress - DISSIPATION_START) / (1.0f - DISSIPATION_START);
        return Math.min(1.0f, d);
    }
    private static float smoothstep(float t) { return t * t * (3.0f - 2.0f * t); }
    private static int lerpColor(int from, int to, float t) { return (int) (from + (to - from) * t); }
    private static int clampAlpha(float alpha) { return Math.max(0, Math.min(255, (int) alpha)); }
    @Override public ResourceLocation getTextureLocation(YouluSmokeWaveEntity entity) { return TEXTURE; }
}
