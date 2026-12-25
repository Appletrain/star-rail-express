package io.wifi.starrailexpress.contract.combat;

import net.minecraft.nbt.CompoundTag;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * Independent visibility contributions. Each owner keeps its existing namespaced sync key.
 * Timer expiration, camera changes and ordinary upstream resets leave these flags untouched.
 */
public final class IdentityRestrictions {
    private static final String REM = "#remaining";
    private static final Set<String> SOURCES = new CopyOnWriteArraySet<>();
    private final Map<String, Long> active = new HashMap<>();
    private final Map<String, Long> expiries = new HashMap<>();
    private final Runnable sync;

    public IdentityRestrictions(Runnable sync) { this.sync = sync; }
    public static void register(String source) { SOURCES.add(source); }
    public boolean includes(String source) { return active.containsKey(source); }
    public long deathNumber(String source) { Long v = active.get(source); return v == null ? 0L : v; }
    public long expiryTick(String source) { Long v = expiries.get(source); return v == null ? 0L : v; }
    public boolean hidden(boolean upstream) { return upstream || !active.isEmpty(); }
    public boolean hidden(boolean upstream, long nowTick) {
        if (upstream) return true;
        for (String key : active.keySet()) {
            Long exp = expiries.get(key);
            if (exp == null || nowTick < exp) return true;
        }
        return false;
    }

    public long remainingTicks(long nowTick) {
        long max = 0L;
        for (String key : active.keySet()) {
            Long exp = expiries.get(key);
            if (exp == null) return -1L;
            long rem = exp - nowTick;
            if (rem > max) max = rem;
        }
        return max;
    }

    public void set(String source, boolean hidden) { set(source, hidden, 0L, 0L); }
    public void set(String source, boolean hidden, long deathNumber) { set(source, hidden, deathNumber, 0L); }

    public void set(String source, boolean hidden, long deathNumber, long expiryTick) {
        if (!SOURCES.contains(source)) throw new IllegalArgumentException(source);
        if (deathNumber < 0L || expiryTick < 0L) throw new IllegalArgumentException();
        long prev = deathNumber(source);
        if (deathNumber != 0L && prev != 0L && (hidden ? prev > deathNumber : prev != deathNumber)) return;
        if (hidden) {
            boolean existed = active.put(source, deathNumber == 0L ? prev : deathNumber) != null;
            Long prevExp = expiryTick > 0L ? expiries.put(source, expiryTick) : expiries.remove(source);
            if (!existed || (prevExp == null ? 0L : prevExp) != expiryTick) sync.run();
        } else {
            expiries.remove(source);
            if (active.remove(source) != null) sync.run();
        }
    }

    public void write(CompoundTag tag) { write(tag, 0L); }

    public void write(CompoundTag tag, long nowTick) {
        for (String key : SOURCES) {
            String rk = key.concat(REM);
            Long exp = active.containsKey(key) ? expiries.get(key) : null;
            long rem = exp == null ? 0L : exp - nowTick;
            if (active.containsKey(key) && (exp == null || rem > 0L)) {
                tag.putBoolean(key, true);
                if (exp != null) tag.putLong(rk, rem); else tag.remove(rk);
            } else {
                tag.putBoolean(key, false);
                tag.remove(rk);
            }
        }
    }

    public void read(CompoundTag tag) { read(tag, 0L); }

    public void read(CompoundTag tag, long nowTick) {
        active.clear();
        expiries.clear();
        for (String key : SOURCES) {
            if (!tag.getBoolean(key)) continue;
            active.put(key, 0L);
            String rk = key.concat(REM);
            long rem = tag.contains(rk) ? tag.getLong(rk) : 0L;
            if (rem > 0L) expiries.put(key, nowTick > Long.MAX_VALUE - rem ? Long.MAX_VALUE : nowTick + rem);
        }
    }
}
