package io.wifi.starrailexpress.util;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SchedulerTest {
    @AfterEach
    void reset() { Scheduler.clear(); }

    @Test
    void stopCancelsOldWorldActionsWhileNewTasksRetainDelayAndCancellation() {
        List<String> calls = new ArrayList<>();
        var old = Scheduler.schedule(() -> calls.add("old"), 2);
        Scheduler.tick();
        Scheduler.clear();
        assertTrue(old.tick());
        Scheduler.schedule(() -> calls.add("cancelled"), 1).cancel();
        Scheduler.schedule(() -> {
            calls.add("first");
            Scheduler.schedule(() -> calls.add("next"), 1);
        }, 2);
        Scheduler.tick();
        assertTrue(calls.isEmpty());
        Scheduler.tick();
        assertEquals(List.of("first"), calls);
        Scheduler.tick();
        assertEquals(List.of("first", "next"), calls);
    }
}
