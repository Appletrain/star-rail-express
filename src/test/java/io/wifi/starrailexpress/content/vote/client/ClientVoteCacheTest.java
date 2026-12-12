package io.wifi.starrailexpress.content.vote.client;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ClientVoteCacheTest {
    @AfterEach
    void reset() { ClientVoteCache.clear(); }

    @Test
    void disconnectWithoutAnEndPacketForgetsSubmissionAndSelections() {
        ClientVoteCache.onVoteSubmitted(List.of(0, 2));
        assertTrue(ClientVoteCache.hasVoted());
        assertEquals(Set.of(0, 2), ClientVoteCache.getSelectedIndices());

        ClientVoteCache.clear();
        ClientVoteCache.clear();
        assertFalse(ClientVoteCache.hasVoted());
        assertTrue(ClientVoteCache.getSelectedIndices().isEmpty());
    }
}
