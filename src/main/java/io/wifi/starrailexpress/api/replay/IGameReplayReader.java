// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.replay;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface IGameReplayReader {
    List<ReplayEvent> getEvents();
    List<ReplayEvent> getEventsInTimeRange(long startTime, long endTime);
    List<ReplayEvent> getEventsByPlayer(UUID playerUuid);
    List<ReplayEvent> getEventsByType(ReplayEventTypes.EventType eventType);
    List<UUID> getAllPlayerUuids();
    Optional<String> getPlayerName(UUID playerUuid);
}
