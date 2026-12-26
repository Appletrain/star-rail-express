// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SwallowedInstinctTest {
    @Test
    void cameraChangesKeepThePlayingContextUntilActualDeath() {
        int playing = InstinctPolicy.modeBucket(false, false, false);
        assertEquals(playing, InstinctPolicy.modeBucket(false, false, true));
        assertEquals(playing, InstinctPolicy.modeBucket(false, true, true));
        assertNotEquals(playing, InstinctPolicy.modeBucket(false, true, false));
        assertNotEquals(playing, InstinctPolicy.modeBucket(true, false, true));
    }

    @Test
    void suspendedKeysDoNotChangeEitherToggleState() {
        for (boolean initial : new boolean[]{true, false}) {
            boolean state = initial;
            for (int tick = 0; tick < 200; tick++) {
                state = InstinctPolicy.nextToggleState(state, true, true, false, true, false, true);
                assertEquals(initial, state);
            }
            assertEquals(initial, InstinctPolicy.nextToggleState(state, false, true, true, false, false, false));
        }
    }
}
