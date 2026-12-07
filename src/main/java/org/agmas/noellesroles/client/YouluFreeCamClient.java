// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
import com.mojang.blaze3d.platform.InputConstants;
import io.wifi.starrailexpress.client.SREClient;
import net.exmo.sre.camera.client.AdvancedCameraDirector;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.entity.YouluSmokeBallEntity;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.YouluCamPosC2SPacket;
import org.agmas.noellesroles.packet.YouluFreeCamCancelC2SPacket;
@Environment(EnvType.CLIENT)
public final class YouluFreeCamClient {
    private static final double CAM_SPEED = 0.6D;
    private static final double MAX_DISTANCE = 28.0D;
    private static final int REPORT_INTERVAL = 4;
    private static boolean active = false;
    private static Vec3 camPos = Vec3.ZERO;
    private static int reportTimer = 0;
    private static boolean insideSmokeBall = false;
    private YouluFreeCamClient() {
    }
    public static boolean isActive() { return active; }
    public static boolean shouldBlackenFog() {
        Minecraft client = Minecraft.getInstance();
        return insideSmokeBall && client != null && client.player != null && client.player.hasEffect(ModEffects.VISION_FOG);
    }
    public static void enter(Minecraft client) {
        if (client == null) return;
        LocalPlayer player = client.player;
        if (player == null) return;
        active = true;
        camPos = player.getEyePosition();
        reportTimer = 0;
    }
    public static void exit() {
        if (!active) return;
        active = false;
        reportTimer = 0;
        AdvancedCameraDirector.clearFixedOverride();
    }
    public static void reset() {
        exit();
        camPos = Vec3.ZERO;
        reportTimer = 0;
        insideSmokeBall = false;
    }
    public static void tick(Minecraft client) {
        if (client == null) return;
        tickSmokeBallCache(client);
        if (!active) return;
        LocalPlayer player = client.player;
        if (player == null || client.level == null || player.isRemoved() || player.isSpectator()) {
            exit();
            return;
        }
        if (client.screen != null) {
            ClientPlayNetworking.send(new YouluFreeCamCancelC2SPacket());
            exit();
            return;
        }
        moveCamera(client, player);
        Vec3 origin = player.getEyePosition();
        Vec3 offset = camPos.subtract(origin);
        if (offset.length() > MAX_DISTANCE) { camPos = origin.add(offset.normalize().scale(MAX_DISTANCE)); }
        AdvancedCameraDirector.setFixedOverride(camPos, player.getYRot(), Mth.clamp(player.getXRot(), -89.0F, 89.0F), 0.0F);
        if (++reportTimer >= REPORT_INTERVAL) {
            reportTimer = 0;
            ClientPlayNetworking.send(new YouluCamPosC2SPacket(camPos));
        }
    }
    private static void moveCamera(Minecraft client, LocalPlayer player) {
        double speed = isPhysicallyDown(client, client.options.keySprint) ? CAM_SPEED * 2 : CAM_SPEED;
        float yawRad = (float) Math.toRadians(player.getYRot());
        Vec3 forward = new Vec3(-Math.sin(yawRad), 0, Math.cos(yawRad));
        Vec3 right = new Vec3(-forward.z, 0, forward.x);
        Vec3 delta = Vec3.ZERO;
        if (isPhysicallyDown(client, client.options.keyUp)) delta = delta.add(forward);
        if (isPhysicallyDown(client, client.options.keyDown)) delta = delta.subtract(forward);
        if (isPhysicallyDown(client, client.options.keyRight)) delta = delta.add(right);
        if (isPhysicallyDown(client, client.options.keyLeft)) delta = delta.subtract(right);
        if (isPhysicallyDown(client, client.options.keyJump)) delta = delta.add(0, 1, 0);
        if (isPhysicallyDown(client, client.options.keyShift)) delta = delta.add(0, -1, 0);
        if (delta.lengthSqr() > 1.0e-6) { camPos = camPos.add(delta.normalize().scale(speed)); }
    }
    private static boolean isPhysicallyDown(Minecraft client, KeyMapping mapping) {
        InputConstants.Key key = KeyBindingHelper.getBoundKeyOf(mapping);
        if (key == null || key.getType() != InputConstants.Type.KEYSYM || key.getValue() == InputConstants.UNKNOWN.getValue()) {
            return mapping.isDown();
        }
        return InputConstants.isKeyDown(client.getWindow().getWindow(), key.getValue());
    }
    private static void tickSmokeBallCache(Minecraft client) {
        insideSmokeBall = false;
        if (client.player == null || client.level == null) return;
        Vec3 eye = client.player.getEyePosition();
        double scan = 12.0D;
        var box = client.player.getBoundingBox().inflate(scan);
        for (YouluSmokeBallEntity ball : client.level.getEntitiesOfClass(YouluSmokeBallEntity.class, box)) {
            if (ball.contains(eye)) {
                insideSmokeBall = true;
                return;
            }
        }
    }
}
