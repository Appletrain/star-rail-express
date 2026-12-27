// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.cca;
import io.wifi.starrailexpress.contract.record.ReplayTelemetryEvents;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.Noellesroles;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
public class C4BackComponent implements AutoSyncedComponent {
    public static final ComponentKey<C4BackComponent> KEY = ComponentRegistry.getOrCreate(
        ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "c4_back"), C4BackComponent.class
    );
    private final Level level;
    private final Map<UUID, Long> carriers = new LinkedHashMap<>();
    private final Map<UUID, UUID> planters = new LinkedHashMap<>();
    private final Map<UUID, Long> readOnlyCarriers = Collections.unmodifiableMap(carriers);
    private final Map<UUID, Long> plantedAt = new LinkedHashMap<>();
    private static final int C4_FIRST_BEEP_SECONDS = 3;
    private static final int C4_FUSE_SECONDS = 15;
    public C4BackComponent(Level level) { this.level = level; }
    public boolean hasC4(UUID uuid) { return uuid != null && carriers.containsKey(uuid); }
    public static boolean hasC4(Entity entity) {
        if (!(entity instanceof Player player)) return false;
        C4BackComponent comp = KEY.getNullable(player.level());
        return comp != null && comp.hasC4(player.getUUID());
    }
    public Map<UUID, Long> getCarriers() { return readOnlyCarriers; }
    public boolean addC4(UUID uuid, UUID planter) { return addC4(uuid, C4_FUSE_SECONDS * 20L, planter); }
    public boolean addC4(UUID uuid, long fuseTicks, UUID planter) {
        if (uuid == null || carriers.containsKey(uuid)) return false;
        long firstBeepDelayTicks = Math.max(0L, (long) C4_FIRST_BEEP_SECONDS * 20L);
        long detonationAt = level.getGameTime() + firstBeepDelayTicks + Math.max(1L, fuseTicks);
        carriers.put(uuid, detonationAt);
        plantedAt.put(uuid, level.getGameTime());
        if (planter != null) planters.put(uuid, planter);
        KEY.sync(this.level);
        if (level instanceof net.minecraft.server.level.ServerLevel server) {
            var carrier = server.getPlayerByUUID(uuid);
            ReplayTelemetryEvents.EVENT.invoker().planted(server, planter, uuid, carrier == null ? null : carrier.position());
        }
        return true;
    }
    public UUID getPlanter(UUID carrierUuid) { return planters.get(carrierUuid); }
    public boolean removeC4(UUID uuid) {
        if (uuid == null || carriers.remove(uuid) == null) return false;
        plantedAt.remove(uuid);
        planters.remove(uuid);
        KEY.sync(this.level);
        return true;
    }
    public boolean clearAll() {
        if (carriers.isEmpty()) return false;
        carriers.clear();
        plantedAt.clear();
        planters.clear();
        KEY.sync(this.level);
        return true;
    }
    public long ticksUntilDetonation(UUID uuid) {
        Long t = carriers.get(uuid);
        if (t == null) return -1L;
        return Math.max(0L, t - level.getGameTime());
    }
    public long ticksSincePlant(UUID uuid) {
        Long t = plantedAt.get(uuid);
        if (t == null) return Long.MAX_VALUE;
        return Math.max(0L, level.getGameTime() - t);
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        carriers.clear();
        plantedAt.clear();
        planters.clear();
        ListTag list = tag.getList("carriers", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            String uuidStr = entry.getString("uuid");
            long detonationAt = entry.getLong("detonation_tick");
            long plantedTick = entry.contains("planted_tick")
                ? entry.getLong("planted_tick")
                : detonationAt - ((long) C4_FIRST_BEEP_SECONDS + (long) C4_FUSE_SECONDS) * 20L;
            if (uuidStr == null || uuidStr.isEmpty()) continue;
            try {
                UUID uuid = UUID.fromString(uuidStr);
                carriers.put(uuid, detonationAt);
                plantedAt.put(uuid, plantedTick);
                if (entry.contains("planter")) { planters.put(uuid, UUID.fromString(entry.getString("planter"))); }
            } catch (IllegalArgumentException ignored) {
            }
        }
    }
    @Override public void writeSyncPacket(net.minecraft.network.RegistryFriendlyByteBuf buf, ServerPlayer recipient) {
        // The renderer needs only the carrier set. Timers and attribution stay in the level save.
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (UUID id : carriers.keySet()) {
            CompoundTag entry = new CompoundTag();
            entry.putString("uuid", id.toString());
            list.add(entry);
        }
        tag.put("carriers", list);
        buf.writeNbt(tag);
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Long> e : carriers.entrySet()) {
            CompoundTag entry = new CompoundTag();
            entry.putString("uuid", e.getKey().toString());
            entry.putLong("detonation_tick", e.getValue());
            entry.putLong("planted_tick", plantedAt.getOrDefault(e.getKey(), level.getGameTime()));
            UUID planter = planters.get(e.getKey());
            if (planter != null) entry.putString("planter", planter.toString());
            list.add(entry);
        }
        tag.put("carriers", list);
    }
    public static C4BackComponent getInstance(ServerPlayer player) { return C4BackComponent.KEY.get(player.level()); }
}
