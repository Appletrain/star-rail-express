// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.data;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.wifi.starrailexpress.roster.RoleRosterState;
public final class ClientRoleRosterCache {
    private static final Gson GSON = new GsonBuilder().create();
    private static volatile RoleRosterState state = RoleRosterState.DISABLE;
    private ClientRoleRosterCache() {
    }
    public static void update(String json) {
        if (json == null || json.isBlank()) { return; }
        try {
            RoleRosterState parsed = GSON.fromJson(json, RoleRosterState.class);
            if (parsed != null) { state = parsed.normalized(); }
        } catch (RuntimeException ignored) {
        }
    }
    public static RoleRosterState snapshot() { return state.copy(); }
    public static void clear() { state = RoleRosterState.DISABLE; }
}
