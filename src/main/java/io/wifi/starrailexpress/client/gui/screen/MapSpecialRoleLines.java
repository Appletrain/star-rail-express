// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen;
import com.google.gson.JsonObject;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
public final class MapSpecialRoleLines {
    private MapSpecialRoleLines() {
    }
    private static final SRERole.SpecialMapRoleMap[] DISPLAY_ORDER = {
            SRERole.SpecialMapRoleMap.QIYUCUN, SRERole.SpecialMapRoleMap.UNDERWATER, SRERole.SpecialMapRoleMap.BIGMAP,
            SRERole.SpecialMapRoleMap.FLY, SRERole.SpecialMapRoleMap.TRAP, SRERole.SpecialMapRoleMap.CAN_JUMP,
            SRERole.SpecialMapRoleMap.MEETING, SRERole.SpecialMapRoleMap.MEETING_VOTE, SRERole.SpecialMapRoleMap.MINIGAME_QUEST,
            SRERole.SpecialMapRoleMap.MAP_STATUS_BAR, SRERole.SpecialMapRoleMap.HORSE
    };
    public static List<Component> build(String mapId, Set<String> bagMaps, Set<String> policeMaps, Set<String> underwaterMaps,
            Set<String> airMaps, Set<String> trapMaps, Set<String> horseMaps, JsonObject mapJson) {
        List<Component> lines = new ArrayList<>();
        for (SRERole.SpecialMapRoleMap category : DISPLAY_ORDER) {
            if (!isActive(category, mapId, bagMaps, policeMaps, underwaterMaps, airMaps, trapMaps, horseMaps, mapJson)) {
                continue;
            }
            String names = gatherRoleNames(category);
            if (names.isEmpty()) { continue; }
            lines.add(Component.translatable("map_intro.special.prefix").append(Component.literal(names)));
        }
        return lines;
    }
    private static boolean isActive(SRERole.SpecialMapRoleMap category, String mapId,
            Set<String> bagMaps, Set<String> policeMaps, Set<String> underwaterMaps,
            Set<String> airMaps, Set<String> trapMaps, Set<String> horseMaps, JsonObject json) {
        return switch (category) {
            case QIYUCUN -> contains(bagMaps, mapId);
            case UNDERWATER -> contains(underwaterMaps, mapId);
            case BIGMAP -> contains(policeMaps, mapId);
            case FLY -> contains(airMaps, mapId);
            case TRAP -> contains(trapMaps, mapId);
            case HORSE -> contains(horseMaps, mapId);
            case CAN_JUMP -> boolValue(json, "canJump", false);
            case MEETING -> meetingEnabled(json);
            case MEETING_VOTE -> meetingEnabled(json) && meetingVoteEnabled(json);
            case MINIGAME_QUEST -> boolValue(json, "minigameQuestEnabled", false);
            case MAP_STATUS_BAR -> {
                String status = stringValue(json, "mapStatusBar", "NONE");
                yield !status.equalsIgnoreCase("NONE") && !status.isBlank();
            }
            default -> false;
        };
    }
    private static boolean contains(Set<String> set, String mapId) {
        return set != null && mapId != null && set.contains(mapId);
    }
    private static String gatherRoleNames(SRERole.SpecialMapRoleMap category) {
        List<String> names = new ArrayList<>();
        for (SRERole role : TMMRoles.ROLES.values()) {
            if (role.getSpecialMapRole() == category) { names.add(role.getName().getString()); }
        }
        return String.join("/", names);
    }
    private static boolean meetingEnabled(JsonObject json) { return meetingBoolValue(json, "meetingEnabled", false); }
    private static boolean meetingVoteEnabled(JsonObject json) { return meetingBoolValue(json, "meetingVoteEnabled", false); }
    private static boolean boolValue(JsonObject json, String key, boolean fallback) {
        if (json == null || !json.has(key)) { return fallback; }
        var el = json.get(key);
        if (!el.isJsonPrimitive() || !el.getAsJsonPrimitive().isBoolean()) { return fallback; }
        return el.getAsBoolean();
    }
    private static String stringValue(JsonObject json, String key, String fallback) {
        if (json == null || !json.has(key)) { return fallback; }
        var el = json.get(key);
        if (!el.isJsonPrimitive() || !el.getAsJsonPrimitive().isString()) { return fallback; }
        return el.getAsString();
    }
    private static boolean meetingBoolValue(JsonObject json, String key, boolean fallback) {
        if (boolValue(json, key, fallback)) { return true; }
        if (json != null && json.has("settings") && json.get("settings").isJsonObject()) {
            return boolValue(json.getAsJsonObject("settings"), key, fallback);
        }
        return fallback;
    }
}
