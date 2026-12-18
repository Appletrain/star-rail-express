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
    private static final Set<String> SOURCES = new CopyOnWriteArraySet<>();
    private final Map<String, Long> active = new HashMap<>();
    private final Runnable sync;

    public IdentityRestrictions(Runnable sync) { this.sync = sync; }
    public static void register(String source) { SOURCES.add(source); }
    public boolean includes(String source) { return active.containsKey(source); }
    /** Server-side provenance only. Legacy flags and client projections have no death number. */
    public long deathNumber(String source) { return active.getOrDefault(source, 0L); }
    public boolean hidden(boolean upstream) { return upstream || !active.isEmpty(); }

    public void set(String source, boolean hidden) {
        set(source, hidden, 0);
    }

    /** A numbered release cannot remove another death's flag. Zero preserves the legacy setter. */
    public void set(String source, boolean hidden, long deathNumber) {
        if (!SOURCES.contains(source)) throw new IllegalArgumentException("Unregistered identity restriction " + source);
        if (deathNumber < 0) throw new IllegalArgumentException("Negative death number");
        long previous = deathNumber(source);
        if (deathNumber != 0 && previous != 0 && (hidden ? previous > deathNumber : previous != deathNumber)) return;
        if (hidden) {
            if (active.put(source, deathNumber == 0 ? previous : deathNumber) == null) sync.run();
        } else if (active.remove(source) != null) sync.run();
    }

    public void write(CompoundTag tag) {
        for (String key : SOURCES) tag.putBoolean(key, includes(key));
    }
    public void read(CompoundTag tag) {
        active.clear();
        for (String key : SOURCES) if (tag.getBoolean(key)) active.put(key, 0L);
    }
}
