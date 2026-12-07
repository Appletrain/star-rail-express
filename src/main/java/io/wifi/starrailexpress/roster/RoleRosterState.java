// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.roster;
import java.util.LinkedHashMap;
import java.util.Map;
public final class RoleRosterState {
    public static final RoleRosterState DISABLE;
    static {
        DISABLE = createDefault();
        DISABLE.enabled = false;
    }
    public boolean enabled = false;
    public Map<String, Integer> roleCounts = new LinkedHashMap<>();
    public Map<String, Integer> modifierCounts = new LinkedHashMap<>();
    public long version = 0L;
    public static RoleRosterState createDefault() { return new RoleRosterState(); }
    public RoleRosterState normalized() {
        if (roleCounts == null) { roleCounts = new LinkedHashMap<>(); }
        if (modifierCounts == null) { modifierCounts = new LinkedHashMap<>(); }
        roleCounts.entrySet().removeIf(e -> e.getKey() == null || e.getValue() == null || e.getValue() <= 0);
        modifierCounts.entrySet().removeIf(e -> e.getKey() == null || e.getValue() == null || e.getValue() <= 0);
        roleCounts.replaceAll((k, v) -> 1);
        modifierCounts.replaceAll((k, v) -> 1);
        return this;
    }
    public int countFor(String roleId) {
        Integer value = roleCounts == null ? null : roleCounts.get(roleId);
        return value == null ? 0 : Math.max(0, value);
    }
    public int modifierCountFor(String modifierId) {
        Integer value = modifierCounts == null ? null : modifierCounts.get(modifierId);
        return value == null ? 0 : Math.max(0, value);
    }
    public RoleRosterState copy() {
        RoleRosterState copy = new RoleRosterState();
        copy.enabled = this.enabled;
        copy.version = this.version;
        copy.roleCounts = new LinkedHashMap<>(this.roleCounts == null ? Map.of() : this.roleCounts);
        copy.modifierCounts = new LinkedHashMap<>(this.modifierCounts == null ? Map.of() : this.modifierCounts);
        return copy;
    }
}
