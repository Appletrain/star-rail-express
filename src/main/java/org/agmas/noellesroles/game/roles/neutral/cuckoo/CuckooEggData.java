// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.cuckoo;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public class CuckooEggData {
    public static class EggInfo {
        public final UUID ownerUuid;
        public int breakProgress;
        public transient Entity eggEntity;
        public EggInfo(UUID ownerUuid) {
            this.ownerUuid = ownerUuid;
            this.breakProgress = 0;
            this.eggEntity = null;
        }
    }
    private static final Map<UUID, EggInfo> EGGS = new ConcurrentHashMap<>();
    private static final Set<UUID> CLIENT_EGGS = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> CLIENT_OWNED_EGGS = ConcurrentHashMap.newKeySet();
    public static void registerEgg(Entity eggEntity, UUID ownerUuid) {
        if (eggEntity == null || ownerUuid == null) return;
        EggInfo info = new EggInfo(ownerUuid);
        info.eggEntity = eggEntity;
        EGGS.put(eggEntity.getUUID(), info);
    }
    public static boolean isCuckooEgg(Entity entity) { return entity != null && EGGS.containsKey(entity.getUUID()); }
    public static Map<UUID, EggInfo> getAllEggs() { return EGGS; }
    public static void reset() {
        EGGS.clear();
        CLIENT_EGGS.clear();
        CLIENT_OWNED_EGGS.clear();
    }
    public static void discardOwnedEggs(UUID owner) {
        if (owner == null) return;
        var iter = EGGS.entrySet().iterator();
        while (iter.hasNext()) {
            var entry = iter.next();
            EggInfo info = entry.getValue();
            if (info != null && owner.equals(info.ownerUuid)) {
                Entity egg = info.eggEntity;
                if (egg != null && !egg.isRemoved() && !egg.level().isClientSide()) {
                    egg.remove(Entity.RemovalReason.DISCARDED);
                }
                iter.remove();
            }
        }
    }
    public static int countOwnedEggs(UUID owner) {
        if (owner == null) return 0;
        int count = 0;
        for (EggInfo info : EGGS.values()) {
            if (info != null && owner.equals(info.ownerUuid)
                    && info.eggEntity != null && !info.eggEntity.isRemoved()) {
                count++;
            }
        }
        return count;
    }
    public static boolean hasNearbyEgg(net.minecraft.world.level.Level level, AABB aabb) {
        if (level == null || aabb == null) return false;
        for (Entity e : level.getEntities(null, aabb)) { if (isCuckooEgg(e)) return true; }
        return false;
    }
    public static boolean isOwnEggClient(Entity entity) {
        return entity != null && CLIENT_OWNED_EGGS.contains(entity.getUUID());
    }
    public static void readClientSync(CompoundTag tag) {
        CLIENT_EGGS.clear();
        CLIENT_OWNED_EGGS.clear();
        if (tag == null) return;
        ListTag eggList = tag.getList("CuckooEggs", CompoundTag.TAG_COMPOUND);
        for (int i = 0; i < eggList.size(); i++) {
            CompoundTag eggTag = eggList.getCompound(i);
            if (!eggTag.hasUUID("UUID")) continue;
            UUID eggUuid = eggTag.getUUID("UUID");
            boolean owned = eggTag.getBoolean("Owned");
            CLIENT_EGGS.add(eggUuid);
            if (owned) CLIENT_OWNED_EGGS.add(eggUuid);
        }
    }
    public static void writeServerSync(CompoundTag tag, UUID ownerUuid) {
        ListTag eggList = new ListTag();
        for (Map.Entry<UUID, EggInfo> entry : EGGS.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) continue;
            CompoundTag eggTag = new CompoundTag();
            eggTag.putUUID("UUID", entry.getKey());
            eggTag.putBoolean("Owned", ownerUuid != null && ownerUuid.equals(entry.getValue().ownerUuid));
            eggList.add(eggTag);
        }
        tag.put("CuckooEggs", eggList);
    }
}
