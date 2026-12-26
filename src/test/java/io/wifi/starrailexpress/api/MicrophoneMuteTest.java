// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MicrophoneMuteTest {
    @Test
    void releasingOneSourceNeverCancelsAnother() {
        var first = ConcurrentHashMap.<UUID>newKeySet();
        var second = ConcurrentHashMap.<UUID>newKeySet();
        WorldInteractionRules.registerMicrophoneMute(first::contains);
        WorldInteractionRules.registerMicrophoneMute(second::contains);
        UUID target = UUID.randomUUID();
        assertFalse(WorldInteractionRules.isMicrophoneMuted(target));
        first.add(target);
        assertTrue(WorldInteractionRules.isMicrophoneMuted(target));
        second.add(target);
        first.clear();
        assertTrue(WorldInteractionRules.isMicrophoneMuted(target));
        assertFalse(WorldInteractionRules.isMicrophoneMuted(UUID.randomUUID()));
        second.clear();
        assertFalse(WorldInteractionRules.isMicrophoneMuted(target));
    }
}
