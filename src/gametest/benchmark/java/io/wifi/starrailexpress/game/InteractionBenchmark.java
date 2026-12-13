package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity;
import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity.ConditionType;
import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity.TriggerCondition;
import io.wifi.starrailexpress.index.TMMBlocks;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** CPU cost of one batch of 50 block evaluations. Samples are not whole server ticks. */
public final class InteractionBenchmark implements FabricGameTest {
    private static final int SAMPLES = 6000;

    @GameTest(template = EMPTY_STRUCTURE, batch = "interaction_benchmark")
    public void mixedInteractions(GameTestHelper helper) {
        var world = helper.getLevel();
        var time = SREGameTimeComponent.KEY.get(world);
        int reset = time.getResetTime(), remaining = time.getTime();
        var origin = helper.absolutePos(new BlockPos(1, 1, 1));
        var players = new ArrayList<LifecycleGameTest.TestPlayer>();
        var state = TMMBlocks.ENTITY_INTERACTION_BLOCK.defaultBlockState();
        try {
            time.setResetTime(2000);
            time.setTime(1500);
            for (int count : new int[]{20, 40}) {
                while (players.size() < count) {
                    int index = players.size();
                    var player = new LifecycleGameTest.TestPlayer(world, "bench_" + index);
                    players.add(player);
                    player.setGameMode(GameType.ADVENTURE);
                    player.teleportTo(origin.getX() + (index % 8) + 0.5, origin.getY(), origin.getZ() + (index / 8) + 0.5);
                }
                helper.assertTrue(world.players().size() == count, "Unexpected players in benchmark");
                var blocks = new ArrayList<EntityInteractionBlockEntity>();
                for (int i = 0; i < 50; i++) {
                    var block = new EntityInteractionBlockEntity(origin.offset(i % 10, 0, i / 10), state);
                    var trigger = new TriggerCondition();
                    trigger.type = i < 20 ? ConditionType.CLICK_BLOCK
                            : i < 40 ? ConditionType.PASS_THROUGH : ConditionType.ALIVE_PLAYERS;
                    trigger.value = count;
                    block.updateFromServer(List.of(trigger), List.of(), 1);
                    blocks.add(block);
                }
                for (int round = 1; round <= 3; round++) {
                    for (int i = 0; i < 1000; i++) evaluate(world, state, blocks);
                    long[] nanos = new long[SAMPLES];
                    long sum = 0;
                    for (int i = 0; i < SAMPLES; i++) {
                        long start = System.nanoTime();
                        evaluate(world, state, blocks);
                        nanos[i] = System.nanoTime() - start;
                        sum += nanos[i];
                    }
                    Arrays.sort(nanos);
                    SRE.LOGGER.info(String.format(Locale.ROOT,
                            "[S3-BATCH] players=%d round=%d n=%d meanUs=%.3f p95Us=%.3f p99Us=%.3f",
                            count, round, SAMPLES, sum / (1000.0 * SAMPLES),
                            nanos[SAMPLES * 95 / 100 - 1] / 1000.0, nanos[SAMPLES * 99 / 100 - 1] / 1000.0));
                }
            }
        } finally {
            for (var player : players) player.close();
            time.setResetTime(reset);
            time.setTime(remaining);
        }
        helper.succeed();
    }

    private static void evaluate(ServerLevel world, BlockState state, List<EntityInteractionBlockEntity> blocks) {
        for (var block : blocks) EntityInteractionBlockEntity.tick(world, block.getBlockPos(), state, block);
    }
}
