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
    /** 0.5s (10 ticks) anti-double-click shop cooldown applied only when the purchased offer has 0 shop cooldown. */
    public static final int ANTI_DOUBLE_CLICK_COOLDOWN_TICKS = 10;

    private record Entry(long startTick, long endTick) {
    }

    private final Map<ResourceLocation, Entry> cooldowns = new LinkedHashMap<>();
    private long currentTick = 0L;

    public void tick() {
        advance(1);
    }
    public void advance(long ticks) {
        this.currentTick += Math.clamp(ticks, 0, MAX_COOLDOWN_TICKS);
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

    public boolean hasAnyCooldown() {
        pruneExpired();
        return !this.cooldowns.isEmpty();
    }

    public int getMaxRemainingTicks() {
        pruneExpired();
        int maxTicks = 0;
        for (Entry entry : this.cooldowns.values()) {
            long remaining = entry.endTick - this.currentTick;
            if (remaining > maxTicks) {
                maxTicks = (int) Math.min(Integer.MAX_VALUE, remaining);
            }
        }
        return maxTicks;
    }

    public float getMaxCooldownPercent(float partialTick) {
        pruneExpired();
        float maxPct = 0.0f;
        for (Entry entry : this.cooldowns.values()) {
            long remainingTicks = entry.endTick - this.currentTick;
            if (remainingTicks <= 0L) {
                continue;
            }
            float total = (float) (entry.endTick - entry.startTick);
            if (total <= 0.0f) {
                continue;
            }
            float remaining = (float) entry.endTick - ((float) this.currentTick + Math.max(0.0f, partialTick));
            float pct = Mth.clamp(remaining / total, 0.0f, 1.0f);
            if (pct > maxPct) {
                maxPct = pct;
            }
        }
        return maxPct;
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
     * explicit entry override -> dedicated item config -> item cooldown table -> 0 (no global fallback).
     */
    public static int resolveDurationTicks(int entryOverrideTicks, int dedicatedItemTicks,
                                           int itemCooldownTableTicks) {
        if (entryOverrideTicks >= 0) {
            return Math.min(entryOverrideTicks, MAX_COOLDOWN_TICKS);
        }
        if (dedicatedItemTicks >= 0) {
            return Math.min(dedicatedItemTicks, MAX_COOLDOWN_TICKS);
        }
        if (itemCooldownTableTicks > 0) {
            return Math.min(itemCooldownTableTicks, MAX_COOLDOWN_TICKS);
        }
        return 0;
    }

    /**
     * Resolves the post-purchase cooldown ticks after designed cooldown rules are evaluated.
     * Any designed cooldown (&gt; 0) or already-active shop cooldown is preserved untouched;
     * only when the shop cooldown would otherwise be 0 does the 0.5s ({@value #ANTI_DOUBLE_CLICK_COOLDOWN_TICKS} ticks)
     * anti-double-click cooldown trigger.
     */
    public static int resolveEffectivePurchaseCooldownTicks(int designedCooldownTicks, boolean alreadyOnShopCooldown) {
        if (designedCooldownTicks > 0) {
            return Math.min(designedCooldownTicks, MAX_COOLDOWN_TICKS);
        }
        return alreadyOnShopCooldown ? 0 : ANTI_DOUBLE_CLICK_COOLDOWN_TICKS;
    }

    /**
     * Formats remaining shop cooldown ticks for UI badges and chat tooltips:
     * whole ceiling seconds for &ge; 1s (e.g. {@code "30"}, {@code "1"}) and tenths for sub-second
     * cooldowns such as the 0.5s anti-double-click guard (e.g. {@code "0.5"} down to {@code "0.1"}).
     */
    public static String formatRemainingSecondsValue(int remainingTicks) {
        if (remainingTicks <= 0) {
            return "";
        }
        if (remainingTicks < 20) {
            int tenths = Math.max(1, (remainingTicks + 1) / 2);
            if (tenths < 10) {
                return "0." + tenths;
            }
        }
        return Integer.toString((remainingTicks + 19) / 20);
    }

    private void pruneExpired() {
        if (this.cooldowns.isEmpty()) {
            return;
        }
        this.cooldowns.entrySet().removeIf(e -> e.getValue().endTick <= this.currentTick);
    }
}
