// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
import io.wifi.starrailexpress.api.registry.RoleAssets;
import net.minecraft.resources.ResourceLocation;

import io.wifi.starrailexpress.client.PostProcessor;
import io.wifi.starrailexpress.client.SREClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;

import java.util.function.BooleanSupplier;

@Environment(EnvType.CLIENT)
public class TimeStopShader {
    private static final ResourceLocation INK = ResourceLocation.parse("noellesroles:monokuma_ink");
    private static final ResourceLocation GRAY = ResourceLocation.parse("noellesroles:nostalgist_gray");
    public static TimeStopShader instance = new TimeStopShader();

    /** Maximum clamped per-frame delta in seconds (prevents GC/alt-tab lag jumps). */
    public static final float MAX_FRAME_DELTA_SECONDS = 0.1f;
    /** Black monitor fade-in / fade-out rate in units per second (exact 0.02 per frame at 60 FPS). */
    public static final float BLACK_SCREEN_SPEED_PER_SEC = 1.2f;

    private static final float DEFAULT_FIRST_FRAME_DT = 1.0f / 60.0f;
    private static final float ANIMATION_DURATION = 1.95f;
    private static final float RECOVER_ADVANCE = 1.4f;
    private static final float STOP_TRANSITION_SPEED = 0.4f;
    private static final float INK_FADE_IN_SPEED_PER_SEC = 0.03f * 60.0f;
    private static final float INK_FADE_OUT_SPEED_PER_SEC = 0.05f * 60.0f;
    private static final float REWIND_FADE_IN_SPEED_PER_SEC = 0.08f * 60.0f;
    private static final float REWIND_FADE_OUT_SPEED_PER_SEC = 0.04f * 60.0f;
    private static final float NOSTALGIST_FADE_IN_SPEED_PER_SEC = 0.05f * 60.0f;
    private static final float NOSTALGIST_FADE_OUT_SPEED_PER_SEC = 0.08f * 60.0f;

    private PostProcessor m_post;
    private float timeStopProgress = 0.0f;
    private float stopAmount = 0.0f;
    private float totalTime = 0.0f;
    private float effectStartTime = 0.0f;
    private float blackScreenStrength = 0.0f;
    @SuppressWarnings("unused")
    private boolean hasBlackMonitorEffect = false;
    private float inkStrength = 0.0f;
    private float rewindStrength = 0.0f;
    private float nostalgistGray = 0.0f;
    private boolean lastHasTimeStop = false;
    private int lastDuration = 0;
    private boolean lastHasBlackMonitor = false;
    private long lastFrameNanos = 0L;
    private float currentFrameDtSeconds = DEFAULT_FIRST_FRAME_DT;

    /**
     * Computes real elapsed frame delta in seconds from {@link System#nanoTime()} timestamps,
     * strictly clamped to {@code [0.0f, 0.1f]}.
     */
    public static float computeClampedDeltaSeconds(long prevNanos, long nowNanos) {
        if (prevNanos <= 0L || nowNanos <= prevNanos) {
            return 0.0f;
        }
        float dtSeconds = (nowNanos - prevNanos) * 1.0e-9f;
        if (!Float.isFinite(dtSeconds) || dtSeconds <= 0.0f) {
            return 0.0f;
        }
        return Math.min(MAX_FRAME_DELTA_SECONDS, dtSeconds);
    }

    /**
     * Advances {@code blackScreenStrength} frame-rate-independently at {@code 1.2f / sec}
     * (matching exact {@code 0.02f} per frame at {@code 60 FPS}).
     */
    public static float stepBlackScreenStrength(float current, boolean active, float dtSeconds) {
        float clampedCurrent = Float.isFinite(current) ? Mth.clamp(current, 0.0f, 1.0f) : 0.0f;
        float clampedDt = Float.isFinite(dtSeconds) ? Mth.clamp(dtSeconds, 0.0f, MAX_FRAME_DELTA_SECONDS) : 0.0f;
        float delta = BLACK_SCREEN_SPEED_PER_SEC * clampedDt;
        return active
                ? Math.min(1.0f, clampedCurrent + delta)
                : Math.max(0.0f, clampedCurrent - delta);
    }

    public void initPostProcessor() {
        if (m_post != null) {
            return;
        }
        m_post = new PostProcessor();
        initSanityPostProcess();
    }

    public void resize(int w, int h) {
        if (m_post == null) {
            return;
        }
        m_post.resize(w, h);
    }

    private boolean processPlayer(LocalPlayer player, BooleanSupplier action) {
        return player != null && action.getAsBoolean();
    }

