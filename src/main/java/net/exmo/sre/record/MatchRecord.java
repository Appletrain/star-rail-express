// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.record;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
public final class MatchRecord {
    static final Gson GSON = new Gson();
    private static final Type SUMMARY_LIST_TYPE = new TypeToken<List<Summary>>() {
    }.getType();
    public String matchId;
    public long createdAt;
    public String winningTeam;
    public String winningTitleJson;
    public int playerCount;
    public List<MatchPlayer> players = new ArrayList<>();
    public List<MatchEvent> events = new ArrayList<>();
    public static final class MatchPlayer {
        public String uuid;
        public String name;
        public String roleId;
        public String oldRoleId;
        public int faction = -1;
        public boolean alive = true;
        public Boolean won;
    }
    public static final class MatchEvent {
        public String type;
        public long relativeTimestamp;
        public String actorName;
        public String textJson;
        public boolean hidden;
    }
    public static final class Summary {
        public String matchId;
        public long createdAt;
        public String winningTeam;
        public String winningTitleJson;
        public int playerCount;
    }
    public Summary toSummary() {
        Summary summary = new Summary();
        summary.matchId = matchId;
        summary.createdAt = createdAt;
        summary.winningTeam = winningTeam;
        summary.winningTitleJson = winningTitleJson;
        summary.playerCount = playerCount;
        return summary;
    }
    public String toJson() { return GSON.toJson(this); }
    public String toSummaryJson() { return GSON.toJson(toSummary()); }
    public static MatchRecord fromJson(String json) {
        if (json == null || json.isBlank()) { return null; }
        return GSON.fromJson(json, MatchRecord.class);
    }
    public static Summary summaryFromJson(String json) {
        if (json == null || json.isBlank()) { return null; }
        return GSON.fromJson(json, Summary.class);
    }
    public static String summaryListToJson(List<Summary> summaries) {
        return GSON.toJson(summaries == null ? new ArrayList<Summary>() : summaries);
    }
    public static List<Summary> summaryListFromJson(String json) {
        if (json == null || json.isBlank()) { return new ArrayList<>(); }
        List<Summary> parsed = GSON.fromJson(json, SUMMARY_LIST_TYPE);
        return parsed == null ? new ArrayList<>() : parsed;
    }
}
