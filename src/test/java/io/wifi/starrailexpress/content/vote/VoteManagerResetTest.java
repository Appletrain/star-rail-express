package io.wifi.starrailexpress.content.vote;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VoteManagerResetTest {
    private static Field field(String name) throws ReflectiveOperationException {
        Field field = VoteManager.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    @Test
    void shutdownDiscardsLiveVoteWithoutPacketsOrCallbacks() throws Exception {
        var session = new VoteSession(null, List.of(), true, 20, 200, null, false, null, 1, "map");
        field("currentSession").set(null, session);
        field("lastSyncTick").setLong(null, 120);
        field("optionsSent").setBoolean(null, true);
        VoteManager.addEndCallback(result -> fail("a stopped server cannot commit a vote"));
        VoteManager.resetServerState();
        assertNull(VoteManager.getCurrentSession());
        assertNull(field("server").get(null));
        assertEquals(0L, field("lastSyncTick").getLong(null));
        assertFalse(field("optionsSent").getBoolean(null));
        assertTrue(((List<?>) field("endCallbacks").get(null)).isEmpty());
    }
}
