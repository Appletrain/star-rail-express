// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.internal;

import io.wifi.starrailexpress.game.GameConstants;

/** Pure scheduling math for task refresh cooldowns and Workaholic pacing (bootstrap-free for unit tests). */
public final class TaskRefreshSchedule {
    private TaskRefreshSchedule() {}

    public record WorkaholicStep(long nextPhase, int nextTimer, boolean accelerated) {}

    public static final float CLASSIC_MURDER_COOLDOWN_COMPRESSION = 0.7f;

    public static int computeNextCooldownTicks(
            long gameElapsedTicks, float random01, boolean rotationActive, boolean parallelMinigame) {
        return computeNextCooldownTicks(gameElapsedTicks, random01, rotationActive, parallelMinigame, false, false);
    }

    public static int computeNextCooldownTicks(
            long gameElapsedTicks,
            float random01,
            boolean rotationActive,
            boolean parallelMinigame,
            boolean classicMurderMode,
            boolean minigameQuestEnabled) {
        int minCooldown = GameConstants.getDynamicMinTaskCooldown(gameElapsedTicks);
        int maxCooldown = GameConstants.getDynamicMaxTaskCooldown(gameElapsedTicks);
        int cooldown = (int) (random01 * (maxCooldown - minCooldown) + minCooldown);
        if (classicMurderMode && (parallelMinigame || !minigameQuestEnabled)) {
            cooldown = (int) (cooldown * CLASSIC_MURDER_COOLDOWN_COMPRESSION);
        }
        if (rotationActive && !parallelMinigame) {
            cooldown = (int) (cooldown * GameConstants.MINIGAME_ROTATION_REFRESH_SLOWDOWN);
        }
        return Math.max(cooldown, 2);
    }

    /**
     * Applies Workaholic's "+50% refresh speed" (1.5x total rate) by subtracting one extra tick
     * every 2 active ticks on top of the baseline per-tick decrement.
     */
    public static WorkaholicStep stepWorkaholic(long currentPhase, int currentTimer) {
        if (currentTimer <= 1) {
            return new WorkaholicStep(currentPhase, currentTimer, false);
        }
        long nextPhase = currentPhase < 0L ? 1L : currentPhase + 1L;
        if (nextPhase >= 2L) {
            return new WorkaholicStep(0L, currentTimer - 1, true);
        }
        return new WorkaholicStep(nextPhase, currentTimer, false);
    }
}
