// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import io.wifi.starrailexpress.content.block_entity.DoorBlockEntity;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.init.FunnyItems;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.utils.BlockUtils;
import org.agmas.noellesroles.utils.Pair;
import java.util.*;
public class LockEntityManager {
    private LockEntityManager() {
        canBeAffectedItems.add(TMMItems.KEY);
        canBeAffectedItems.add(TMMItems.LOCKPICK);
        canBeAffectedItems.add(ModItems.MASTER_KEY);
        canBeAffectedItems.add(ModItems.MASTER_KEY_P);
        canBeAffectedItems.add(ModItems.NOELL_PAPERCLIP);
        canBeAffectedItems.add(FunnyItems.BOWEN_BADGE);
        canBeUsedToUnLock.add(TMMItems.LOCKPICK);
        canBeUsedToUnLock.add(ModItems.MASTER_KEY);
        canBeUsedToUnLock.add(ModItems.MASTER_KEY_P);
        canBeUsedToUnLock.add(ModItems.NOELL_PAPERCLIP);
    };
    public static LockEntityManager getInstance() { return instance; }
    public void resetLockEntities() {
        cleanDeadEntities();
        lockEntities.values().forEach(stack -> stack.forEach(Entity::discard));
        lockEntities.clear();
    }
    public void cleanDeadEntities() {
        lockEntities.values().forEach(stack -> stack.removeIf(entity -> entity == null || entity.isRemoved()));
        lockEntities.entrySet().removeIf(entry -> entry.getValue().isEmpty());
    }
    public void cleanStackDeadEntities(Vec3i pos) {
        Stack<LockEntity> stack;
        if (lockEntities.containsKey(pos))
            stack = lockEntities.get(pos);
        else
            return;
        stack.removeIf(entity -> entity == null || entity.isRemoved());
        if (stack.isEmpty())
            lockEntities.remove(pos);
    }
    public LockEntity getLockEntity(Vec3i pos) {
        if (pos == null)
            return null;
        cleanStackDeadEntities(pos);
        if (lockEntities.containsKey(pos))
            return lockEntities.get(pos).peek();
        return null;
    }
    public void addLockEntity(Vec3i pos, LockEntity lockEntity) {
        cleanStackDeadEntities(pos);
        if (!lockEntities.containsKey(pos)) {
            Stack<LockEntity> stack = new Stack<>();
            lockEntities.put(pos, stack);
        }
        lockEntities.get(pos).push(lockEntity);
    }
    public void removeLockEntity(Vec3i pos) {
        cleanStackDeadEntities(pos);
        if (lockEntities.containsKey(pos)) {
            lockEntities.get(pos).peek().discard();
            lockEntities.get(pos).pop();
            if (lockEntities.get(pos).isEmpty()) { lockEntities.remove(pos); }
        }
    }
    public void removeLockEntity(Vec3i pos, LockEntity lockEntity) {
        cleanStackDeadEntities(pos);
        if (lockEntities.containsKey(pos)) {
            lockEntities.get(pos).remove(lockEntity);
            if (lockEntity != null)
                lockEntity.discard();
            if (lockEntities.get(pos).isEmpty()) { lockEntities.remove(pos); }
        }
    }
    public void removeLockEntity(Vec3i pos, int entityId) {
        cleanStackDeadEntities(pos);
        if (lockEntities.containsKey(pos)) {
            Iterator<LockEntity> iterator = lockEntities.get(pos).iterator();
            while (iterator.hasNext()) {
                LockEntity entity = iterator.next();
                if (entity.getId() == entityId) {
                    entity.discard();
                    iterator.remove();
                    break;
                }
            }
            if (lockEntities.get(pos).isEmpty()) { lockEntities.remove(pos); }
        }
    }
    public BlockPos getNearByLockPos(BlockPos checkPos, Level world) {
        BlockPos ans = null;
        if (this.getLockEntity(checkPos) != null) {
            ans = checkPos;
        } else if (world.getBlockEntity(checkPos.below()) instanceof DoorBlockEntity entity) {
            switch (entity.getFacing()) {
                case NORTH:
                case SOUTH:
                    if (this.getLockEntity(checkPos.east()) != null)
                        ans = checkPos.east();
                    else if (this.getLockEntity(checkPos.west()) != null) { ans = checkPos.west(); }
                    break;
                case EAST:
                case WEST:
                    if (this.getLockEntity(checkPos.north()) != null)
                        ans = checkPos.north();
                    else if (this.getLockEntity(checkPos.south()) != null) { ans = checkPos.south(); }
                    break;
                default:
                    break;
            }
        }
        return ans;
    }
    public static void setDoorLocked(Level world, DoorBlockEntity doorEntity, boolean trapped) {
        String currentKeyName = doorEntity.getKeyName();
        if (currentKeyName == null)
            currentKeyName = "";
        if (trapped) {
            doorEntity.setKeyName("locked:" + currentKeyName);
            if (world != null && !world.isClientSide) {
                doorEntity.sync();
            }
        } else {
            if (LockEntityManager.getInstance().getLockEntity(
                    LockEntityManager.getInstance().getNearByLockPos(doorEntity.getBlockPos().above(), world)) == null) {
                int index = currentKeyName.indexOf("locked:");
                if (index != -1) {
                    doorEntity.setKeyName(currentKeyName.substring(0, index) + currentKeyName.substring(index + 7));
                    if (world != null && !world.isClientSide) {
                        doorEntity.sync();
                    }
                }
            }
        }
    }
    public static boolean isDoorLocked(DoorBlockEntity door) { return door.getKeyName().contains("locked:"); }
    public static void lockNearByDoors(DoorBlockEntity door, Level world, boolean trapped) {
        Pair<DoorBlockEntity, DoorBlockEntity> nearByDoors = BlockUtils.getNeighbourDoor(door, world);
        if (nearByDoors.first != null) { LockEntityManager.setDoorLocked(world, nearByDoors.first, trapped); }
        if (nearByDoors.second != null) { LockEntityManager.setDoorLocked(world, nearByDoors.second, trapped); }
        LockEntityManager.setDoorLocked(world, door, trapped);
    }
    public ArrayList<Item> getCanBeAffectedItems() { return canBeAffectedItems; }
    public ArrayList<Item> getCanBeUsedToUnLock() { return canBeUsedToUnLock; }
    private static final LockEntityManager instance = new LockEntityManager();
    private static final Map<Vec3i, Stack<LockEntity>> lockEntities = new HashMap<>();
    private final ArrayList<Item> canBeAffectedItems = new ArrayList<>();
    private final ArrayList<Item> canBeUsedToUnLock = new ArrayList<>();
}