    private void initSanityPostProcess() {
        Minecraft mc = Minecraft.getInstance();
        m_post.addSinglePassEntry("timestop", pass -> processPlayer(mc.player, () -> {
            if (!mc.player.hasEffect(ModEffects.TIME_STOP) && !mc.player.hasEffect(ModEffects.TIME_STOP_FILTER)) {
                lastHasTimeStop = false;
                lastDuration = 0;
                return false;
            }
            var effect = pass.getEffect();
            if (effect == null) {
                return false;
            }
            MobEffectInstance timeStopEffect = mc.player.getEffect(ModEffects.TIME_STOP);
            if (timeStopEffect == null) {
                timeStopEffect = mc.player.getEffect(ModEffects.TIME_STOP_FILTER);
            }
            boolean hasTimeStop = timeStopEffect != null;
            int currentDuration = hasTimeStop ? timeStopEffect.getDuration() : 0;
            boolean effectStarted = false;
            if (hasTimeStop) {
                if (!lastHasTimeStop || currentDuration > lastDuration) {
                    effectStarted = true;
                }
            }
            if (effectStarted) {
                effectStartTime = totalTime;
            }
            lastHasTimeStop = hasTimeStop;
            lastDuration = currentDuration;
            float effectTime = hasTimeStop ? Math.max(0.0f, totalTime - effectStartTime) : 0.0f;
            if (hasTimeStop && effectTime < ANIMATION_DURATION) {
                if (effectTime < 0.65f) {
                    timeStopProgress = (effectTime / 0.65f) * 0.7f;
                } else if (effectTime < 1.3f) {
                    timeStopProgress = 0.7f;
                } else {
                    timeStopProgress = 0.7f - (effectTime - 1.3f) / 0.65f * 0.7f;
                }
                timeStopProgress = Mth.clamp(timeStopProgress, 0.0f, 1.0f);
            } else {
                timeStopProgress = 0.0f;
            }
            float targetStop = 0.0f;
            if (hasTimeStop) {
                if (currentDuration == -1) {
                    targetStop = 1.0f;
                } else {
                    float remainingSec = currentDuration / 20.0f;
                    if (remainingSec <= RECOVER_ADVANCE) {
                        targetStop = Math.max(0.0f, remainingSec / RECOVER_ADVANCE);
                    } else {
                        targetStop = 1.0f;
                    }
                }
            }
            float smoothingAlpha = 1.0f - (float) Math.pow(1.0 - STOP_TRANSITION_SPEED, currentFrameDtSeconds * 60.0f);
            stopAmount += (targetStop - stopAmount) * Mth.clamp(smoothingAlpha, 0.0f, 1.0f);
            stopAmount = Mth.clamp(stopAmount, 0.0f, 1.0f);
            var timeProgressUniform = effect.safeGetUniform("TimeProgress");
            if (timeProgressUniform != null) {
                timeProgressUniform.set(timeStopProgress);
            }
            var stopAmountUniform = effect.safeGetUniform("StopAmount");
            if (stopAmountUniform != null) {
                stopAmountUniform.set(stopAmount);
            }
            var timeTotalUniform = effect.safeGetUniform("TimeTotal");
            if (timeTotalUniform != null) {
                timeTotalUniform.set(totalTime);
            }
            var effectTimeUniform = effect.safeGetUniform("EffectTime");
            if (effectTimeUniform != null) {
                effectTimeUniform.set(effectTime);
            }
            return timeStopProgress > 0.01f || stopAmount > 0.01f;
        }));
        m_post.addSinglePassEntry("black", pass -> processPlayer(mc.player, () -> {
            boolean hasBlackMonitor = mc.player.hasEffect(ModEffects.BLACK_MONITOR);
            boolean effectStarted = hasBlackMonitor && !lastHasBlackMonitor;
            lastHasBlackMonitor = hasBlackMonitor;
            if (effectStarted) {
                blackScreenStrength = 0.0f;
            }
            blackScreenStrength = stepBlackScreenStrength(blackScreenStrength, hasBlackMonitor, currentFrameDtSeconds);
            if (blackScreenStrength <= 0.01f) {
                return false;
            }
            var effect = pass.getEffect();
            if (effect == null) {
                return false;
            }
            var blackStrengthUniform = effect.safeGetUniform("BlackStrength");
            if (blackStrengthUniform != null) {
                blackStrengthUniform.set(blackScreenStrength);
            }
            var timeUniform = effect.safeGetUniform("Time");
            if (timeUniform != null) {
                timeUniform.set(totalTime);
            }
            return true;
        }));
        m_post.addSinglePassEntry("monokuma_ink", pass -> processPlayer(mc.player, () -> {
            if (mc.player == null) {
                return false;
            }
            boolean isActive = mc.player.hasEffect(ModEffects.MONOKUMA_FRENZY);
            var role = SREClient.gameComponent == null ? null : SREClient.gameComponent.getRole(mc.player);
            if (role == null || !RoleAssets.usesShader(role.identifier(), INK)) {
                inkStrength = 0.0F;
                return false;
            }
            if (isActive) {
                inkStrength = Math.min(1.0f, inkStrength + INK_FADE_IN_SPEED_PER_SEC * currentFrameDtSeconds);
            } else {
                inkStrength = Math.max(0.0f, inkStrength - INK_FADE_OUT_SPEED_PER_SEC * currentFrameDtSeconds);
            }
            if (inkStrength <= 0.01f) {
                return false;
            }
            var effect = pass.getEffect();
            if (effect == null) {
                return false;
            }
            var strengthUniform = effect.safeGetUniform("Strength");
            if (strengthUniform != null) {
                strengthUniform.set(inkStrength);
            }
            var timeUniform = effect.safeGetUniform("Time");
            if (timeUniform != null) {
                timeUniform.set(totalTime);
            }
            return true;
        }));
        m_post.addSinglePassEntry("time_rewind", pass -> processPlayer(mc.player, () -> {
            if (mc.player == null) {
                return false;
            }
            boolean isActive = mc.player.hasEffect(ModEffects.TIME_REWIND_DAZE);
            if (isActive) {
                rewindStrength = Math.min(1.0f, rewindStrength + REWIND_FADE_IN_SPEED_PER_SEC * currentFrameDtSeconds);
            } else {
                rewindStrength = Math.max(0.0f, rewindStrength - REWIND_FADE_OUT_SPEED_PER_SEC * currentFrameDtSeconds);
            }
            if (rewindStrength <= 0.01f) {
                return false;
            }
            var effect = pass.getEffect();
            if (effect == null) {
                return false;
            }
            var strengthUniform = effect.safeGetUniform("Strength");
            if (strengthUniform != null) {
                strengthUniform.set(rewindStrength);
            }
            var timeUniform = effect.safeGetUniform("Time");
            if (timeUniform != null) {
                timeUniform.set(totalTime);
            }
            return true;
        }));
        m_post.addSinglePassEntry("nostalgist_gray", pass -> processPlayer(mc.player, () -> {
            boolean active = mc.player.hasEffect(ModEffects.NOSTALGIST_BACKWORLD)
                    && RoleAssets.usesShader(ModRoles.NOSTALGIST_ID, GRAY)
                    || YouluFreeCamClient.isActive() && RoleAssets.usesShader(ModRoles.YOULU_ID, GRAY);
            if (active) {
                nostalgistGray = Math.min(1.0f, nostalgistGray + NOSTALGIST_FADE_IN_SPEED_PER_SEC * currentFrameDtSeconds);
            } else {
                nostalgistGray = Math.max(0.0f, nostalgistGray - NOSTALGIST_FADE_OUT_SPEED_PER_SEC * currentFrameDtSeconds);
            }
            if (nostalgistGray <= 0.01f) {
                return false;
            }
            var effect = pass.getEffect();
            if (effect == null) {
                return false;
            }
            var strengthUniform = effect.safeGetUniform("Strength");
            if (strengthUniform != null) {
                strengthUniform.set(nostalgistGray);
            }
            var timeTotalUniform = effect.safeGetUniform("TimeTotal");
            if (timeTotalUniform != null) {
                timeTotalUniform.set(totalTime);
            }
            return true;
        }));
    }

    public void renderPostProcess(float partialTicks) {
        if (m_post == null) {
            return;
        }
        long nowNanos = System.nanoTime();
        currentFrameDtSeconds = lastFrameNanos == 0L
                ? DEFAULT_FIRST_FRAME_DT
                : computeClampedDeltaSeconds(lastFrameNanos, nowNanos);
        lastFrameNanos = nowNanos;
        totalTime += currentFrameDtSeconds;
        m_post.render(partialTicks);
    }

    public void reset() {
        timeStopProgress = 0.0f;
        stopAmount = 0.0f;
        totalTime = 0.0f;
        effectStartTime = 0.0f;
        lastHasTimeStop = false;
        lastDuration = 0;
        blackScreenStrength = 0.0f;
        hasBlackMonitorEffect = false;
        lastHasBlackMonitor = false;
        inkStrength = 0.0f;
        rewindStrength = 0.0f;
        nostalgistGray = 0.0f;
        lastFrameNanos = 0L;
        currentFrameDtSeconds = DEFAULT_FIRST_FRAME_DT;
    }

    public void forceStart() {
    }

    public void forceStop() {
    }
}
