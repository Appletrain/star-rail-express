// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.shop;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Per-player shop purchase cooldown ledger, fully decoupled from Minecraft's item usage {@code ItemCooldowns}.
 * Uses relative {@code (remainingTicks, durationTicks)} for network sync so client/server tick offsets cannot skew timers.
 */
public final class ShopPurchaseCooldownTracker {
    public static final int MAX_SYNC_ENTRIES = 128;
    public static final int MAX_COOLDOWN_TICKS = 20 * 3600;

    private record Entry(long startTick, long endTick) {
    }

    private final Map<ResourceLocation, Entry> cooldowns = new LinkedHashMap<>();
    private long currentTick = 0L;

    public void tick() {
        this.currentTick++;
        if (this.cooldowns.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<ResourceLocation, Entry>> it = this.cooldowns.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue().endTick <= this.currentTick) {
                it.remove();
            }
        }
    }

    public boolean isEmpty() {
        pruneExpired();
        return this.cooldowns.isEmpty();
    }

    public int size() {
        pruneExpired();
        return this.cooldowns.size();
    }

    public boolean isOnCooldown(@Nullable ResourceLocation itemId) {
        return getRemainingTicks(itemId) > 0;
    }

    public int getRemainingTicks(@Nullable ResourceLocation itemId) {
        if (itemId == null) {
            return 0;
        }
        Entry entry = this.cooldowns.get(itemId);
        if (entry == null) {
            return 0;
        }
        long remaining = entry.endTick - this.currentTick;
        if (remaining <= 0L) {
            this.cooldowns.remove(itemId);
            return 0;
        }
        return (int) Math.min(Integer.MAX_VALUE, remaining);
    }

    public int getRemainingSeconds(@Nullable ResourceLocation itemId) {
        int remainingTicks = getRemainingTicks(itemId);
        return remainingTicks <= 0 ? 0 : (remainingTicks + 19) / 20;
    }

    public float getCooldownPercent(@Nullable ResourceLocation itemId, float partialTick) {
        if (itemId == null) {
            return 0.0f;
        }
        Entry entry = this.cooldowns.get(itemId);
        if (entry == null) {
            return 0.0f;
        }
        long remainingTicks = entry.endTick - this.currentTick;
        if (remainingTicks <= 0L) {
            this.cooldowns.remove(itemId);
            return 0.0f;
        }
        float total = (float) (entry.endTick - entry.startTick);
        if (total <= 0.0f) {
            return 0.0f;
        }
        float remaining = (float) entry.endTick - ((float) this.currentTick + Math.max(0.0f, partialTick));
        return Mth.clamp(remaining / total, 0.0f, 1.0f);
    }

    public boolean addCooldown(@Nullable ResourceLocation itemId, int durationTicks) {
        if (itemId == null) {
            return false;
        }
        if (durationTicks <= 0) {
            return removeCooldown(itemId);
        }
        int clamped = Math.min(durationTicks, MAX_COOLDOWN_TICKS);
        this.cooldowns.put(itemId, new Entry(this.currentTick, this.currentTick + clamped));
        return true;
    }

    public boolean removeCooldown(@Nullable ResourceLocation itemId) {
        if (itemId == null) {
            return false;
        }
        return this.cooldowns.remove(itemId) != null;
    }

    public boolean clear() {
        boolean hadEntries = !this.cooldowns.isEmpty();
        this.cooldowns.clear();
        return hadEntries;
    }

    public void writeToNbt(@NotNull CompoundTag parent, @NotNull String key) {
        pruneExpired();
        if (this.cooldowns.isEmpty()) {
            return;
        }
        CompoundTag tag = new CompoundTag();
        int written = 0;
        for (Map.Entry<ResourceLocation, Entry> mapEntry : this.cooldowns.entrySet()) {
            if (written >= MAX_SYNC_ENTRIES) {
                break;
            }
            Entry entry = mapEntry.getValue();
            long remaining = entry.endTick - this.currentTick;
            if (remaining <= 0L) {
                continue;
            }
            int remainingInt = (int) Math.min(MAX_COOLDOWN_TICKS, remaining);
            int durationInt = (int) Math.max(remainingInt, Math.min(MAX_COOLDOWN_TICKS, entry.endTick - entry.startTick));
            tag.putIntArray(mapEntry.getKey().toString(), new int[]{remainingInt, durationInt});
            written++;
        }
        if (!tag.isEmpty()) {
            parent.put(key, tag);
        }
    }

    public void readFromNbt(@NotNull CompoundTag parent, @NotNull String key) {
        this.cooldowns.clear();
        if (!parent.contains(key, CompoundTag.TAG_COMPOUND)) {
            return;
        }
        CompoundTag tag = parent.getCompound(key);
        int loaded = 0;
        for (String rawKey : tag.getAllKeys()) {
            if (loaded >= MAX_SYNC_ENTRIES) {
                break;
            }
            ResourceLocation id = ResourceLocation.tryParse(rawKey);
            if (id == null) {
                continue;
            }
            int[] values = tag.getIntArray(rawKey);
            if (values.length < 2) {
                continue;
            }
            int remaining = Math.min(MAX_COOLDOWN_TICKS, values[0]);
            if (remaining <= 0) {
                continue;
            }
            int duration = Math.max(remaining, Math.min(MAX_COOLDOWN_TICKS, values[1]));
            long elapsed = duration - remaining;
            this.cooldowns.put(id, new Entry(this.currentTick - elapsed, this.currentTick + remaining));
            loaded++;
        }
    }

    /**
     * Resolves the purchase cooldown ticks for a shop entry according to precedence:
     * explicit entry override -> dedicated item config -> item cooldown table -> configurable default seconds.
     */
    public static int resolveDurationTicks(int entryOverrideTicks, int dedicatedItemTicks,
                                           int itemCooldownTableTicks, int defaultShopCooldownSeconds) {
        if (entryOverrideTicks >= 0) {
            return Math.min(entryOverrideTicks, MAX_COOLDOWN_TICKS);
        }
        if (dedicatedItemTicks >= 0) {
            return Math.min(dedicatedItemTicks, MAX_COOLDOWN_TICKS);
        }
        if (itemCooldownTableTicks > 0) {
            return Math.min(itemCooldownTableTicks, MAX_COOLDOWN_TICKS);
        }
        if (defaultShopCooldownSeconds <= 0) {
            return 0;
        }
        return (int) Math.min((long) MAX_COOLDOWN_TICKS, (long) defaultShopCooldownSeconds * 20L);
    }

    private void pruneExpired() {
        if (this.cooldowns.isEmpty()) {
            return;
        }
        this.cooldowns.entrySet().removeIf(e -> e.getValue().endTick <= this.currentTick);
    }
}
