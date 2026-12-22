// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.record.client;
import net.exmo.sre.record.MatchRecord;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
public final class ClientMatchRecordCache {
    private static volatile int total = 0;
    private static final Map<Integer, MatchRecord.Summary> BY_INDEX = new ConcurrentHashMap<>();
    private static final Set<Integer> REQUESTED_PAGES = ConcurrentHashMap.newKeySet();
    private static final Map<String, MatchRecord> LOADED = com.google.common.cache.CacheBuilder.newBuilder()
            .maximumSize(32).<String, MatchRecord>build().asMap();
    private ClientMatchRecordCache() {
    }
    public static void applyWindow(int offset, int total, List<MatchRecord.Summary> items) {
        ClientMatchRecordCache.total = Math.max(0, total);
        if (items == null) { return; }
        for (int i = 0; i < items.size(); i++) { BY_INDEX.put(offset + i, items.get(i)); }
    }
    public static int getTotal() { return total; }
    public static MatchRecord.Summary getAt(int index) { return BY_INDEX.get(index); }
    public static boolean markPageRequested(int page) { return REQUESTED_PAGES.add(page); }
    public static void clear() {
        resetWindows();
        LOADED.clear();
    }
    public static void resetWindows() {
        total = 0;
        BY_INDEX.clear();
        REQUESTED_PAGES.clear();
    }
    public static void putRecord(MatchRecord record) {
        if (record != null && record.matchId != null) { LOADED.put(record.matchId, record); }
    }
    public static MatchRecord getRecord(String matchId) { return matchId == null ? null : LOADED.get(matchId); }
}
