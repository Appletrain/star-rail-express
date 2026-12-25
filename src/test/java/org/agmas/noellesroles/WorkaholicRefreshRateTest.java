// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles;

import io.wifi.starrailexpress.internal.TaskRefreshSchedule;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WorkaholicRefreshRateTest {
    private static int ticksToReachZeroWithWorkaholic(int initialTimer) {
        int timer = initialTimer;
        long phase = -1L;
        int elapsed = 0;
        while (timer > 0) {
            var step = TaskRefreshSchedule.stepWorkaholic(phase, timer);
            phase = step.nextPhase();
            timer = step.nextTimer();
            timer--;
            elapsed++;
            assertTrue(elapsed <= initialTimer, "Workaholic must not be slower than baseline");
        }
        return elapsed;
    }

    @Test void workaholicRefreshesFiftyPercentFasterNotExponentially() {
        assertEquals(400, ticksToReachZeroWithWorkaholic(600));
        assertEquals(534, ticksToReachZeroWithWorkaholic(800));
        assertEquals(1000, ticksToReachZeroWithWorkaholic(1500));
    }

    @Test void workaholicDoesNotOvershootFinalTick() {
        var step = TaskRefreshSchedule.stepWorkaholic(1L, 1);
        assertFalse(step.accelerated());
        assertEquals(1, step.nextTimer());
    }
}
