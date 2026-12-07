// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
import io.wifi.starrailexpress.event.AllowOtherCameraType;
import net.exmo.sre.camera.client.AdvancedCameraDirector;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModEffects;
public final class TwoDimensionalCameraClientHandle {
    public static final int TOP_VIEW_AMPLIFIER = 4;
    private static final double DEFAULT_CAMERA_DISTANCE = 28.0D;
    private static final double CAMERA_HEIGHT = 6.0D;
    private static final double TOP_CAMERA_HEIGHT = 34.0D;
    private static final float CAMERA_FOV = 35.0F;
    private static volatile boolean active;
    private static volatile Vec3 listenerPosition;
    private static volatile float cameraYaw;
    private static volatile boolean topView;
    private static volatile Vec3 cameraPosition;
    private static boolean ownsOverride;
    private TwoDimensionalCameraClientHandle() {
    }
    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(TwoDimensionalCameraClientHandle::tick);
        AllowOtherCameraType.EVENT.register((original, localPlayer) -> {
            if (isLocalTwoDimensionalActive(localPlayer)) { return AllowOtherCameraType.ReturnCameraType.THIRD_PERSON_BACK; }
            return AllowOtherCameraType.ReturnCameraType.NO_CHANGE;
        });
    }
    private static void tick(Minecraft client) {
        LocalPlayer player = client.player;
        if (player == null || client.level == null) {
            deactivate();
            releaseOverride();
            return;
        }
        MobEffectInstance effect = player.getEffect(ModEffects.TWO_DIMENSIONAL_CAMERA);
        if (effect == null) {
            deactivate();
            releaseOverride();
            return;
        }
        active = true;
        topView = effect.getAmplifier() == TOP_VIEW_AMPLIFIER;
        listenerPosition = player.getEyePosition(1.0F);
        Vec3 lookAt = player.getEyePosition(1.0F).add(0.0D, 0.5D, 0.0D);
        Vec3 cameraPos = cameraPosition(lookAt, effect.getAmplifier(), cameraDistance(player));
        cameraPosition = cameraPos;
        Vec3 delta = lookAt.subtract(cameraPos);
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        float yaw = (float) (Math.atan2(delta.z, delta.x) * Mth.RAD_TO_DEG) - 90.0F;
        float pitch = (float) (-(Math.atan2(delta.y, horizontal) * Mth.RAD_TO_DEG));
        cameraYaw = yaw;
        AdvancedCameraDirector.setFixedOverride(cameraPos, yaw, pitch, CAMERA_FOV);
        ownsOverride = true;
    }
    private static void deactivate() {
        active = false;
        topView = false;
        listenerPosition = null;
        cameraPosition = null;
    }
    private static void releaseOverride() {
        if (ownsOverride) {
            ownsOverride = false;
            AdvancedCameraDirector.clearFixedOverride();
        }
    }
    private static boolean isLocalTwoDimensionalActive(LocalPlayer localPlayer) {
        return localPlayer != null && localPlayer.hasEffect(ModEffects.TWO_DIMENSIONAL_CAMERA);
    }
    private static double cameraDistance(LocalPlayer player) {
        MobEffectInstance distanceEffect = player.getEffect(ModEffects.TWO_DIMENSIONAL_CAMERA_DISTANCE);
        if (distanceEffect == null) { return DEFAULT_CAMERA_DISTANCE; }
        return ModEffects.getTwoDimensionalCameraDistance(distanceEffect.getAmplifier());
    }
    private static Vec3 cameraPosition(Vec3 lookAt, int amplifier, double cameraDistance) {
        if (amplifier == TOP_VIEW_AMPLIFIER) {
            double height = Math.max(CAMERA_HEIGHT + 2.0D, cameraDistance + (TOP_CAMERA_HEIGHT - DEFAULT_CAMERA_DISTANCE));
            return lookAt.add(0.0D, height, 0.0D);
        }
        if (amplifier >= 5) { return lookAt.add(sideVector(amplifier - 5).scale(cameraDistance)); }
        return lookAt.add(sideVector(amplifier).scale(cameraDistance)).add(0.0D, CAMERA_HEIGHT, 0.0D);
    }
    private static Vec3 sideVector(int amplifier) {
        return switch (Mth.clamp(amplifier, 0, 3)) {
            case 0 -> new Vec3(-1.0D, 0.0D, 0.0D);
            case 1 -> new Vec3(1.0D, 0.0D, 0.0D);
            case 2 -> new Vec3(0.0D, 0.0D, -1.0D);
            default -> new Vec3(0.0D, 0.0D, 1.0D);
        };
    }
    public static boolean isActive() { return active; }
    public static float cameraYaw() { return cameraYaw; }
    public static boolean isTopView() { return active && topView; }
    public static Vec3 cameraPosition() { return active ? cameraPosition : null; }
    public static Vec3 listenerPosition() { return active ? listenerPosition : null; }
}
