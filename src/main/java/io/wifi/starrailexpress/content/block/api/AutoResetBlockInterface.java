// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.block.api;
import io.wifi.starrailexpress.game.GameUtils.BlockEntityInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
public interface AutoResetBlockInterface {
    BlockState onResetBlockState(ServerLevel level, BlockState state, BlockPos pos);
    BlockEntityInfo onResetBlockEntity(ServerLevel level, BlockState state, BlockEntity blockEntity, BlockPos pos);
}
