// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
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
    public static TimeStopShader instance = new TimeStopShader();
    private PostProcessor m_post;
    private float timeStopProgress = 0.0f;
    private float stopAmount = 0.0f;
    private float totalTime = 0.0f;
    private float effectStartTime = 0;
    private float blackScreenStrength = 0.0f;
    @SuppressWarnings("unused")
    private boolean hasBlackMonitorEffect = false;
    private float inkStrength = 0.0f;
    private float rewindStrength = 0.0f;
    private float nostalgistGray = 0.0f;
    private boolean lastHasTimeStop = false;
    private int lastDuration = 0;
    private boolean lastHasBlackMonitor = false;
    private static final float ANIMATION_DURATION = 1.95f;
    private static final float RECOVER_ADVANCE = 1.4f;
    private static final float STOP_TRANSITION_SPEED = 0.4f;
    private static final float INK_FADE_IN_SPEED = 0.03f;
    private static final float INK_FADE_OUT_SPEED = 0.05f;
    public void initPostProcessor() {
        if (m_post != null)
            return;
        m_post = new PostProcessor();
        initSanityPostProcess();
    }
    public void resize(int w, int h) {
        if (m_post == null)
            return;
        m_post.resize(w, h);
    }
    private boolean processPlayer(LocalPlayer player, BooleanSupplier action) {
        return player != null && action.getAsBoolean();
    }
    private void initSanityPostProcess() {
        Minecraft mc = Minecraft.getInstance();
        m_post.addSinglePassEntry("timestop", pass -> processPlayer(mc.player, () -> {
            if (!mc.player.hasEffect(ModEffects.TIME_STOP) && !mc.player.hasEffect(ModEffects.TIME_STOP_FILTER))
                return false;
            var effect = pass.getEffect();
            if (effect == null)
                return false;
            totalTime += 0.016f;
            MobEffectInstance timeStopEffect = mc.player.getEffect(ModEffects.TIME_STOP);
            if (timeStopEffect == null) { timeStopEffect = mc.player.getEffect(ModEffects.TIME_STOP_FILTER); }
            boolean hasTimeStop = timeStopEffect != null;
            int currentDuration = hasTimeStop ? timeStopEffect.getDuration() : 0;
            boolean effectStarted = false;
            if (hasTimeStop) {
                if (!lastHasTimeStop) {
                    effectStarted = true;
                } else if (currentDuration > lastDuration) { effectStarted = true; }
            }
            if (effectStarted) { effectStartTime = totalTime; }
            lastHasTimeStop = hasTimeStop;
            lastDuration = currentDuration;
            float effectTime = hasTimeStop ? totalTime - effectStartTime : 0.0f;
            if (hasTimeStop && effectTime < ANIMATION_DURATION) {
                if (effectTime < 0.65f) {
                    timeStopProgress = (effectTime / 0.65f) * 0.7f;
                } else if (effectTime < 1.3f) {
                    timeStopProgress = 0.7f;
                } else { timeStopProgress = 0.7f - (effectTime - 1.3f) / 0.65f * 0.7f; }
                timeStopProgress = Mth.clamp(timeStopProgress, 0.0f, 1.0f);
            } else { timeStopProgress = 0.0f; }
            float targetStop = 0.0f;
            if (hasTimeStop) {
                if (currentDuration == -1) {
                    targetStop = 1.0f;
                } else {
                    float remainingSec = currentDuration / 20.0f;
                    if (remainingSec <= RECOVER_ADVANCE) {
                        targetStop = Math.max(0.0f, remainingSec / RECOVER_ADVANCE);
                    } else { targetStop = 1.0f; }
                }
            }
            stopAmount += (targetStop - stopAmount) * STOP_TRANSITION_SPEED;
            stopAmount = Mth.clamp(stopAmount, 0.0f, 1.0f);
            var timeProgressUniform = effect.safeGetUniform("TimeProgress");
            if (timeProgressUniform != null) { timeProgressUniform.set(timeStopProgress); }
            var stopAmountUniform = effect.safeGetUniform("StopAmount");
            if (stopAmountUniform != null) { stopAmountUniform.set(stopAmount); }
            var timeTotalUniform = effect.safeGetUniform("TimeTotal");
            if (timeTotalUniform != null) { timeTotalUniform.set(totalTime); }
            var effectTimeUniform = effect.safeGetUniform("EffectTime");
            if (effectTimeUniform != null) { effectTimeUniform.set(effectTime); }
            return timeStopProgress > 0.01f || stopAmount > 0.01f;
        }));
        m_post.addSinglePassEntry("black", pass -> processPlayer(mc.player, () -> {
            boolean flag = mc.player.hasEffect(ModEffects.BLACK_MONITOR);
            if (!flag) {
                if (blackScreenStrength > 0) { blackScreenStrength = Math.max(0, blackScreenStrength - 0.05f); }
                return blackScreenStrength > 0.01f;
            }
            var effect = pass.getEffect();
            if (effect == null)
                return false;
            boolean hasBlackMonitor = mc.player.hasEffect(ModEffects.BLACK_MONITOR);
            boolean effectStarted = false;
            if (hasBlackMonitor) {
                if (!lastHasBlackMonitor) { effectStarted = true; }
            }
            lastHasBlackMonitor = hasBlackMonitor;
            if (effectStarted) { blackScreenStrength = 0.0f; }
            if (hasBlackMonitor && blackScreenStrength < 1.0f) {
                blackScreenStrength += 0.02f;
                blackScreenStrength = Math.min(1.0f, blackScreenStrength);
            }
            var blackStrengthUniform = effect.safeGetUniform("BlackStrength");
            if (blackStrengthUniform != null) { blackStrengthUniform.set(blackScreenStrength); }
            var timeUniform = effect.safeGetUniform("Time");
            if (timeUniform != null) { timeUniform.set(totalTime); }
            return blackScreenStrength > 0.01f;
        }));
        m_post.addSinglePassEntry("monokuma_ink", pass -> processPlayer(mc.player, () -> {
            if (mc.player == null)
                return false;
            totalTime += 0.016f;
            boolean isActive = mc.player.hasEffect(ModEffects.MONOKUMA_FRENZY);
            if (SREClient.gameComponent == null || !SREClient.gameComponent.isRole(mc.player, ModRoles.MONOKUMA))
                return false;
            if (isActive) {
                inkStrength = Math.min(1.0f, inkStrength + INK_FADE_IN_SPEED);
            } else { inkStrength = Math.max(0.0f, inkStrength - INK_FADE_OUT_SPEED); }
            if (inkStrength <= 0.01f)
                return false;
            var effect = pass.getEffect();
            if (effect == null)
                return false;
            var strengthUniform = effect.safeGetUniform("Strength");
            if (strengthUniform != null) { strengthUniform.set(inkStrength); }
            var timeUniform = effect.safeGetUniform("Time");
            if (timeUniform != null) { timeUniform.set(totalTime); }
            return true;
        }));
        m_post.addSinglePassEntry("time_rewind", pass -> processPlayer(mc.player, () -> {
            if (mc.player == null)
                return false;
            totalTime += 0.016f;
            boolean isActive = mc.player.hasEffect(ModEffects.TIME_REWIND_DAZE);
            if (isActive) {
                rewindStrength = Math.min(1.0f, rewindStrength + 0.08f);
            } else { rewindStrength = Math.max(0.0f, rewindStrength - 0.04f); }
            if (rewindStrength <= 0.01f)
                return false;
            var effect = pass.getEffect();
            if (effect == null)
                return false;
            var strengthUniform = effect.safeGetUniform("Strength");
            if (strengthUniform != null) { strengthUniform.set(rewindStrength); }
            var timeUniform = effect.safeGetUniform("Time");
            if (timeUniform != null) { timeUniform.set(totalTime); }
            return true;
        }));
        m_post.addSinglePassEntry("nostalgist_gray", pass -> processPlayer(mc.player, () -> {
            totalTime += 0.016f;
            boolean active = mc.player.hasEffect(ModEffects.NOSTALGIST_BACKWORLD) || YouluFreeCamClient.isActive();
            if (active) {
                nostalgistGray = Math.min(1.0f, nostalgistGray + 0.05f);
            } else { nostalgistGray = Math.max(0.0f, nostalgistGray - 0.08f); }
            if (nostalgistGray <= 0.01f)
                return false;
            var effect = pass.getEffect();
            if (effect == null)
                return false;
            var strengthUniform = effect.safeGetUniform("Strength");
            if (strengthUniform != null) { strengthUniform.set(nostalgistGray); }
            var timeTotalUniform = effect.safeGetUniform("TimeTotal");
            if (timeTotalUniform != null) { timeTotalUniform.set(totalTime); }
            return true;
        }));
    }
    public void renderPostProcess(float partialTicks) {
        if (m_post == null)
            return;
        m_post.render(partialTicks);
    }
    public void reset() {
        timeStopProgress = 0.0f;
        stopAmount = 0.0f;
        totalTime = 0.0f;
        effectStartTime = 0;
        lastHasTimeStop = false;
        lastDuration = 0;
        blackScreenStrength = 0.0f;
        hasBlackMonitorEffect = false;
        lastHasBlackMonitor = false;
        inkStrength = 0.0f;
        rewindStrength = 0.0f;
        nostalgistGray = 0.0f;
    }
    public void forceStart() {
    }
    public void forceStop() {
    }
}
