// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.camera.client;
import io.wifi.starrailexpress.contract.client.HudVisibilityGate;
import io.wifi.starrailexpress.content.block.SecurityMonitorBlock;
import net.exmo.sre.camera.AdvancedCameraNode;
import net.exmo.sre.camera.AdvancedCameraSequence;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
public final class AdvancedCameraDirector {
    private static final Logger LOGGER = LoggerFactory.getLogger("SRE-AdvancedCamera");
    private static final float DEFAULT_FOV = 70.0f;
    private static final float BAR_FADE_RATIO = 0.15f;
    private static final int RETURN_FADE_TICKS = 10;
    @Nullable
    private static ActiveSequence active;
    @Nullable
    private static FixedOverride fixedOverride;
    @Nullable
    private static ReturnFade returnFade;
    private AdvancedCameraDirector() {
    }
    public static void play(String json) {
        try {
            start(AdvancedCameraSequence.fromJson(json));
        } catch (RuntimeException e) {
            LOGGER.warn("[AdvancedCamera] 无法解析轨道 JSON: {}", e.getMessage());
        }
    }
    public static void start(AdvancedCameraSequence sequence) {
        if (HudVisibilityGate.suppressed(HudVisibilityGate.Layer.INTRO_CAMERA)) return;
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || sequence.isEmpty()) { return; }
        Vec3 startPos = player.getEyePosition(1.0f);
        Keyframe[] frames = resolveFrames(sequence, startPos, player.getYRot(), player.getXRot());
        CameraType previousType = active != null
                ? active.previousType
                : fixedOverride != null ? fixedOverride.previousType : minecraft.options.getCameraType();
        if (minecraft.options.getCameraType() == CameraType.FIRST_PERSON) {
            minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        active = new ActiveSequence(sequence, frames, previousType);
        returnFade = null;
    }
    public static void clear() {
        if (active == null) { return; }
        ActiveSequence finished = active;
        active = null;
        if (finished.sequence.restore && fixedOverride == null) {
            Minecraft.getInstance().options.setCameraType(finished.previousType);
        }
    }
    public static void setFixedOverride(Vec3 pos, float yaw, float pitch, float fov) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) { return; }
        CameraType previousType = fixedOverride != null
                ? fixedOverride.previousType
                : active != null ? active.previousType : minecraft.options.getCameraType();
        if (minecraft.options.getCameraType() == CameraType.FIRST_PERSON) {
            minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        Pose previousPose = fixedOverride != null
                ? new Pose(fixedOverride.pos, fixedOverride.yaw, fixedOverride.pitch, fixedOverride.fov)
                : new Pose(pos, yaw, pitch, fov);
        fixedOverride = new FixedOverride(previousPose.pos, pos, previousPose.yaw, yaw, previousPose.pitch, pitch,
                previousPose.fov, fov, previousType);
    }
    public static void clearFixedOverride() {
        if (fixedOverride == null) { return; }
        FixedOverride finished = fixedOverride;
        fixedOverride = null;
        if (active == null) { Minecraft.getInstance().options.setCameraType(finished.previousType); }
    }
    private static void finish() {
        boolean fade = active.sequence.blackBars;
        clear();
        if (fade) { returnFade = new ReturnFade(); }
    }
    public static void tick(Minecraft minecraft) {
        if (returnFade != null && ++returnFade.ticks >= RETURN_FADE_TICKS) { returnFade = null; }
        if (minecraft.player == null || minecraft.level == null) { clearFixedOverride(); }
        if (active == null) { return; }
        if (minecraft.player == null || minecraft.level == null) {
            clear();
            return;
        }
        active.ticks++;
        if (!active.sequence.loop && active.ticks >= active.totalTicks) { finish(); }
    }
    public static boolean shouldOverride() {
        return (active != null || fixedOverride != null) && !SecurityMonitorBlock.isInSecurityMode();
    }
    public static boolean shouldHideHudForCamera() { return active != null && !SecurityMonitorBlock.isInSecurityMode(); }
    public static Vec3 getCameraPos(float partialTick) {
        Pose pose = currentPose(partialTick);
        return pose == null ? Vec3.ZERO : pose.pos;
    }
    public static float getYaw(float partialTick) {
        Pose pose = currentPose(partialTick);
        return pose == null ? 0f : pose.yaw;
    }
    public static float getPitch(float partialTick) {
        Pose pose = currentPose(partialTick);
        return pose == null ? 0f : pose.pitch;
    }
    public static float getFovOverride(float partialTick) {
        if ((active == null && fixedOverride == null) || SecurityMonitorBlock.isInSecurityMode()) { return 0f; }
        Pose pose = currentPose(partialTick);
        return pose == null ? 0f : pose.fov;
    }
    private static float time(float partialTick) { return active.ticks + Mth.clamp(partialTick, 0f, 1f); }
    @Nullable
    private static Pose currentPose(float partialTick) {
        if (active != null) { return active.poseAt(time(partialTick)); }
        if (fixedOverride != null) { return fixedOverride.poseAt(partialTick); }
        return null;
    }
    public static void renderOverlay(GuiGraphics guiGraphics) {
        renderReturnFade(guiGraphics);
        if (active == null || !active.sequence.blackBars) { return; }
        float alpha = active.barAlpha(time(0f));
        if (alpha <= 0f) { return; }
        Minecraft minecraft = Minecraft.getInstance();
        int width = minecraft.getWindow().getGuiScaledWidth();
        int height = minecraft.getWindow().getGuiScaledHeight();
        int barHeight = Math.max(18, Math.round(height * 0.11f));
        int color = ((int) (Mth.clamp(alpha, 0f, 1f) * 255f) << 24);
        guiGraphics.fill(0, 0, width, barHeight, color);
        guiGraphics.fill(0, height - barHeight, width, height, color);
    }
    private static void renderReturnFade(GuiGraphics guiGraphics) {
        if (returnFade == null) { return; }
        Minecraft minecraft = Minecraft.getInstance();
        float partialTick = minecraft.getTimer().getGameTimeDeltaPartialTick(false);
        float progress = Mth.clamp((returnFade.ticks + partialTick) / RETURN_FADE_TICKS, 0f, 1f);
        float alpha = 1f - smoothstep(progress);
        if (alpha <= 0f) { return; }
        int width = minecraft.getWindow().getGuiScaledWidth();
        int height = minecraft.getWindow().getGuiScaledHeight();
        int color = ((int) (alpha * 255f) << 24);
        guiGraphics.fill(0, 0, width, height, color);
    }
    private static Keyframe[] resolveFrames(AdvancedCameraSequence sequence, Vec3 startPos, float startYaw, float startPitch) {
        Keyframe[] frames = new Keyframe[sequence.nodes.size()];
        Vec3 prevPos = startPos;
        float prevYaw = startYaw;
        float prevPitch = startPitch;
        int arrival = 0;
        for (int i = 0; i < sequence.nodes.size(); i++) {
            AdvancedCameraNode node = sequence.nodes.get(i);
            Vec3 pos = node.pos != null ? node.pos : prevPos;
            float yaw;
            float pitch;
            if (node.lookAt != null) {
                Vec3 delta = node.lookAt.subtract(pos);
                double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
                yaw = (float) (Math.atan2(delta.z, delta.x) * (180.0D / Math.PI)) - 90.0F;
                pitch = (float) (-(Math.atan2(delta.y, horizontal) * (180.0D / Math.PI)));
            } else {
                yaw = node.yaw != null ? node.yaw : prevYaw;
                pitch = node.pitch != null ? node.pitch : prevPitch;
            }
            arrival += node.durationTicks;
            frames[i] = new Keyframe(pos, yaw, pitch, node.fov, arrival, node.holdTicks);
            arrival += node.holdTicks;
            prevPos = pos;
            prevYaw = yaw;
            prevPitch = pitch;
        }
        return frames;
    }
    private static float smoothstep(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return t * t * (3f - 2f * t);
    }
    private record Keyframe(Vec3 pos, float yaw, float pitch, float fov, int arrivalTick, int holdTicks) {
    }
    private record Pose(Vec3 pos, float yaw, float pitch, float fov) {
    }
    private static final class ReturnFade { int ticks; }
    private record FixedOverride(Vec3 previousPos, Vec3 pos, float previousYaw, float yaw, float previousPitch, float pitch,
                                 float previousFov, float fov, CameraType previousType) {
        Pose poseAt(float partialTick) {
            float alpha = Mth.clamp(partialTick, 0f, 1f);
            Vec3 lerpedPos = new Vec3(Mth.lerp(alpha, previousPos.x, pos.x), Mth.lerp(alpha, previousPos.y, pos.y),
                    Mth.lerp(alpha, previousPos.z, pos.z));
            float lerpedYaw = Mth.rotLerp(alpha, previousYaw, yaw);
            float lerpedPitch = Mth.lerp(alpha, previousPitch, pitch);
            float lerpedFov = Mth.lerp(alpha, previousFov, fov);
            return new Pose(lerpedPos, lerpedYaw, lerpedPitch, lerpedFov);
        }
    }
    private static final class ActiveSequence {
        final AdvancedCameraSequence sequence;
        final Keyframe[] frames;
        final CameraType previousType;
        final int totalTicks;
        int ticks;
        ActiveSequence(AdvancedCameraSequence sequence, Keyframe[] frames, CameraType previousType) {
            this.sequence = sequence;
            this.frames = frames;
            this.previousType = previousType;
            this.totalTicks = Math.max(1, sequence.totalTicks());
        }
        float clampedTime(float t) {
            if (sequence.loop) { return t % totalTicks; }
            return Mth.clamp(t, 0f, totalTicks);
        }
        Pose poseAt(float rawTime) {
            float t = clampedTime(rawTime);
            Keyframe first = frames[0];
            if (t <= first.arrivalTick()) { return new Pose(first.pos(), first.yaw(), first.pitch(), first.fov()); }
            for (int i = 1; i < frames.length; i++) {
                Keyframe to = frames[i];
                Keyframe from = frames[i - 1];
                int departFrom = from.arrivalTick() + from.holdTicks();
                if (t <= departFrom) { return new Pose(from.pos(), from.yaw(), from.pitch(), from.fov()); }
                if (t <= to.arrivalTick()) {
                    int duration = to.arrivalTick() - departFrom;
                    float alpha = duration <= 0 ? 1f : smoothstep((t - departFrom) / (float) duration);
                    return interpolate(from, to, alpha);
                }
            }
            Keyframe last = frames[frames.length - 1];
            return new Pose(last.pos(), last.yaw(), last.pitch(), last.fov());
        }
        private static Pose interpolate(Keyframe from, Keyframe to, float alpha) {
            Vec3 pos = new Vec3(Mth.lerp(alpha, from.pos().x, to.pos().x), Mth.lerp(alpha, from.pos().y, to.pos().y),
                    Mth.lerp(alpha, from.pos().z, to.pos().z));
            float yaw = Mth.rotLerp(alpha, from.yaw(), to.yaw());
            float pitch = Mth.lerp(alpha, from.pitch(), to.pitch());
            float fov;
            if (from.fov() <= 0 && to.fov() <= 0) {
                fov = 0f;
            } else {
                float a = from.fov() > 0 ? from.fov() : DEFAULT_FOV;
                float b = to.fov() > 0 ? to.fov() : DEFAULT_FOV;
                fov = Mth.lerp(alpha, a, b);
            }
            return new Pose(pos, yaw, pitch, fov);
        }
        float barAlpha(float rawTime) {
            float t = clampedTime(rawTime);
            if (sequence.loop) { return 1f; }
            float fade = Math.max(1f, totalTicks * BAR_FADE_RATIO);
            float fadeIn = Mth.clamp(t / fade, 0f, 1f);
            float fadeOut = Mth.clamp((totalTicks - t) / fade, 0f, 1f);
            return Math.min(fadeIn, fadeOut);
        }
    }
}
