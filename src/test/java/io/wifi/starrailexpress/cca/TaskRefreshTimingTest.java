// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.cca;

import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.internal.TaskRefreshSchedule;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class TaskRefreshTimingTest {
    @Test void cooldownMatchesDynamicBoundsWithoutUnconditionalSpeedup() {
        long early = GameConstants.getInTicks(0, 30);
        assertEquals(GameConstants.getInTicks(0, 40),
                TaskRefreshSchedule.computeNextCooldownTicks(early, 0.0f, false, true));
        assertEquals(GameConstants.getInTicks(1, 15),
                TaskRefreshSchedule.computeNextCooldownTicks(early, 1.0f, false, true));
        assertEquals(GameConstants.getInTicks(0, 40),
                TaskRefreshSchedule.computeNextCooldownTicks(early, 0.0f, false, false));

        long mid = GameConstants.getInTicks(3, 0);
        assertEquals(GameConstants.getInTicks(0, 35),
                TaskRefreshSchedule.computeNextCooldownTicks(mid, 0.0f, true, true));
        assertEquals(GameConstants.getInTicks(1, 5),
                TaskRefreshSchedule.computeNextCooldownTicks(mid, 1.0f, true, true));

        long late = GameConstants.getInTicks(6, 0);
        assertEquals(GameConstants.getInTicks(0, 30),
                TaskRefreshSchedule.computeNextCooldownTicks(late, 0.0f, false, true));
        assertEquals(GameConstants.getInTicks(0, 55),
                TaskRefreshSchedule.computeNextCooldownTicks(late, 1.0f, false, true));
    }

    @Test void nonParallelRotationRetainsSlowdownMultiplier() {
        long early = GameConstants.getInTicks(0, 30);
        int expectedMin = (int) (GameConstants.getInTicks(0, 40) * GameConstants.MINIGAME_ROTATION_REFRESH_SLOWDOWN);
        int expectedMax = (int) (GameConstants.getInTicks(1, 15) * GameConstants.MINIGAME_ROTATION_REFRESH_SLOWDOWN);
        assertEquals(expectedMin,
                TaskRefreshSchedule.computeNextCooldownTicks(early, 0.0f, true, false));
        assertEquals(expectedMax,
                TaskRefreshSchedule.computeNextCooldownTicks(early, 1.0f, true, false));
    }

    @Test void taskComponentGuardsSafeTimeAndRoleSelectionWithoutSeventyPercentCompression() throws IOException {
        String taskComp = Files.readString(
                Path.of("src/main/java/io/wifi/starrailexpress/cca/SREPlayerTaskComponent.java"),
                StandardCharsets.UTF_8);
        assertTrue(taskComp.contains("isRoleSelectionPending()"));
        assertTrue(taskComp.contains("isTaskRefreshPausedBySafeTime("));
        assertFalse(taskComp.contains("* 0.7f"), "SREPlayerTaskComponent must not unconditionally compress cooldowns by 0.7x");

        for (String modeFile : new String[]{
                "src/main/java/io/wifi/starrailexpress/game/modes/SRERolePickGameMode.java",
                "src/main/java/io/wifi/starrailexpress/game/modes/SRERoleRotationGameMode.java"
        }) {
            String src = Files.readString(Path.of(modeFile), StandardCharsets.UTF_8);
            assertTrue(src.contains("SREPlayerTaskComponent.KEY.get(player).init()"),
                    modeFile + " must reset task timers once role selection completes");
        }
    }
}
