// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.cca;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleComponent;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
public class SREPlayerNunchuckComponent implements RoleComponent, ServerTickingComponent {
    public static final ComponentKey<SREPlayerNunchuckComponent> KEY = ComponentRegistry.getOrCreate(
            SRE.id("player_nunchuck"), SREPlayerNunchuckComponent.class);
    public final Player player;
    private final Map<UUID, HitRecord> hitRecords = new HashMap<>();
    private AttackRecord attackRecord = null;
    private final Map<Integer, Long> moveCooldowns = new HashMap<>();
    public SREPlayerNunchuckComponent(Player player) { this.player = player; }
    public void recordHit(UUID attackerId, int damageType, boolean nearBlock) {
        HitRecord record = new HitRecord();
        record.attackerId = attackerId;
        record.damageType = damageType;
        record.nearBlock = nearBlock;
        record.lastHitTime = ((net.minecraft.server.level.ServerPlayer) player).serverLevel().getGameTime();
        record.hitCount = 1;
        hitRecords.remove(attackerId);
        hitRecords.put(attackerId, record);
        KEY.sync(this.player);
    }
    public void incrementHitCount(UUID attackerId) {
        HitRecord record = hitRecords.get(attackerId);
        if (record != null) {
            record.hitCount++;
            record.lastHitTime = ((net.minecraft.server.level.ServerPlayer) player).serverLevel().getGameTime();
            KEY.sync(this.player);
        }
    }
    public HitRecord getHitRecord(UUID attackerId) { return hitRecords.get(attackerId); }
    public void clearHitRecord(UUID attackerId) {
        hitRecords.remove(attackerId);
        KEY.sync(this.player);
    }
    public void clearAllRecords() {
        hitRecords.clear();
        KEY.sync(this.player);
    }
    public void recordAttack() {
        long currentTime = ((net.minecraft.server.level.ServerPlayer) player).serverLevel().getGameTime();
        attackRecord = new AttackRecord();
        attackRecord.lastAttackTime = currentTime;
        attackRecord.attackCount = 1;
        KEY.sync(this.player);
    }
    public void incrementAttackCount() {
        if (attackRecord != null) {
            attackRecord.attackCount++;
            attackRecord.lastAttackTime = ((net.minecraft.server.level.ServerPlayer) player).serverLevel().getGameTime();
            KEY.sync(this.player);
        }
    }
    public AttackRecord getAttackRecord() { return attackRecord; }
    public void resetAttackRecord() {
        attackRecord = null;
        KEY.sync(this.player);
    }
    public boolean isMoveOnCooldown(int direction, long cooldownTicks) {
        Long lastUseTime = moveCooldowns.get(direction);
        if (lastUseTime == null) { return false; }
        long currentTime = ((net.minecraft.server.level.ServerPlayer) player).serverLevel().getGameTime();
        return currentTime - lastUseTime < cooldownTicks;
    }
    public void recordMoveUse(int direction) {
        long currentTime = ((net.minecraft.server.level.ServerPlayer) player).serverLevel().getGameTime();
        moveCooldowns.put(direction, currentTime);
        KEY.sync(this.player);
    }
    @Override public void serverTick() {
        long currentTime = ((net.minecraft.server.level.ServerPlayer) player).serverLevel().getGameTime();
        long timeout = 140;
        hitRecords.entrySet().removeIf(entry -> {
            HitRecord record = entry.getValue();
            if (currentTime - record.lastHitTime > timeout) { return true; }
            return false;
        });
        if (attackRecord != null) {
            if (currentTime - attackRecord.lastAttackTime > timeout) { attackRecord = null; }
        }
        moveCooldowns.entrySet().removeIf(entry -> {
            return currentTime - entry.getValue() > timeout;
        });
        if (!hitRecords.isEmpty() && currentTime % 20 == 0) { KEY.sync(this.player); }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registryLookup) {
        CompoundTag recordsTag = new CompoundTag();
        for (Map.Entry<UUID, HitRecord> entry : hitRecords.entrySet()) {
            CompoundTag recordTag = new CompoundTag();
            recordTag.putUUID("attacker_id", entry.getValue().attackerId);
            recordTag.putInt("damage_type", entry.getValue().damageType);
            recordTag.putBoolean("near_block", entry.getValue().nearBlock);
            recordTag.putLong("last_hit_time", entry.getValue().lastHitTime);
            recordTag.putInt("hit_count", entry.getValue().hitCount);
            recordsTag.put(entry.getKey().toString(), recordTag);
        }
        tag.put("hit_records", recordsTag);
        if (attackRecord != null) {
            CompoundTag attackTag = new CompoundTag();
            attackTag.putLong("last_attack_time", attackRecord.lastAttackTime);
            attackTag.putInt("attack_count", attackRecord.attackCount);
            tag.put("attack_record", attackTag);
        }
        CompoundTag moveCooldownsTag = new CompoundTag();
        for (Map.Entry<Integer, Long> entry : moveCooldowns.entrySet()) {
            moveCooldownsTag.putLong(String.valueOf(entry.getKey()), entry.getValue());
        }
        tag.put("move_cooldowns", moveCooldownsTag);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registryLookup) {
        hitRecords.clear();
        if (tag.contains("hit_records", Tag.TAG_COMPOUND)) {
            CompoundTag recordsTag = tag.getCompound("hit_records");
            for (String key : recordsTag.getAllKeys()) {
                CompoundTag recordTag = recordsTag.getCompound(key);
                HitRecord record = new HitRecord();
                record.attackerId = recordTag.getUUID("attacker_id");
                record.damageType = recordTag.getInt("damage_type");
                record.nearBlock = recordTag.getBoolean("near_block");
                record.lastHitTime = recordTag.getLong("last_hit_time");
                record.hitCount = recordTag.getInt("hit_count");
                hitRecords.put(UUID.fromString(key), record);
            }
        }
        if (tag.contains("attack_record", Tag.TAG_COMPOUND)) {
            CompoundTag attackTag = tag.getCompound("attack_record");
            attackRecord = new AttackRecord();
            attackRecord.lastAttackTime = attackTag.getLong("last_attack_time");
            attackRecord.attackCount = attackTag.getInt("attack_count");
        }
        if (tag.contains("move_cooldowns", Tag.TAG_COMPOUND)) {
            CompoundTag moveCooldownsTag = tag.getCompound("move_cooldowns");
            for (String key : moveCooldownsTag.getAllKeys()) {
                moveCooldowns.put(Integer.parseInt(key), moveCooldownsTag.getLong(key));
            }
        }
    }
    public static class HitRecord {
        public UUID attackerId;
        public int damageType;
        public boolean nearBlock;
        public long lastHitTime;
        public int hitCount;
    }
    public static class AttackRecord {
        public long lastAttackTime;
        public int attackCount;
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public Player getPlayer() { return this.player; }
    @Override public void init() { this.clearAllRecords(); }
    @Override public void clear() { this.init(); }
}
