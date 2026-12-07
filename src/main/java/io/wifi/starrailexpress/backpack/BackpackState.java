// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.backpack;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import java.util.EnumMap;
import java.util.Map;
public final class BackpackState {
    public Map<FactionCardType, Integer> cards = new EnumMap<>(FactionCardType.class);
    public boolean migrated = false;
    public long version;
    public static BackpackState createDefault() {
        BackpackState state = new BackpackState();
        for (FactionCardType type : FactionCardType.values()) {
            if (type != FactionCardType.NONE) { state.cards.put(type, 0); }
        }
        return state;
    }
    public BackpackState normalized() {
        if (cards == null) { cards = new EnumMap<>(FactionCardType.class); }
        for (FactionCardType type : FactionCardType.values()) {
            if (type != FactionCardType.NONE) { cards.putIfAbsent(type, 0); }
        }
        cards.replaceAll((type, count) -> count == null ? 0 : Math.max(0, count));
        return this;
    }
    public void copyFrom(BackpackState other) {
        this.cards = new EnumMap<>(FactionCardType.class);
        if (other.cards != null) { this.cards.putAll(other.cards); }
        this.migrated = other.migrated;
        this.version = other.version;
        normalized();
    }
}
