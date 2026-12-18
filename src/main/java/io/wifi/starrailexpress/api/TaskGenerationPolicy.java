package io.wifi.starrailexpress.api;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent.Task;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent.TrainTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.function.Function;

/** Single owner of the combined task pool. A null result is an intentional empty draw. */
public interface TaskGenerationPolicy {
    @Nullable TrainTask select(SREPlayerTaskComponent component, Set<String> disabled,
                               Set<String> enabledScenes, Function<Task, TrainTask> originalFactory);
    default boolean forceSleep(Player player) { return false; }
    default void reset(Player player) {}
    default void tick(Player player) {}
    default void mapLoaded(ServerLevel level, boolean success) {}
    default void taskBlocksReady(ServerLevel level, AreasWorldComponent areas) {}
    default boolean exerciseFloor(Block block) { return block == Blocks.BLACK_CONCRETE; }
}
