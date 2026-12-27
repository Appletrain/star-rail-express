// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.replay;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

class ReplayRetentionTest {
    private static ReplayTimelineEvent event(int i) {
        return new ReplayTimelineEvent(new UUID(0, i), ReplayEventTypes.EventType.GAME_END,
                i, i, null, null, null, false, Map.of());
    }

    @Test
    void retainedPrefixesAreImmutableAcrossAppendsGrowthAndReset() {
        ReplaySession session = new ReplaySession(null, null);
        var first = event(1);
        session.addTimelineEvent(first);
        var prefix = session.timelineSnapshot();
        session.addTimelineEvent(event(2));
        assertThrows(IndexOutOfBoundsException.class, () -> prefix.get(1));
        assertThrows(UnsupportedOperationException.class, () -> prefix.set(0, event(0)));
        assertThrows(UnsupportedOperationException.class, prefix::clear);
        var reader = CompletableFuture.runAsync(() -> {
            for (int i = 0; i < 4000; i++) { assertEquals(List.of(first), prefix); }
        });
        for (int i = 3; i <= 4000; i++) {
            session.addTimelineEvent(event(i));
            assertEquals(i, session.timelineSnapshot().size());
        }
        var full = session.timelineSnapshot();
        session.reset(null);
        assertTrue(session.timelineSnapshot().isEmpty());
        session.addTimelineEvent(event(0));
        reader.join();
        assertEquals(List.of(first), prefix);
        assertEquals(4000, full.size());
        assertEquals(event(4000), full.getLast());
        assertSame(first, full.getFirst());
    }

    @Test
    void visitorsLeaveWithoutASecondRoundAndParticipantsSurviveUntilReset() {
        var manager = new GameReplayManager();
        var names = GameReplayManager.playerNames;
        var original = Map.copyOf(names);
        UUID participant = new UUID(1, 0);
        UUID online = new UUID(1, 1);
        try {
            names.clear();
            names.put(participant, "participant");
            manager.trackReplayPlayer(participant);
            manager.onPlayerDisconnect(participant);
            for (int i = 0; i < 4000; i++) {
                UUID visitor = new UUID(2, i);
                names.put(visitor, "visitor");
                manager.onPlayerDisconnect(visitor);
            }
            assertEquals(Map.of(participant, "participant"), names);
            names.put(online, "online");
            manager.resetReplayPlayers(online::equals);
            assertEquals(Map.of(online, "online"), names);
            names.put(participant, "rejoined");
            manager.onPlayerDisconnect(participant);
            assertFalse(names.containsKey(participant));
        } finally {
            names.clear();
            names.putAll(original);
        }
    }
}
