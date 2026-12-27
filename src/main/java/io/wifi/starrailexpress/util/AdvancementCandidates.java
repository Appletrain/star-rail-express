// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * An optional shortlist, never a cached save. Vanilla still checks/encodes the live progress on save.
 * A grant through ANY CriterionProgress invalidates all shortlists, including grants via getCriterion().
 * Removing a criterion cannot introduce an achieved entry. Loading or replacing progress invalidates
 * that player's list separately. Races or missing preparation use vanilla's full walk.
 */
public final class AdvancementCandidates<K, V> {
    public interface Owner { void sre$prepareProgress(); }
    private static final AtomicLong GRANTS = new AtomicLong();
    private Map<K,V> entries;
    private int size;
    private long revision;

    public static void granted() { GRANTS.incrementAndGet(); }

    public void invalidate() { entries = null; }

    private boolean valid(Map<K,V> all) {
        return entries != null && size == all.size() && revision == GRANTS.get();
    }

    public void prepare(Map<K,V> all, Predicate<V> include) {
        if (valid(all)) return;
        long before = GRANTS.get();
        var selected = new LinkedHashMap<K,V>();
        all.forEach((key, value) -> {
            if (include.test(value)) selected.put(key, value);
        });
        size = all.size();
        revision = before;
        entries = selected;
    }

    public boolean visitIfCurrent(Map<K,V> all, BiConsumer<K,V> vanilla) {
        if (!valid(all)) return false;
        entries.forEach(vanilla);
        return true;
    }
}
