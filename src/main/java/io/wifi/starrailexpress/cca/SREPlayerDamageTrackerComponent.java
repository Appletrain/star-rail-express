// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.cca;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleComponent;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public class SREPlayerDamageTrackerComponent implements RoleComponent, ServerTickingComponent {
    public static final ComponentKey<SREPlayerDamageTrackerComponent> KEY =
            ComponentRegistry.getOrCreate(SRE.id("player_damage_tracker"), SREPlayerDamageTrackerComponent.class
            );
    private final Player player;
    private final ConcurrentHashMap<UUID, DamageRecord> recentDamages = new ConcurrentHashMap<>();
    private static final int DAMAGE_TRACKING_WINDOW = 200;
    public SREPlayerDamageTrackerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public void init() { recentDamages.clear(); }
    @Override public void clear() { init(); }
    public static void recordDamage(Player hurtPlayer, boolean isPlayerDamage, UUID attackerUuid) {
        SREPlayerDamageTrackerComponent component = KEY.get(hurtPlayer);
        if (component != null) { component.addDamageRecord(isPlayerDamage, attackerUuid); }
    }
    private void addDamageRecord(boolean isPlayerDamage, UUID attackerUuid) {
        DamageRecord record = new DamageRecord(System.currentTimeMillis(), isPlayerDamage, attackerUuid,
                player.level().getGameTime()
        );
        recentDamages.put(player.getUUID(), record);
    }
    public static boolean hasPlayerDamage(Player checkPlayer, long currentGameTime) {
        SREPlayerDamageTrackerComponent component = KEY.get(checkPlayer);
        if (component == null) return false;
        return component.checkPlayerDamage(checkPlayer.getUUID(), currentGameTime);
    }
    private boolean checkPlayerDamage(UUID playerUuid, long currentGameTime) {
        DamageRecord record = recentDamages.get(playerUuid);
        if (record == null) return false;
        if (currentGameTime - record.gameTime > DAMAGE_TRACKING_WINDOW) {
            recentDamages.remove(playerUuid);
            return false;
        }
        return record.isPlayerDamage;
    }
    public static boolean hasNonPlayerDamage(Player checkPlayer, long currentGameTime) {
        SREPlayerDamageTrackerComponent component = KEY.get(checkPlayer);
        if (component == null) return false;
        return component.checkNonPlayerDamage(checkPlayer.getUUID(), currentGameTime);
    }
    private boolean checkNonPlayerDamage(UUID playerUuid, long currentGameTime) {
        DamageRecord record = recentDamages.get(playerUuid);
        if (record == null) return false;
        if (currentGameTime - record.gameTime > DAMAGE_TRACKING_WINDOW) {
            recentDamages.remove(playerUuid);
            return false;
        }
        return !record.isPlayerDamage;
    }
    @Override public void serverTick() {
        long currentGameTime = player.level().getGameTime();
        recentDamages.entrySet().removeIf(entry -> {
            DamageRecord record = entry.getValue();
            return currentGameTime - record.gameTime > DAMAGE_TRACKING_WINDOW;
        });
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registryLookup) {
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registryLookup) {
    }
    @Override public void readFromNbt(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registryLookup) {
        recentDamages.clear();
    }
    @Override public void writeToNbt(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registryLookup) {
    }
    private record DamageRecord(long timestamp, boolean isPlayerDamage, UUID attackerUuid, long gameTime
    ) {}
}
