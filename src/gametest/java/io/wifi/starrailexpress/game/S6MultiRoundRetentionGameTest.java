package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.content.item.DisguiseEffectSync;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.LifecycleGameTest.TestPlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.GameType;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.scene.SceneTaskManager;

import java.util.UUID;

public final class S6MultiRoundRetentionGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE, batch = "s6_multi_round_retention", timeoutTicks = 400)
    public void tenConsecutiveRoundsPreserveTaskEquivalenceAndLeaveZeroCrossRoundRetention(GameTestHelper helper) {
        ServerLevel world = helper.getLevel();
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(world);
        SREGameWorldComponent.GameStatus previousStatus = game.getGameStatus();

        try {
            for (int round = 0; round < 10; round++) {
                try (TestPlayer civilian = new TestPlayer(world, "s6_civ_" + round);
                     TestPlayer killer = new TestPlayer(world, "s6_kil_" + round)) {
                    UUID civId = civilian.getUUID();
                    UUID kilId = killer.getUUID();

                    civilian.setGameMode(GameType.ADVENTURE);
                    killer.setGameMode(GameType.ADVENTURE);
                    game.setGameStatus(SREGameWorldComponent.GameStatus.ACTIVE);
                    game.addRole(civilian, TMMRoles.CIVILIAN);
                    game.addRole(killer, TMMRoles.KILLER);

                    // 1) Exercise lazy removals/dismissed task paths and zero-alloc task ticks
                    SREPlayerTaskComponent taskComp = SREPlayerTaskComponent.KEY.get(civilian);
                    SREPlayerMoodComponent moodComp = SREPlayerMoodComponent.KEY.get(civilian);
                    taskComp.init();
                    moodComp.setMood(0.5f);
                    taskComp.nextTaskTimer = 200;

                    // Steady-state tick with active unfulfilled tasks (BeAloneTask + ExerciseTask + BatheTask)
                    taskComp.tasks.put(SREPlayerTaskComponent.Task.BE_ALONE, new SREPlayerTaskComponent.BeAloneTask(10));
                    taskComp.tasks.put(SREPlayerTaskComponent.Task.EXERCISE, new SREPlayerTaskComponent.ExerciseTask(10));
                    taskComp.tasks.put(SREPlayerTaskComponent.Task.BATHE, new SREPlayerTaskComponent.BatheTask(10));
                    int streakBefore = taskComp.taskStreak;
                    taskComp.serverTick();
                    helper.assertTrue(taskComp.taskStreak == streakBefore,
                            "Unfulfilled tasks must not increment streak on round " + round);

                    // Parallel task fulfillment must complete EatTask, reward mood, dismiss SceneTriggeredTask, and clear SceneTaskManager
                    taskComp.tasks.clear();
                    taskComp.parallelTaskTypes.clear();
                    SREPlayerTaskComponent.EatTask eatTask = new SREPlayerTaskComponent.EatTask();
                    eatTask.fulfilled = true;
                    SREPlayerTaskComponent.SceneTriggeredTask stoveTask =
                            new SREPlayerTaskComponent.SceneTriggeredTask("light_stove");
                    SceneTaskManager.assign(civilian, SceneTaskManager.Type.LIGHT_STOVE);
                    taskComp.tasks.put(SREPlayerTaskComponent.Task.EAT, eatTask);
                    taskComp.tasks.put(SREPlayerTaskComponent.Task.LIGHT_STOVE, stoveTask);
                    taskComp.parallelTaskGenerated = true;
                    taskComp.parallelTaskTypes.add(SREPlayerTaskComponent.Task.LIGHT_STOVE);
                    float moodBefore = moodComp.getMood();

                    taskComp.serverTick();

                    helper.assertTrue(taskComp.tasks.isEmpty(),
                            "Fulfilling primary task with parallel task active must dismiss remaining task (round " + round + ")");
                    helper.assertTrue(taskComp.taskStreak == streakBefore + 1,
                            "Fulfilling task must increment taskStreak (round " + round + ")");
                    helper.assertTrue(moodComp.getMood() > moodBefore,
                            "Fulfilling task must increase mood (round " + round + ")");
                    helper.assertTrue(SceneTaskManager.getType(civilian) == null,
                            "Dismissed parallel scene task must clear SceneTaskManager entry (round " + round + ")");

                    // 2) Populate per-round darkness, scene task, and synced disguise effect
                    SREGameWorldComponent.perPlayerDarknessTime.put(civId, 42);
                    SceneTaskManager.assign(killer, SceneTaskManager.Type.PRAY);
                    killer.addEffect(new MobEffectInstance(ModEffects.DISGUISE, 200, 0, false, false, false));
                    DisguiseEffectSync.HAD_DISGUISE.put(kilId, Boolean.TRUE);

                    // 3) End round + simulate disconnect events
                    game.setGameStatus(SREGameWorldComponent.GameStatus.INACTIVE);
                    OnGameEnd.EVENT.invoker().onGameEnd(world, game);
                    helper.assertFalse(SREGameWorldComponent.perPlayerDarknessTime.containsKey(civId),
                            "OnGameEnd must clear perPlayerDarknessTime for round players (round " + round + ")");

                    SREGameWorldComponent.perPlayerDarknessTime.put(kilId, 17);
                    ServerPlayConnectionEvents.DISCONNECT.invoker().onPlayDisconnect(civilian.connection, world.getServer());
                    ServerPlayConnectionEvents.DISCONNECT.invoker().onPlayDisconnect(killer.connection, world.getServer());

                    helper.assertFalse(SREGameWorldComponent.perPlayerDarknessTime.containsKey(kilId),
                            "DISCONNECT must clear perPlayerDarknessTime (round " + round + ")");
                    helper.assertTrue(SceneTaskManager.activeCountForTest() == 0,
                            "DISCONNECT must clear SceneTaskManager entries (round " + round + ")");
                    helper.assertFalse(DisguiseEffectSync.HAD_DISGUISE.containsKey(kilId),
                            "DISCONNECT must clear DisguiseEffectSync state (round " + round + ")");

                    game.clearRoleMap(false);
                }
            }

            // Post-10-round global retention assertions
            ChunkSectionPaletteResetEngine.CacheStats cacheStats = ChunkSectionPaletteResetEngine.getCacheStats();
            helper.assertTrue(cacheStats.pinnedEntries() == 0,
                    "No reset template leases may remain pinned after 10 rounds: " + cacheStats);
            helper.assertTrue(cacheStats.currentBytes() <= cacheStats.maxCacheBytes(),
                    "Template cache must stay within byte budget: " + cacheStats);
            if (SRE.REPLAY_MANAGER != null) {
                SRE.REPLAY_MANAGER.flushPendingSaves();
            }
            helper.assertTrue(SceneTaskManager.activeCountForTest() == 0,
                    "SceneTaskManager must have 0 active entries after 10 rounds");

            helper.succeed();
        } finally {
            game.clearRoleMap(false);
            game.setGameStatus(previousStatus);
            SceneTaskManager.clearAll();
        }
    }
}
