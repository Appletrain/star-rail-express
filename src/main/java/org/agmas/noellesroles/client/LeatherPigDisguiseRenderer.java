// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.innocence.leather_pig.LeatherPigPlayerComponent;
@Environment(EnvType.CLIENT)
public class LeatherPigDisguiseRenderer {
    private static final Map<UUID, Pig> PIGS = new HashMap<>();
    private static final float HEAD_PIVOT_Y = 0.751F;
    private static final float HEAD_PIVOT_FORWARD = 0.375F;
    private static final float FACE_FORWARD = 0.5F;
    private static final float FACE_HALF = 0.25F;
    private static final float FACE_EPSILON = 0.005F;
    private static final float FACE_HAT_OFFSET = 0.02F;
    private static final float BASE_U0 = 8F / 64F, BASE_U1 = 16F / 64F;
    private static final float BASE_V0 = 8F / 64F, BASE_V1 = 16F / 64F;
    private static final float HAT_U0 = 40F / 64F, HAT_U1 = 48F / 64F;
    private static final float HAT_V0 = 8F / 64F, HAT_V1 = 16F / 64F;
    private static final float SELF_VIEW_CLEARANCE = 0.02F;
    public static void clearCache() {
        for (Pig pig : PIGS.values()) {
            if (pig != null && !pig.isRemoved()) {
                pig.discard();
            }
        }
        PIGS.clear();
    }
    public static boolean shouldDisguise(AbstractClientPlayer player) {
        LeatherPigPlayerComponent component = LeatherPigPlayerComponent.KEY.getNullable(player);
        return component != null && component.isDisguised();
    }
    private static Vec3 pigEyeOffset(AbstractClientPlayer player, float tickDelta) {
        float bodyYaw = Mth.rotLerp(tickDelta, player.yBodyRotO, player.yBodyRot);
        float headYaw = Mth.rotLerp(tickDelta, player.yHeadRotO, player.yHeadRot);
        return forward(bodyYaw).scale(HEAD_PIVOT_FORWARD).add(forward(headYaw).scale(FACE_FORWARD + SELF_VIEW_CLEARANCE));
    }
    private static Vec3 forward(float yawDegrees) {
        float radians = yawDegrees * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(radians), 0.0, Mth.cos(radians));
    }
    public static boolean render(AbstractClientPlayer player, float yaw, float tickDelta,
            PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        Pig pig = getPig(player);
        if (pig == null) { return false; }
        Minecraft minecraft = Minecraft.getInstance();
        boolean firstPersonSelf = minecraft.getCameraEntity() == player && minecraft.options.getCameraType().isFirstPerson();
        if (pig.tickCount != player.tickCount) {
            pig.walkAnimation.update(player.walkAnimation.speed(), 1.0f);
            pig.tickCount = player.tickCount;
        }
        pig.setPos(player.getX(), player.getY(), player.getZ());
        pig.xo = player.xo;
        pig.yo = player.yo;
        pig.zo = player.zo;
        pig.yBodyRot = player.yBodyRot;
        pig.yBodyRotO = player.yBodyRotO;
        pig.yHeadRot = player.yHeadRot;
        pig.yHeadRotO = player.yHeadRotO;
        pig.setXRot(0.0F);
        pig.xRotO = 0.0F;
        pig.setInvisible(player.isInvisible());
        pig.hurtTime = player.hurtTime;
        pig.setCustomName(null);
        pig.setCustomNameVisible(false);
        poseStack.pushPose();
        if (firstPersonSelf) {
            Vec3 offset = pigEyeOffset(player, tickDelta);
            poseStack.translate(-offset.x, 0.0, -offset.z);
        }
        EntityRenderer<? super Pig> renderer = minecraft.getEntityRenderDispatcher().getRenderer(pig);
        renderer.render(pig, yaw, tickDelta, poseStack, bufferSource, packedLight);
        if (!player.isInvisible() && !firstPersonSelf) {
            renderPlayerFace(player, tickDelta, poseStack, bufferSource, packedLight);
        }
        poseStack.popPose();
        return true;
    }
    private static void renderPlayerFace(AbstractClientPlayer player, float tickDelta,
            PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        ResourceLocation skin = player.getSkin().texture();
        float bodyYaw = Mth.rotLerp(tickDelta, player.yBodyRotO, player.yBodyRot);
        float headYaw = Mth.rotLerp(tickDelta, player.yHeadRotO, player.yHeadRot);
        float netHeadYaw = Mth.clamp(Mth.wrapDegrees(headYaw - bodyYaw), -85.0F, 85.0F);
        bodyYaw = headYaw - netHeadYaw;
        if (netHeadYaw * netHeadYaw > 2500.0F) { bodyYaw += netHeadYaw * 0.2F; }
        netHeadYaw = headYaw - bodyYaw;
        poseStack.pushPose();
        poseStack.translate(0.0F, HEAD_PIVOT_Y, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
        poseStack.translate(0.0F, 0.0F, HEAD_PIVOT_FORWARD);
        poseStack.mulPose(Axis.YP.rotationDegrees(-netHeadYaw));
        VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(skin));
        addFaceQuad(consumer, poseStack, FACE_HALF, FACE_FORWARD + FACE_EPSILON, BASE_U0, BASE_V0, BASE_U1, BASE_V1, packedLight);
        if (player.isModelPartShown(PlayerModelPart.HAT)) {
            addFaceQuad(consumer, poseStack, FACE_HALF + FACE_HAT_OFFSET, FACE_FORWARD + FACE_HAT_OFFSET,
                    HAT_U0, HAT_V0, HAT_U1, HAT_V1, packedLight);
        }
        poseStack.popPose();
    }
    private static void addFaceQuad(VertexConsumer consumer, PoseStack poseStack, float half, float zFront,
            float u0, float v0, float u1, float v1, int packedLight) {
        PoseStack.Pose pose = poseStack.last();
        var matrix = pose.pose();
        addVertex(consumer, pose, matrix, -half, half, zFront, u0, v0, packedLight);
        addVertex(consumer, pose, matrix, -half, -half, zFront, u0, v1, packedLight);
        addVertex(consumer, pose, matrix, half, -half, zFront, u1, v1, packedLight);
        addVertex(consumer, pose, matrix, half, half, zFront, u1, v0, packedLight);
    }
    private static void addVertex(VertexConsumer consumer, PoseStack.Pose pose, org.joml.Matrix4f matrix,
            float x, float y, float z, float u, float v, int packedLight) {
        consumer.addVertex(matrix, x, y, z).setColor(255, 255, 255, 255).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(packedLight).setNormal(pose, 0.0F, 0.0F, 1.0F);
    }
    private static Pig getPig(AbstractClientPlayer player) {
        Pig pig = PIGS.get(player.getUUID());
        if (pig == null || pig.level() != player.level()) {
            pig = EntityType.PIG.create(player.level());
            if (pig != null) { PIGS.put(player.getUUID(), pig); }
        }
        return pig;
    }
}
