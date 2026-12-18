// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.client.SREClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Module 6 (Round 06): In-game Blackout 3-Act Electrical Lightmap Grading & L1/L2 Choreography Bridge.
 *
 * <p>Operates directly on the 16x16 lightmap texels inside {@code LightTexture.updateLightTexture},
 * making all 3 electrical acts 100% compatible with Vanilla, Sodium, and Iris shader pipelines with
 * zero custom core shaders and zero {@code blocks.png-atlas} growth:
 * <ol>
 *   <li><b>Act 1 (0..450ms — Tungsten Filament Collapse)</b>: Warm {@code 2700K} amber voltage sag
 *       {@code (1.04, 0.85, 0.60)} strictly bounded by the pre-collapse luminance ceiling (zero flash).</li>
 *   <li><b>Act 2 (Sustained Blackout)</b>: Deep nocturnal cold-indigo shadow floor {@code (0.88, 0.93, 1.04)}
 *       for passengers (preserving true darkness at zero light), or crisp Cold Hunter Slate-Silver
 *       {@code (0.74, 0.86, 0.93)} night-vision optics for blackout-immune / instinct hunter roles.</li>
 *   <li><b>Act 3 (0..400ms — Old Railway Ballast Re-Ignition)</b>: Warm-gold {@code 2700K} micro-surge
 *       {@code 1.0 + 0.06 * surge} settling back to {@code 1.0} neutral, completely bypassed when
 *       {@link SleeperModalChrome#isLowMotion()} ({@code F6}) is enabled.</li>
 * </ol>
 */
@Environment(EnvType.CLIENT)
public final class NocturnalBlackoutLighting {

    /** Shared immutable neutral night-vision target {@code (0.80, 0.80, 0.80)} (avoids 256 allocations/frame). */
    public static final Vector3fc NEUTRAL_NIGHT_VISION_TARGET = new Vector3f(0.80f, 0.80f, 0.80f);

    /** Act 1 (tungsten filament collapse) duration in seconds (450ms). */
    public static final float ACT1_COLLAPSE_DURATION_SEC = 0.45f;
    /** Act 3 (old railway ballast re-ignition) duration in seconds (400ms). */
    public static final float ACT3_REIGNITION_DURATION_SEC = 0.40f;
    /** Monotonic F6 low-motion fade duration in seconds (250ms, zero pulse/surge/sheen). */
    public static final float LOW_MOTION_TRANSITION_DURATION_SEC = 0.25f;

    /** Act 1 2700K tungsten amber filament collapse channel weights. */
    public static final float ACT1_AMBER_R = 1.04f;
    public static final float ACT1_AMBER_G = 0.85f;
    public static final float ACT1_AMBER_B = 0.60f;

    /** Act 2 passenger deep nocturnal cold-indigo shadow floor weights. */
    public static final float ACT2_INDIGO_R = 0.88f;
    public static final float ACT2_INDIGO_G = 0.93f;
    public static final float ACT2_INDIGO_B = 1.04f;

    /** Act 2 Hunter / Killer night-vision Cold Slate-Silver target (replaces washed-out 0.80 neutral gray). */
    public static final float HUNTER_SLATE_R = 0.74f;
    public static final float HUNTER_SLATE_G = 0.86f;
    public static final float HUNTER_SLATE_B = 0.93f;

    /** Act 3 old railway ballast warm-gold micro-surge maximum boost (+6%, clamped <= 1.0). */
    public static final float ACT3_SURGE_MAX_BOOST = 0.06f;

    /** Grace window (250ms) during which L2's external choreography override suppresses L1 fallback observer. */
    private static final long EXTERNAL_OVERRIDE_HOLD_NANOS = 250_000_000L;

    private static volatile float activeBlackoutBlend = 0.0f;
    private static volatile float activeAct1FilamentAmberPulse = 0.0f;
    private static volatile float activeAct3BallastSurge = 0.0f;
    private static volatile boolean activeHunterNightVision = false;
    private static volatile long lastExternalOverrideNanos = 0L;

    private static final FallbackChoreography FALLBACK = new FallbackChoreography();
    private static long lastFallbackStepNanos = 0L;

    private NocturnalBlackoutLighting() {
    }

    // ==================== 1. Public L2 Choreography Bridge & State Queries ====================

    /**
     * Sets the active 3-act electrical lightmap grading parameters from L2's {@code BlackoutChoreographyController}.
     * Marks lighting as externally driven so L1's fallback world observer yields automatically.
     */
    public static void setLightingPhase(float blackoutBlend,
                                        float act1FilamentAmberPulse,
                                        float act3BallastSurge,
                                        boolean hunterNightVision) {
        lastExternalOverrideNanos = System.nanoTime();
        applyPhaseInternal(blackoutBlend, act1FilamentAmberPulse, act3BallastSurge, hunterNightVision);
    }

    /**
     * Convenience bridge setting both 3-act lightmap grading and {@link TrainHudChrome} emergency HUD state atomically.
     */
    public static void setLightingPhaseAndHud(float blackoutBlend,
                                              float act1FilamentAmberPulse,
                                              float act3BallastSurge,
                                              float reignitionSheenProgress,
                                              boolean hunterNightVision) {
        setLightingPhase(blackoutBlend, act1FilamentAmberPulse, act3BallastSurge, hunterNightVision);
        TrainHudChrome.setEmergencyBlackoutState(blackoutBlend, reignitionSheenProgress, hunterNightVision);
    }

    /** Resets all client blackout lighting & HUD emergency state (invoked on world unload / disconnect / tests). */
    public static void reset() {
        activeBlackoutBlend = 0.0f;
        activeAct1FilamentAmberPulse = 0.0f;
        activeAct3BallastSurge = 0.0f;
        activeHunterNightVision = false;
        lastExternalOverrideNanos = 0L;
        lastFallbackStepNanos = 0L;
        FALLBACK.reset();
        TrainHudChrome.resetEmergencyBlackoutState();
    }

    public static float getBlackoutBlend() {
        return activeBlackoutBlend;
    }

    public static float getAct1FilamentAmberPulse() {
        return SleeperModalChrome.isLowMotion() ? 0.0f : activeAct1FilamentAmberPulse;
    }

    public static float getAct3BallastSurge() {
        return SleeperModalChrome.isLowMotion() ? 0.0f : activeAct3BallastSurge;
    }

    public static boolean isHunterNightVision() {
        return activeHunterNightVision;
    }

    public static boolean isExternallyDriven(long nowNanos) {
        long stamp = lastExternalOverrideNanos;
        return stamp != 0L && (nowNanos - stamp) >= 0L && (nowNanos - stamp) <= EXTERNAL_OVERRIDE_HOLD_NANOS;
    }

    private static void applyPhaseInternal(float blackoutBlend,
                                           float act1FilamentAmberPulse,
                                           float act3BallastSurge,
                                           boolean hunterNightVision) {
        activeBlackoutBlend = sanitize01(blackoutBlend);
        activeAct1FilamentAmberPulse = sanitize01(act1FilamentAmberPulse);
        activeAct3BallastSurge = sanitize01(act3BallastSurge);
        activeHunterNightVision = hunterNightVision;
    }

    // ==================== 2. L1 Automatic Fallback Observer ====================

    /**
     * Synchronizes fallback 3-act blackout choreography right before {@code LightTexture.updateLightTexture}
     * runs each frame whenever L2 has not actively overridden {@link #setLightingPhase}.
     */
    public static void onBeforeLightmapUpdate(@Nullable Minecraft client) {
        syncFallbackFromClient(client, System.nanoTime());
    }

    /**
     * Synchronizes fallback 3-act blackout choreography on client tick so HUD chrome stays up-to-date
     * even on frames where the lightmap texture is not dirty.
     */
    public static void onClientTick(@Nullable Minecraft client) {
        syncFallbackFromClient(client, System.nanoTime());
    }

    private static void syncFallbackFromClient(@Nullable Minecraft client, long nowNanos) {
        if (client == null || client.level == null || client.player == null) {
            if (!isExternallyDriven(nowNanos) && (activeBlackoutBlend > 0.0f
                    || activeAct1FilamentAmberPulse > 0.0f
                    || activeAct3BallastSurge > 0.0f)) {
                FALLBACK.reset();
                lastFallbackStepNanos = 0L;
                applyPhaseInternal(0.0f, 0.0f, 0.0f, false);
                TrainHudChrome.applyFallbackEmergencyBlackoutState(0.0f, 0.0f, false, nowNanos);
            }
            return;
        }
        float dtSeconds = computeDeltaSeconds(lastFallbackStepNanos, nowNanos);
        lastFallbackStepNanos = nowNanos;

        boolean worldBlackout = isWorldBlackoutActive(client.level);
        boolean hunterNv = detectLocalHunterNightVision(client, client.player);
        boolean lowMotion = SleeperModalChrome.isLowMotion();

        FALLBACK.step(worldBlackout, hunterNv, dtSeconds, lowMotion);

        if (!isExternallyDriven(nowNanos)) {
            applyPhaseInternal(
                    FALLBACK.blackoutBlend(),
                    FALLBACK.act1FilamentAmberPulse(),
                    FALLBACK.act3BallastSurge(),
                    FALLBACK.hunterNightVision());
        }
        TrainHudChrome.applyFallbackEmergencyBlackoutState(
                FALLBACK.blackoutBlend(),
                FALLBACK.reignitionSheenProgress(),
                FALLBACK.hunterNightVision(),
                nowNanos);
    }

    private static boolean isWorldBlackoutActive(ClientLevel level) {
        try {
            SREWorldBlackoutComponent comp = SREWorldBlackoutComponent.KEY.getNullable(level);
            return comp != null && comp.isBlackoutActive();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean detectLocalHunterNightVision(Minecraft client, LocalPlayer player) {
        if (player.isSpectator()) {
            return true;
        }
        SRERole role = SREClient.gameComponent != null
                ? SREClient.gameComponent.getDisplayRole(player)
                : SREClient.getCachedPlayerRole();
        if (role != null && (role.canUseKiller() || role.isNeutralForKiller() || role.canIgnoreBlackout(player))) {
            return true;
        }
        return SREClient.instinctLightLevel > 0.02f
                || (SREClient.isInstinctEnabled() && SREClient.hasInstinctNightVision());
    }

    static float computeDeltaSeconds(long prevNanos, long nowNanos) {
        if (prevNanos <= 0L || nowNanos <= prevNanos) {
            return 0.0f;
        }
        float dt = (nowNanos - prevNanos) * 1.0e-9f;
        if (!Float.isFinite(dt) || dt <= 0.0f) {
            return 0.0f;
        }
        return Math.min(0.1f, dt);
    }

    // ==================== 3. Pure Lightmap RGB Grading Math (100% Sodium & Iris Compatible) ====================

    /**
     * Grades a single lightmap RGB texel in-place using the current active blackout phase.
     */
    public static Vector3f gradeLightmapRgb(Vector3f color) {
        return gradeLightmapRgb(
                color,
                activeBlackoutBlend,
                activeAct1FilamentAmberPulse,
                activeAct3BallastSurge,
                activeHunterNightVision,
                SleeperModalChrome.isLowMotion());
    }

    /**
     * Pure, deterministic, photosensitive-safe 3-act electrical lightmap grading function.
     *
     * @param color             in-place mutable lightmap texel RGB (expected {@code [0..1]}, safely clamped)
     * @param blackoutBlend     {@code 0.0} normal carriage lighting -> {@code 1.0} full blackout
     * @param act1FilamentPulse {@code 0.0..1.0} Act 1 warm {@code 2700K} tungsten filament sag envelope
     * @param act3BallastSurge  {@code 0.0..1.0} Act 3 old railway ballast warm-gold micro-surge envelope
     * @param hunterNightVision {@code true} for killer / hunter / instinct night-vision optics
     * @param lowMotion         {@code true} when {@code F6} low-motion mode is active
     * @return {@code color} mutated in place with every channel strictly inside {@code [0.0f, 1.0f]}
     */
    public static Vector3f gradeLightmapRgb(Vector3f color,
                                            float blackoutBlend,
                                            float act1FilamentPulse,
                                            float act3BallastSurge,
                                            boolean hunterNightVision,
                                            boolean lowMotion) {
        if (color == null) {
            return new Vector3f();
        }
        float r0 = sanitize01(color.x);
        float g0 = sanitize01(color.y);
        float b0 = sanitize01(color.z);

        float blend = sanitize01(blackoutBlend);
        float pulse1 = lowMotion ? 0.0f : sanitize01(act1FilamentPulse);
        float surge3 = lowMotion ? 0.0f : sanitize01(act3BallastSurge);

        if (blend <= 0.0001f && pulse1 <= 0.0001f && surge3 <= 0.0001f) {
            color.set(r0, g0, b0);
            return color;
        }

        float lum0 = luminance(r0, g0, b0);
        float r = r0;
        float g = g0;
        float b = b0;

        // Act 1 (0~450ms): 2700K tungsten amber filament collapse with strict pre-collapse luminance ceiling
        if (pulse1 > 0.0001f) {
            float voltageSag = 1.0f - 0.12f * pulse1;
            r *= Mth.lerp(pulse1, 1.0f, ACT1_AMBER_R) * voltageSag;
            g *= Mth.lerp(pulse1, 1.0f, ACT1_AMBER_G) * voltageSag;
            b *= Mth.lerp(pulse1, 1.0f, ACT1_AMBER_B) * voltageSag;
            float lum1 = luminance(r, g, b);
            if (lum1 > lum0 && lum1 > 1.0e-5f) {
                float scale = lum0 / lum1;
                r *= scale;
                g *= scale;
                b *= scale;
            }
        }

        // Act 2 (Sustained Blackout): Hunter Cold Slate-Silver vs. Passenger Deep Nocturnal Cold-Indigo
        if (blend > 0.0001f) {
            if (hunterNightVision) {
                // Maps washed-out neutral gray (0.80, 0.80, 0.80) directly onto Cold Hunter Slate-Silver (0.74, 0.86, 0.93)
                final float scaleR = HUNTER_SLATE_R / 0.80f; // 0.925f
                final float scaleG = HUNTER_SLATE_G / 0.80f; // 1.075f
                final float scaleB = HUNTER_SLATE_B / 0.80f; // 1.1625f
                r *= Mth.lerp(blend, 1.0f, scaleR);
                g *= Mth.lerp(blend, 1.0f, scaleG);
                b *= Mth.lerp(blend, 1.0f, scaleB);
            } else {
                // Subtle nocturnal cold-indigo shadow floor on dim ambient texels; keeps 0.0 true darkness at 0.0
                float dimWeight = blend * (1.0f - Mth.clamp(lum0 * 1.15f, 0.0f, 1.0f));
                if (dimWeight > 0.0001f) {
                    float lumBeforeIndigo = luminance(r, g, b);
                    r *= Mth.lerp(dimWeight, 1.0f, ACT2_INDIGO_R);
                    g *= Mth.lerp(dimWeight, 1.0f, ACT2_INDIGO_G);
                    b *= Mth.lerp(dimWeight, 1.0f, ACT2_INDIGO_B);
                    float lumAfterIndigo = luminance(r, g, b);
                    if (lumAfterIndigo > lumBeforeIndigo && lumAfterIndigo > 1.0e-5f) {
                        float scale = lumBeforeIndigo / lumAfterIndigo;
                        r *= scale;
                        g *= scale;
                        b *= scale;
                    }
                }
            }
        }

        // Act 3 (~400ms): Old railway ballast warm-gold 2700K micro-surge recovery (bypassed under F6 lowMotion)
        if (surge3 > 0.0001f) {
            r *= (1.0f + ACT3_SURGE_MAX_BOOST * surge3);
            g *= (1.0f + (ACT3_SURGE_MAX_BOOST * 0.72f) * surge3);
            b *= (1.0f + (ACT3_SURGE_MAX_BOOST * 0.20f) * surge3);
        }

        color.set(
                Mth.clamp(r, 0.0f, 1.0f),
                Mth.clamp(g, 0.0f, 1.0f),
                Mth.clamp(b, 0.0f, 1.0f));
        return color;
    }

    /** Standard Rec.709 relative luminance helper. */
    public static float luminance(float r, float g, float b) {
        return 0.2126f * r + 0.7152f * g + 0.0722f * b;
    }

    private static float sanitize01(float v) {
        if (!Float.isFinite(v)) {
            return 0.0f;
        }
        return Mth.clamp(v, 0.0f, 1.0f);
    }

    // ==================== 4. Pure Testable 3-Act Fallback State Machine ====================

    public enum Phase {
        IDLE,
        ACT1_COLLAPSE,
        ACT2_SUSTAINED,
        ACT3_REIGNITION
    }

    /**
     * Pure deterministic 3-act electrical choreography state machine (directly unit-testable without Minecraft).
     */
    public static final class FallbackChoreography {
        private boolean initialized = false;
        private boolean lastWorldBlackout = false;
        private Phase phase = Phase.IDLE;
        private float phaseElapsedSec = 0.0f;

        private float blackoutBlend = 0.0f;
        private float act1FilamentAmberPulse = 0.0f;
        private float act3BallastSurge = 0.0f;
        private float reignitionSheenProgress = 0.0f;
        private boolean hunterNightVision = false;

        public void reset() {
            this.initialized = false;
            this.lastWorldBlackout = false;
            this.phase = Phase.IDLE;
            this.phaseElapsedSec = 0.0f;
            this.blackoutBlend = 0.0f;
            this.act1FilamentAmberPulse = 0.0f;
            this.act3BallastSurge = 0.0f;
            this.reignitionSheenProgress = 0.0f;
            this.hunterNightVision = false;
        }

        public void step(boolean worldBlackoutActive, boolean hunterNv, float dtSeconds, boolean lowMotion) {
            float dt = Float.isFinite(dtSeconds) ? Mth.clamp(dtSeconds, 0.0f, 0.1f) : 0.0f;
            this.hunterNightVision = hunterNv;

            if (!this.initialized) {
                this.initialized = true;
                this.lastWorldBlackout = worldBlackoutActive;
                this.phase = worldBlackoutActive ? Phase.ACT2_SUSTAINED : Phase.IDLE;
                this.phaseElapsedSec = 0.0f;
                this.blackoutBlend = worldBlackoutActive ? 1.0f : 0.0f;
                this.act1FilamentAmberPulse = 0.0f;
                this.act3BallastSurge = 0.0f;
                this.reignitionSheenProgress = 0.0f;
                return;
            }

            if (lowMotion) {
                // Monotonic linear transition with zero filament pulse, zero ballast surge, and zero HUD sheen
                this.act1FilamentAmberPulse = 0.0f;
                this.act3BallastSurge = 0.0f;
                this.reignitionSheenProgress = 0.0f;
                this.lastWorldBlackout = worldBlackoutActive;
                float step = LOW_MOTION_TRANSITION_DURATION_SEC > 0.0f
                        ? (dt / LOW_MOTION_TRANSITION_DURATION_SEC)
                        : 1.0f;
                if (worldBlackoutActive) {
                    this.blackoutBlend = Math.min(1.0f, this.blackoutBlend + step);
                    this.phase = this.blackoutBlend >= 0.999f ? Phase.ACT2_SUSTAINED : Phase.ACT1_COLLAPSE;
                } else {
                    this.blackoutBlend = Math.max(0.0f, this.blackoutBlend - step);
                    this.phase = this.blackoutBlend <= 0.001f ? Phase.IDLE : Phase.ACT3_REIGNITION;
                }
                return;
            }

            if (worldBlackoutActive && !this.lastWorldBlackout) {
                this.phase = Phase.ACT1_COLLAPSE;
                this.phaseElapsedSec = 0.0f;
            } else if (!worldBlackoutActive && this.lastWorldBlackout) {
                this.phase = Phase.ACT3_REIGNITION;
                this.phaseElapsedSec = 0.0f;
            }
            this.lastWorldBlackout = worldBlackoutActive;

            switch (this.phase) {
                case ACT1_COLLAPSE -> {
                    this.phaseElapsedSec += dt;
                    float p = Mth.clamp(this.phaseElapsedSec / ACT1_COLLAPSE_DURATION_SEC, 0.0f, 1.0f);
                    this.blackoutBlend = smoothstep01(p);
                    this.act1FilamentAmberPulse = Mth.sin(p * Mth.PI) * (1.0f - 0.30f * p);
                    this.act3BallastSurge = 0.0f;
                    this.reignitionSheenProgress = 0.0f;
                    if (p >= 1.0f) {
                        this.phase = Phase.ACT2_SUSTAINED;
                        this.blackoutBlend = 1.0f;
                        this.act1FilamentAmberPulse = 0.0f;
                    }
                }
                case ACT2_SUSTAINED -> {
                    this.blackoutBlend = 1.0f;
                    this.act1FilamentAmberPulse = 0.0f;
                    this.act3BallastSurge = 0.0f;
                    this.reignitionSheenProgress = 0.0f;
                }
                case ACT3_REIGNITION -> {
                    this.phaseElapsedSec += dt;
                    float p = Mth.clamp(this.phaseElapsedSec / ACT3_REIGNITION_DURATION_SEC, 0.0f, 1.0f);
                    this.blackoutBlend = 1.0f - smoothstep01(p);
                    this.act1FilamentAmberPulse = 0.0f;
                    this.act3BallastSurge = Mth.sin(p * Mth.PI) * (1.0f - 0.25f * p);
                    this.reignitionSheenProgress = p >= 1.0f ? 0.0f : Mth.clamp(0.01f + 0.98f * p, 0.01f, 0.99f);
                    if (p >= 1.0f) {
                        this.phase = Phase.IDLE;
                        this.blackoutBlend = 0.0f;
                        this.act3BallastSurge = 0.0f;
                        this.reignitionSheenProgress = 0.0f;
                    }
                }
                case IDLE -> {
                    this.blackoutBlend = 0.0f;
                    this.act1FilamentAmberPulse = 0.0f;
                    this.act3BallastSurge = 0.0f;
                    this.reignitionSheenProgress = 0.0f;
                }
            }
        }

        private static float smoothstep01(float t) {
            float x = Mth.clamp(t, 0.0f, 1.0f);
            return x * x * (3.0f - 2.0f * x);
        }

        public Phase phase() {
            return this.phase;
        }

        public float blackoutBlend() {
            return this.blackoutBlend;
        }

        public float act1FilamentAmberPulse() {
            return this.act1FilamentAmberPulse;
        }

        public float act3BallastSurge() {
            return this.act3BallastSurge;
        }

        public float reignitionSheenProgress() {
            return this.reignitionSheenProgress;
        }

        public boolean hunterNightVision() {
            return this.hunterNightVision;
        }
    }
}
