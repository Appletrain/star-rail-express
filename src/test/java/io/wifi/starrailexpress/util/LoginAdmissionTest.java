// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class LoginAdmissionTest {
    @Test void singleLoginIsImmediateAndFortyReadyTogetherTakeTwentyTicks() {
        var queue = new LoginAdmission();
        var joined = new ArrayList<Integer>();
        queue.offer(10, () -> true, () -> joined.add(0));
        assertEquals(List.of(0), joined);
        for (int i = 1; i < 40; i++) {
            int id = i;
            queue.offer(10, () -> true, () -> joined.add(id));
        }
        assertEquals(List.of(0, 1), joined);
        for (int tick = 10; tick <= 29; tick++) {
            queue.advance(tick);
            queue.advance(tick);
            assertEquals((tick - 9) * 2, joined.size());
        }
        assertEquals(IntStream.range(0, 40).boxed().toList(), joined);
    }

    @Test void closedConnectionDoesNotTakeSlotOrBlockReplacement() {
        var queue = new LoginAdmission();
        var joined = new ArrayList<String>();
        var original = new AtomicBoolean(true);
        queue.offer(0, () -> true, () -> joined.add("a"));
        queue.offer(0, () -> true, () -> joined.add("b"));
        queue.offer(0, original::get, () -> fail("stale connection"));
        queue.offer(0, () -> true, () -> joined.add("c"));
        original.set(false);
        queue.offer(1, () -> true, () -> joined.add("replacement"));
        assertEquals(List.of("a", "b", "c", "replacement"), joined);
        queue.offer(1, () -> false, () -> fail("already gone"));
        queue.advance(2);
    }

    @Test void stopDropsPendingAndLateTasksAndLeavesOtherServersAlone() {
        var queue = new LoginAdmission();
        for (int i = 0; i < 2; i++) queue.offer(1, () -> true, () -> {});
        queue.offer(1, () -> true, () -> fail("pending"));
        queue.stop();
        queue.advance(2);
        queue.offer(2, () -> true, () -> fail("late task"));
        var joined = new AtomicBoolean();
        new LoginAdmission().offer(2, () -> true, () -> joined.set(true));
        assertTrue(joined.get());
    }
}
