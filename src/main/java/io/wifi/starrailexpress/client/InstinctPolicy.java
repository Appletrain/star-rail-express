// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;

final class InstinctPolicy {
    static final float TRUE_DARKNESS_LIGHT_LEVEL = -0.04f;
    static final float SPECTATOR_BASE_LIGHT_LEVEL = 0.04f;
    static final float DEFAULT_MAX_LIGHT_LEVEL = 0.75f;
    static final float CREATIVE_MAX_LIGHT_LEVEL = 1.0f;
    static final float LIGHT_STEP_PER_TICK = 0.2f;
    static final int SPECTATOR_HINT_DELAY_TICKS = 20;
    private static final float ACTIVE_EPSILON = 1.0e-4f;

    private InstinctPolicy() {
    }

    // Locked observer mode is only a camera change. True spectator entry still resets the toggle.
    static int modeBucket(boolean creative, boolean spectator, boolean swallowed) {
        return creative ? 2 : (spectator && !swallowed ? 1 : 0);
    }

    static boolean canToggle(boolean canUseInstinct, boolean aliveInSurvival, boolean spectatingOrCreative) {
        return (canUseInstinct && aliveInSurvival) || spectatingOrCreative;
    }

    static boolean nextToggleState(boolean currentToggle, boolean toggled, boolean canUseInstinct,
            boolean aliveInSurvival, boolean spectatingOrCreative, boolean holdingSpecialItem) {
        return nextToggleState(currentToggle, toggled, canUseInstinct, aliveInSurvival, spectatingOrCreative,
                holdingSpecialItem, false);
    }

    static boolean nextToggleState(boolean currentToggle, boolean toggled, boolean canUseInstinct,
            boolean aliveInSurvival, boolean spectatingOrCreative, boolean holdingSpecialItem, boolean swallowed) {
        if (swallowed) return currentToggle;
        if (!canToggle(canUseInstinct, aliveInSurvival, spectatingOrCreative)) {
            return false;
        }
        if (!toggled) {
            return currentToggle;
        }
        if (canUseInstinct && aliveInSurvival && holdingSpecialItem) {
            return false;
        }
        return !currentToggle;
    }

    static boolean isEnabled(boolean toggleEnabled, boolean holdingSpecialItem, boolean canUseInstinct,
            boolean aliveInSurvival, boolean spectatingOrCreative) {
        return (toggleEnabled && canToggle(canUseInstinct, aliveInSurvival, spectatingOrCreative))
                || (canUseInstinct && aliveInSurvival && holdingSpecialItem);
    }

    static int stepSpectatorHintDelay(int currentDelay, boolean eligibleToHint, boolean alreadyShown) {
        if (alreadyShown || !eligibleToHint) {
            return -1;
        }
        if (currentDelay < 0) {
            return SPECTATOR_HINT_DELAY_TICKS;
        }
        return currentDelay > 0 ? currentDelay - 1 : 0;
    }

    static float baseLightLevel(boolean isSpectator) {
        return isSpectator ? SPECTATOR_BASE_LIGHT_LEVEL : TRUE_DARKNESS_LIGHT_LEVEL;
    }

    static float maxLightLevel(boolean isCreative) {
        return isCreative ? CREATIVE_MAX_LIGHT_LEVEL : DEFAULT_MAX_LIGHT_LEVEL;
    }

    static float stepLightLevel(float current, boolean instinctBrightActive, boolean isSpectator, boolean isCreative) {
        float minLight = baseLightLevel(isSpectator);
        float maxLight = maxLightLevel(isCreative);
        float next = instinctBrightActive ? current + LIGHT_STEP_PER_TICK : current - LIGHT_STEP_PER_TICK;
        return Math.max(minLight, Math.min(maxLight, next));
    }

    static boolean isLightAboveBaseline(float prevLight, float currentLight, boolean isSpectator) {
        float base = baseLightLevel(isSpectator);
        return prevLight > base + ACTIVE_EPSILON || currentLight > base + ACTIVE_EPSILON;
    }

    static float irisNightVisionScale(float interpolatedLight, boolean isSpectator, boolean isCreative) {
        float minLight = baseLightLevel(isSpectator);
        float maxLight = maxLightLevel(isCreative);
        if (maxLight <= minLight || interpolatedLight <= minLight + ACTIVE_EPSILON) {
            return 0.0f;
        }
        float progress = (interpolatedLight - minLight) / (maxLight - minLight);
        progress = Math.max(0.0f, Math.min(1.0f, progress));
        return progress * maxLight;
    }
}
