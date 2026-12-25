// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.cca;

/**
 * Pure countdown arithmetic for the blackout debuff window (BLINDNESS/DARKNESS), kept free of CCA/Minecraft
 * class-initialization dependencies so unit tests can verify alignment without a Fabric runtime.
 */
final class BlackoutEffectCountdown {
    private BlackoutEffectCountdown() {}

    static int stepRemaining(int currentEffectTicks, int remainingBlackoutTicks, boolean hasActiveBlackouts) {
        if (!hasActiveBlackouts || remainingBlackoutTicks <= 0 || currentEffectTicks <= 0) {
            return 0;
        }
        return Math.min(remainingBlackoutTicks, currentEffectTicks - 1);
    }

    static int extendRemaining(int currentEffectTicks, int remainingBlackoutTicks, int addedTicks, int extendedCount) {
        if (extendedCount <= 0 || addedTicks <= 0 || currentEffectTicks <= 0 || remainingBlackoutTicks <= 0) {
            return Math.max(0, currentEffectTicks);
        }
        return (int) Math.min(remainingBlackoutTicks, (long) currentEffectTicks + addedTicks);
    }
}
