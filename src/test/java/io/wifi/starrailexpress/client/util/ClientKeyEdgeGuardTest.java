// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.util;

import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientKeyEdgeGuardTest {

    @Test
    void keyLatchTriggersOncePerPressAndIgnoresHoldRepeats() {
        var latch = new ClientKeyEdgeGuard.KeyLatch();

        // Idle
        assertFalse(latch.step(false, false));

        // Initial press
        assertTrue(latch.step(true, true));

        // Held across ticks with OS GLFW_REPEAT clicks arriving continuously
        for (int i = 0; i < 15; i++) {
            assertFalse(latch.step(true, i % 2 == 0));
        }

        // Release on the same tick a final repeat arrived must not double-trigger
        assertFalse(latch.step(false, true));
        assertFalse(latch.step(false, false));

        // Next fresh press triggers again
        assertTrue(latch.step(true, true));
    }

    @Test
    void keyLatchCatchesSubTickTapAndRespectsPreemptedClick() {
        var latch = new ClientKeyEdgeGuard.KeyLatch();

        // Pressed and released before tick end: isDown=false, hadClick=true
        assertTrue(latch.step(false, true));
        assertFalse(latch.step(false, false));

        // Another listener (e.g. START_CLIENT_TICK preemption) consumed clickCount while key is down
        assertFalse(latch.step(true, false));
        // Subsequent GLFW_REPEAT while still holding must stay suppressed
        assertFalse(latch.step(true, true));
        // After release, next press works
        assertFalse(latch.step(false, false));
        assertTrue(latch.step(true, true));
    }

    @Test
    void keyLatchSuppressesReopenUntilPhysicalReleaseAcrossScreenClose() {
        var latch = new ClientKeyEdgeGuard.KeyLatch();

        // Simulate Screen closed via hotkey while finger remains physically down
        latch.suppressUntilRelease(null);

        // KeyMapping.releaseAll() cleared isDown=false, then GLFW_REPEAT sets isDown=true & click=true
        assertFalse(latch.step(false, false, true));
        assertFalse(latch.step(true, true, true));
        assertFalse(latch.step(true, true, true));

        // Physical key finally released
        assertFalse(latch.step(false, false, false));

        // Fresh press now opens normally
        assertTrue(latch.step(true, true, true));
    }

    @Test
    void repeatEventTrackingSupportsNestingAndDefaultsFalseOutsideGlfw() {
        assertFalse(ClientKeyEdgeGuard.isRepeatEvent());

        int prev1 = ClientKeyEdgeGuard.pushKeyEventAction(GLFW.GLFW_PRESS);
        try {
            assertFalse(ClientKeyEdgeGuard.isRepeatEvent());
            int prev2 = ClientKeyEdgeGuard.pushKeyEventAction(GLFW.GLFW_REPEAT);
            try {
                assertTrue(ClientKeyEdgeGuard.isRepeatEvent());
            } finally {
                ClientKeyEdgeGuard.popKeyEventAction(prev2);
            }
            assertFalse(ClientKeyEdgeGuard.isRepeatEvent());
        } finally {
            ClientKeyEdgeGuard.popKeyEventAction(prev1);
        }

        assertFalse(ClientKeyEdgeGuard.isRepeatEvent());
    }
}
