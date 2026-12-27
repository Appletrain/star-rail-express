// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.replay;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import java.util.*;
public final class ReplaySession {
    private final MinecraftServer server;
    private GameReplayData data;
    // Append only. A callback may retain its exact prefix across appends, resizes and round resets.
    private ReplayTimelineEvent[] timeline = new ReplayTimelineEvent[16];
    private int timelineSize;
    private static final class TimelinePrefix extends AbstractList<ReplayTimelineEvent> implements RandomAccess {
        private final ReplayTimelineEvent[] events;
        private final int size;
        TimelinePrefix(ReplayTimelineEvent[] events, int size) {
            this.events = events;
            this.size = size;
        }
        @Override public int size() { return size; }
        @Override public ReplayTimelineEvent get(int index) { return events[Objects.checkIndex(index, size)]; }
    }
    public ReplaySession(MinecraftServer server, GameReplayData data) {
        this.server = server;
        this.data = data;
    }
    public void reset(GameReplayData data) {
        this.data = data;
        this.timeline = new ReplayTimelineEvent[16];
        this.timelineSize = 0;
    }
    public GameReplayData data() { return data; }
    public void addTimelineEvent(ReplayTimelineEvent event) {
        Objects.requireNonNull(event);
        if (timelineSize == timeline.length) { timeline = Arrays.copyOf(timeline, timelineSize * 2); }
        timeline[timelineSize++] = event;
    }
    public List<ReplayTimelineEvent> timelineSnapshot() {
        return timelineSize == 0 ? List.of() : Collections.unmodifiableList(new TimelinePrefix(timeline, timelineSize));
    }
    public long startTimestamp() { return ReplayDisplayUtils.findGameStartTime(data); }
    public ReplayPlayerProfile profile(@Nullable UUID uuid) {
        if (uuid == null) { return ReplayPlayerProfile.unknown(); }
        String name = GameReplayManager.playerNames.get(uuid);
        if (name == null && server != null) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player != null) {
                name = player.getScoreboardName();
                GameReplayManager.playerNames.put(uuid, name);
            }
        }
        if (name == null) { name = "Unknown(" + uuid.toString().substring(0, 8) + ")"; }
        String roleId = data.getPlayerRoles() == null ? null : data.getPlayerRoles().get(uuid);
        Component roleName = roleId == null
                ? Component.translatable("announcement.star.role." + TMMRoles.CIVILIAN.identifier().getPath())
                : ReplayDisplayUtils.getRoleDisplayName(roleId);
        return new ReplayPlayerProfile(uuid, name, roleId, roleName, isAlive(uuid));
    }
    public boolean isAlive(UUID uuid) {
        if (uuid == null) { return false; }
        for (GameReplayData.ReplayEvent event : data.getTimeline()) {
            if (event.getType() == GameReplayData.EventType.PLAYER_KILL && uuid.equals(event.getTargetPlayer())) {
                return false;
            }
        }
        try {
            if (SRE.SERVER != null) {
                SRERole role = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY
                        .get(SRE.SERVER.getLevel(Level.OVERWORLD)).getRole(uuid);
                return role != null;
            }
        } catch (Exception ignored) {
        }
        return true;
    }
    public Map<String, String> eventData(GameReplayData.ReplayEvent event) {
        Map<String, String> result = new HashMap<>();
        result.put("legacyType", event.getType().name());
        if (event.getSourcePlayer() != null) { result.put("sourcePlayer", event.getSourcePlayer().toString()); }
        if (event.getTargetPlayer() != null) { result.put("targetPlayer", event.getTargetPlayer().toString()); }
        if (event.getItemUsed() != null) { result.put("itemUsed", event.getItemUsed()); }
        if (event.getMessage() != null) { result.put("message", event.getMessage()); }
        if (event.getType() == GameReplayData.EventType.STORE_BUY && event.text_a != null
                && !event.text_a.isEmpty() && event.text_b != null && !event.text_b.isEmpty()) {
            result.put("offer_role", event.text_a);
            result.put("offer_id", event.text_b);
        }
        result.put("winningTeam", String.valueOf(data.getWinningTeam()));
        result.put("winStatus", GameUtils.WinStatus.NONE.name());
        return result;
    }
}
