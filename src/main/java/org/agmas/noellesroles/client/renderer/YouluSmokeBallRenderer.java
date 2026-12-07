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
import org.agmas.noellesroles.content.entity.YouluSmokeBallEntity;
@Environment(EnvType.CLIENT)
public class YouluSmokeBallRenderer extends EntityRenderer<YouluSmokeBallEntity> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("minecraft",
            "textures/block/white_concrete.png");
    private static final int APPEAR_TICKS = 15;
    private static final float DISSIPATION_START = 0.82f;
    private static final float MAX_RADIUS_MULTIPLIER = 2.8f;
    private static final float MAX_Y_OFFSET = 2.0f;
    private static final int[] FADE_TARGET_COLOR = {180, 180, 185};
    private static final float UP_DRIFT_THRESHOLD = 0.35f;
    private static final float INNER_DISSIPATE_SPEED = 1.15f;
    public YouluSmokeBallRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
    }
    @Override public void render(YouluSmokeBallEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
            MultiBufferSource bufferSource, int packedLight) {
        poseStack.pushPose();
        float radius = entity.getRadius();
        float pulse = (float) Math.sin((entity.tickCount + partialTick) * 0.05) * 0.03f + 1.0f;
        float appearProgress = Math.min(1.0f, (entity.tickCount + partialTick) / APPEAR_TICKS);
        float appearAlpha = smoothstep(appearProgress);
        float lifeProgress = entity.tickCount / entity.getMaxLifetime();
        float d = computeDissipationProgress(lifeProgress);
        float radiusMultiplier = 1.0f + (MAX_RADIUS_MULTIPLIER - 1.0f) * d * d;
        float lerp = smoothstep(d);
        int outerR = lerpColor(25, FADE_TARGET_COLOR[0], lerp);
        int outerG = lerpColor(25, FADE_TARGET_COLOR[1], lerp);
        int outerB = lerpColor(30, FADE_TARGET_COLOR[2], lerp);
        float outerAlpha = 170 * (1.0f - lerp) * appearAlpha;
        float yOffset = computeYOffset(d);
        poseStack.translate(0, yOffset, 0);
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
    private static float computeDissipationProgress(float lifeProgress) {
        if (lifeProgress <= DISSIPATION_START) return 0f;
        float d = (lifeProgress - DISSIPATION_START) / (1.0f - DISSIPATION_START);
        return Math.min(1.0f, d);
    }
    private static float smoothstep(float t) { return t * t * (3.0f - 2.0f * t); }
    private static int lerpColor(int from, int to, float t) { return (int) (from + (to - from) * t); }
    private static float computeYOffset(float d) {
        if (d <= UP_DRIFT_THRESHOLD) return 0f;
        float upProgress = (d - UP_DRIFT_THRESHOLD) / (1.0f - UP_DRIFT_THRESHOLD);
        upProgress = Math.min(1.0f, upProgress);
        return MAX_Y_OFFSET * upProgress * upProgress;
    }
    private static int clampAlpha(float alpha) { return Math.max(0, Math.min(255, (int) alpha)); }
    @Override public ResourceLocation getTextureLocation(YouluSmokeBallEntity entity) { return TEXTURE; }
}
