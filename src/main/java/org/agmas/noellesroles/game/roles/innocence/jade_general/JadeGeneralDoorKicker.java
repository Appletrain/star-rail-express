// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.jade_general;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import io.wifi.starrailexpress.content.block.TicketGateBlock;
import io.wifi.starrailexpress.content.block.UpSmallDoorBlock;
import io.wifi.starrailexpress.content.block_entity.SmallDoorBlockEntity;
import io.wifi.starrailexpress.content.block_entity.TicketGateBlockEntity;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.agmas.noellesroles.content.entity.LockEntityManager;
import org.agmas.noellesroles.content.item.AlarmTrapItem;
import org.agmas.noellesroles.content.item.ReinforcementItem;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Unconditionally breaks open any closed door along the Jade General's flying kick path
 * (SmallDoorBlock family and vanilla DoorBlock family including TicketGateBlock),
 * clearing locks, reinforcement, alarm traps and lockpick jams, leaving doors pried open like a crowbar.
 */
final class JadeGeneralDoorKicker {
    private JadeGeneralDoorKicker() {}

    static void kickOpenNearbyDoors(ServerPlayer sp) {
        if (!(sp.level() instanceof ServerLevel level)) return;
        BlockPos base = sp.blockPosition();
        BlockPos.MutableBlockPos scanPos = new BlockPos.MutableBlockPos();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = 0; dy <= 2; dy++) {
                    scanPos.set(base.getX() + dx, base.getY() + dy, base.getZ() + dz);
                    openBlock(sp, level, scanPos);
                }
            }
        }
        float yawRad = (float) Math.toRadians(sp.getYRot());
        double dirX = -Math.sin(yawRad);
        double dirZ = Math.cos(yawRad);
        for (double dist = 1.5D; dist <= 2.5D; dist += 0.5D) {
            int fx = Mth.floor(sp.getX() + dirX * dist);
            int fz = Mth.floor(sp.getZ() + dirZ * dist);
            for (int dy = 0; dy <= 2; dy++) {
                scanPos.set(fx, base.getY() + dy, fz);
                openBlock(sp, level, scanPos);
            }
        }
    }

    static void openBlock(ServerPlayer sp, ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        Block block = state.getBlock();
        if (block instanceof SmallDoorBlock doorBlock) {
            breakOpenSmallDoor(sp, level, doorBlock, state, pos);
        } else if (block instanceof DoorBlock doorBlock) {
            breakOpenVanillaDoor(sp, level, doorBlock, state, pos);
        }
    }

    static boolean needsForceBreakOpen(BlockState lowerState, SmallDoorBlockEntity doorEntity) {
        boolean isOpen = doorEntity.isOpen()
                && lowerState.getOptionalValue(BlockStateProperties.OPEN).orElse(false);
        return !isOpen;
    }

    private static void breakOpenSmallDoor(ServerPlayer sp, ServerLevel level, SmallDoorBlock doorBlock,
            BlockState state, BlockPos pos) {
        BlockPos lowerPos = doorBlock.getLowerHalfPos(state, pos);
        BlockState lowerState = level.getBlockState(lowerPos);
        if (!(lowerState.getBlock() instanceof SmallDoorBlock lowerDoor)) return;
        if (!(level.getBlockEntity(lowerPos) instanceof SmallDoorBlockEntity doorEntity)) return;
        if (!needsForceBreakOpen(lowerState, doorEntity)) return;
        List<SmallDoorBlockEntity> linkedDoors = collectLinkedSmallDoors(level, lowerDoor, lowerState, lowerPos, doorEntity);
        for (int i = 0; i < linkedDoors.size(); i++) {
            SmallDoorBlockEntity member = linkedDoors.get(i);
            AlarmTrapItem.triggerAlarmTrap(member, level);
            ReinforcementItem.consumeReinforcement(member);
            clearDoorLocks(level, member);
            member.setJammed(0);
            member.setCooldown(0);
            member.blast(i > 0);
        }
        level.playSound(null, lowerPos, TMMSounds.ITEM_CROWBAR_PRY, SoundSource.BLOCKS, 2.5f, 1f);
        if (sp != null && SRE.REPLAY_MANAGER != null) {
            SRE.REPLAY_MANAGER.recordDoorPry(sp.getUUID(), lowerPos);
        }
    }

    private static List<SmallDoorBlockEntity> collectLinkedSmallDoors(ServerLevel level, SmallDoorBlock lowerDoor,
            BlockState lowerState, BlockPos lowerPos, SmallDoorBlockEntity primaryEntity) {
        List<SmallDoorBlockEntity> doors = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        doors.add(primaryEntity);
        seen.add(lowerPos.immutable());
        Direction facing = lowerState.getValue(SmallDoorBlock.FACING);
        if (lowerDoor instanceof UpSmallDoorBlock) {
            collectUpDoorLine(level, lowerDoor, lowerPos, facing.getCounterClockWise(), facing.getAxis(), doors, seen);
            collectUpDoorLine(level, lowerDoor, lowerPos, facing.getClockWise(), facing.getAxis(), doors, seen);
        } else {
            BlockPos neighborPos = lowerPos.relative(facing.getCounterClockWise());
            BlockState neighborState = level.getBlockState(neighborPos);
            if (neighborState.is(lowerDoor)
                    && neighborState.getValue(SmallDoorBlock.HALF) == DoubleBlockHalf.LOWER
                    && neighborState.getValue(SmallDoorBlock.FACING).getOpposite() == facing
                    && level.getBlockEntity(neighborPos) instanceof SmallDoorBlockEntity neighborEntity
                    && seen.add(neighborPos.immutable())) {
                doors.add(neighborEntity);
            }
        }
        return doors;
    }

    private static void collectUpDoorLine(ServerLevel level, SmallDoorBlock lowerDoor, BlockPos startPos,
            Direction stepDir, Direction.Axis requiredAxis, List<SmallDoorBlockEntity> doors, Set<BlockPos> seen) {
        BlockPos currentPos = startPos.relative(stepDir);
        for (int count = 0; count <= UpSmallDoorBlock.EXPAND_MAX; count++) {
            BlockState neighborState = level.getBlockState(currentPos);
            if (!neighborState.is(lowerDoor)
                    || neighborState.getValue(SmallDoorBlock.HALF) != DoubleBlockHalf.LOWER
                    || neighborState.getValue(SmallDoorBlock.FACING).getAxis() != requiredAxis) {
                break;
            }
            if (level.getBlockEntity(currentPos) instanceof SmallDoorBlockEntity neighborEntity
                    && seen.add(currentPos.immutable())) {
                doors.add(neighborEntity);
            }
            currentPos = currentPos.relative(stepDir);
        }
    }

    private static void clearDoorLocks(ServerLevel level, SmallDoorBlockEntity door) {
        LockEntityManager locks = LockEntityManager.getInstance();
        BlockPos upperPos = door.getBlockPos().above();
        for (int guard = 0; guard < 16; guard++) {
            BlockPos lockPos = locks.getNearByLockPos(upperPos, level);
            if (lockPos == null) {
                break;
            }
            locks.removeLockEntity(lockPos);
        }
        LockEntityManager.lockNearByDoors(door, level, false);
        String keyName = door.getKeyName();
        if (keyName != null && keyName.contains("locked:")) {
            door.setKeyName(keyName.replace("locked:", ""));
            door.sync();
        }
    }

    private static void breakOpenVanillaDoor(ServerPlayer sp, ServerLevel level, DoorBlock doorBlock,
            BlockState state, BlockPos pos) {
        BlockPos lowerPos = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
        BlockState lowerState = level.getBlockState(lowerPos);
        if (!(lowerState.getBlock() instanceof DoorBlock lowerDoor)) return;
        if (lowerState.getValue(DoorBlock.OPEN)) return;
        List<BlockPos> targets = new ArrayList<>(2);
        targets.add(lowerPos.immutable());
        Direction facing = lowerState.getValue(DoorBlock.FACING);
        DoorHingeSide hinge = lowerState.getValue(DoorBlock.HINGE);
        for (Direction side : new Direction[]{ facing.getClockWise(), facing.getCounterClockWise() }) {
            BlockPos neighborPos = lowerPos.relative(side);
            BlockState neighborState = level.getBlockState(neighborPos);
            if (neighborState.is(lowerDoor)
                    && neighborState.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER
                    && neighborState.getValue(DoorBlock.FACING) == facing
                    && neighborState.getValue(DoorBlock.HINGE) != hinge
                    && !neighborState.getValue(DoorBlock.OPEN)) {
                targets.add(neighborPos.immutable());
            }
        }
        for (BlockPos targetPos : targets) {
            BlockState targetState = level.getBlockState(targetPos);
            if (!(targetState.getBlock() instanceof DoorBlock targetDoor) || targetState.getValue(DoorBlock.OPEN)) {
                continue;
            }
            if (targetDoor instanceof TicketGateBlock) {
                level.setBlock(targetPos, targetState.setValue(DoorBlock.OPEN, true),
                        Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE);
                BlockState upperState = level.getBlockState(targetPos.above());
                if (upperState.is(targetDoor)) {
                    level.setBlock(targetPos.above(), upperState.setValue(DoorBlock.OPEN, true),
                            Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE);
                }
                if (level.getBlockEntity(targetPos) instanceof TicketGateBlockEntity gate) {
                    gate.blast();
                }
            } else {
                targetDoor.setOpen(sp, level, targetState, targetPos, true);
                BlockState upperState = level.getBlockState(targetPos.above());
                if (upperState.is(targetDoor) && !upperState.getValue(DoorBlock.OPEN)) {
                    level.setBlock(targetPos.above(), upperState.setValue(DoorBlock.OPEN, true),
                            Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
        level.playSound(null, lowerPos, TMMSounds.ITEM_CROWBAR_PRY, SoundSource.BLOCKS, 2.5f, 1f);
        if (sp != null && SRE.REPLAY_MANAGER != null) {
            SRE.REPLAY_MANAGER.recordDoorPry(sp.getUUID(), lowerPos);
        }
    }
}
