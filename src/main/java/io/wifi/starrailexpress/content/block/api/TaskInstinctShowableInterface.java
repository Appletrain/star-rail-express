// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.block.api;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
public interface TaskInstinctShowableInterface {
    @Environment(EnvType.CLIENT)
    boolean shouldRenderTaskInstinct(Level level, BlockState state, BlockPos pos, Player player);
    @Environment(EnvType.CLIENT)
    java.awt.Color taskInstinctRenderColor(BlockState state, BlockPos pos, Player player);
    public default int taskInstinctId() { return 1145; }
}
