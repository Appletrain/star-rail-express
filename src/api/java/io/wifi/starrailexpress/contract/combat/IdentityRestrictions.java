package io.wifi.starrailexpress.contract.combat;

import net.minecraft.nbt.CompoundTag;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * Independent visibility contributions. Each owner keeps its existing namespaced sync key.
 * Timer expiration, camera changes and ordinary upstream resets leave these flags untouched.
 */
public final class IdentityRestrictions {
    private static final Set<String> SOURCES = new CopyOnWriteArraySet<>();
    private final Set<String> active = new HashSet<>();
    private final Runnable sync;

    public IdentityRestrictions(Runnable sync) { this.sync = sync; }
    public static void register(String source) { SOURCES.add(source); }
    public boolean includes(String source) { return active.contains(source); }
    public boolean hidden(boolean upstream) { return upstream || !active.isEmpty(); }

    public void set(String source, boolean hidden) {
        if (!SOURCES.contains(source)) throw new IllegalArgumentException("Unregistered identity restriction " + source);
        if (hidden ? active.add(source) : active.remove(source)) sync.run();
    }

    public void write(CompoundTag tag) {
        for (String key : SOURCES) tag.putBoolean(key, active.contains(key));
    }
    public void read(CompoundTag tag) {
        active.clear();
        for (String key : SOURCES) if (tag.getBoolean(key)) active.add(key);
    }
}
