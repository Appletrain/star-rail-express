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
    @Test void nonMurderModesMatchDynamicBoundsWithoutCompression() {
        long early = GameConstants.getInTicks(0, 30);
        assertEquals(GameConstants.getInTicks(0, 40),
                TaskRefreshSchedule.computeNextCooldownTicks(early, 0.0f, false, true, false, true));
        assertEquals(GameConstants.getInTicks(1, 15),
                TaskRefreshSchedule.computeNextCooldownTicks(early, 1.0f, false, true, false, true));
        assertEquals(GameConstants.getInTicks(0, 40),
                TaskRefreshSchedule.computeNextCooldownTicks(early, 0.0f, false, false, false, false));

        long mid = GameConstants.getInTicks(3, 0);
        assertEquals(GameConstants.getInTicks(0, 35),
                TaskRefreshSchedule.computeNextCooldownTicks(mid, 0.0f, true, true, false, true));
        assertEquals(GameConstants.getInTicks(1, 5),
                TaskRefreshSchedule.computeNextCooldownTicks(mid, 1.0f, true, true, false, true));

        long late = GameConstants.getInTicks(6, 0);
        assertEquals(GameConstants.getInTicks(0, 30),
                TaskRefreshSchedule.computeNextCooldownTicks(late, 0.0f, false, true, false, false));
        assertEquals(GameConstants.getInTicks(0, 55),
                TaskRefreshSchedule.computeNextCooldownTicks(late, 1.0f, false, true, false, false));
    }

    @Test void classicMurderRestoresLegacyPointSevenCompression() {
        long early = GameConstants.getInTicks(0, 30);
        // 0~2min: 40s~75s * 0.7 = 28s~52.5s (560~1050 ticks)
        assertEquals(560,
                TaskRefreshSchedule.computeNextCooldownTicks(early, 0.0f, true, true, true, true));
        assertEquals(1050,
                TaskRefreshSchedule.computeNextCooldownTicks(early, 1.0f, true, true, true, true));
        // Minigame quests disabled also applies legacy 0.7x compression in sre:murder
        assertEquals(560,
                TaskRefreshSchedule.computeNextCooldownTicks(early, 0.0f, false, false, true, false));
        assertEquals(1050,
                TaskRefreshSchedule.computeNextCooldownTicks(early, 1.0f, false, false, true, false));

        long mid = GameConstants.getInTicks(3, 0);
        // 2~5min: 35s~65s * 0.7 = 24.5s~45.5s (490~910 ticks)
        assertEquals(490,
                TaskRefreshSchedule.computeNextCooldownTicks(mid, 0.0f, true, true, true, true));
        assertEquals(910,
                TaskRefreshSchedule.computeNextCooldownTicks(mid, 1.0f, true, true, true, true));

        long late = GameConstants.getInTicks(6, 0);
        // >5min: 30s~55s * 0.7 = 21s~38.5s (420~770 ticks)
        assertEquals(420,
                TaskRefreshSchedule.computeNextCooldownTicks(late, 0.0f, false, true, true, true));
        assertEquals(770,
                TaskRefreshSchedule.computeNextCooldownTicks(late, 1.0f, false, true, true, true));
    }

    @Test void nonParallelRotationWithMinigameEnabledRetainsSlowdownWithoutCompression() {
        long early = GameConstants.getInTicks(0, 30);
        int expectedMin = (int) (GameConstants.getInTicks(0, 40) * GameConstants.MINIGAME_ROTATION_REFRESH_SLOWDOWN);
        int expectedMax = (int) (GameConstants.getInTicks(1, 15) * GameConstants.MINIGAME_ROTATION_REFRESH_SLOWDOWN);
        assertEquals(expectedMin,
                TaskRefreshSchedule.computeNextCooldownTicks(early, 0.0f, true, false, false, true));
        assertEquals(expectedMax,
                TaskRefreshSchedule.computeNextCooldownTicks(early, 1.0f, true, false, false, true));
        assertEquals(expectedMin,
                TaskRefreshSchedule.computeNextCooldownTicks(early, 0.0f, true, false, true, true));
        assertEquals(expectedMax,
                TaskRefreshSchedule.computeNextCooldownTicks(early, 1.0f, true, false, true, true));
    }

    @Test void taskComponentGuardsSafeTimeAndRoleSelectionAndScopesLegacyCompressionToClassicMurder() throws IOException {
        String taskComp = Files.readString(
                Path.of("src/main/java/io/wifi/starrailexpress/cca/SREPlayerTaskComponent.java"),
                StandardCharsets.UTF_8);
        assertTrue(taskComp.contains("isRoleSelectionPending()"));
        assertTrue(taskComp.contains("isTaskRefreshPausedBySafeTime("));
        assertTrue(taskComp.contains("SREGameModes.MURDER_ID.equals("));
        assertFalse(taskComp.contains("* 0.7f"), "SREPlayerTaskComponent must delegate compression to TaskRefreshSchedule");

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
