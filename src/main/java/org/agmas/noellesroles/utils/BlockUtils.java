// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.utils;
import io.wifi.starrailexpress.content.block_entity.DoorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
public class BlockUtils {
    public static Pair<DoorBlockEntity,DoorBlockEntity> getNeighbourDoor(DoorBlockEntity door, Level world){
        Pair<DoorBlockEntity, DoorBlockEntity> ansPair = new Pair<>(null, null);
        if(door == null)
            return ansPair;
        BlockPos curDoorEntityPos = door.getBlockPos();
        switch (door.getFacing()) {
            case NORTH:
                if (world.getBlockEntity(curDoorEntityPos.east()) instanceof DoorBlockEntity right)
                    ansPair.second = right;
                if (world.getBlockEntity(curDoorEntityPos.west()) instanceof DoorBlockEntity left)
                    ansPair.first = left;
                break;
            case SOUTH:
                if (world.getBlockEntity(curDoorEntityPos.east()) instanceof DoorBlockEntity left)
                    ansPair.first = left;
                if (world.getBlockEntity(curDoorEntityPos.west()) instanceof DoorBlockEntity right)
                    ansPair.second = right;
                break;
            case EAST:
                if (world.getBlockEntity(curDoorEntityPos.north()) instanceof DoorBlockEntity left)
                    ansPair.first = left;
                if (world.getBlockEntity(curDoorEntityPos.south()) instanceof DoorBlockEntity right)
                    ansPair.second = right;
                break;
            case WEST:
                if (world.getBlockEntity(curDoorEntityPos.north()) instanceof DoorBlockEntity right)
                    ansPair.second = right;
                if (world.getBlockEntity(curDoorEntityPos.south()) instanceof DoorBlockEntity left)
                    ansPair.first = left;
                break;
            default:
                break;
        }
        return ansPair;
    }
}
