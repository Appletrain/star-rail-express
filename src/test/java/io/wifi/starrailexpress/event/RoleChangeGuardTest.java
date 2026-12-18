package io.wifi.starrailexpress.event;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RoleChangeGuardTest {
    @Test void firstVetoStopsDispatchAndRemovalHasNoTarget() {
        var request = new RoleChangeGuard.Request(null, null, null, RoleChangeGuard.Operation.REMOVE, "REMOVE");
        assertNull(RoleChangeGuard.combine(new RoleChangeGuard[0]).denial(request));
        var guards = new RoleChangeGuard[] {
                change -> null,
                change -> change.target() == null ? "locked" : null,
                change -> fail("a veto must be final")
        };
        assertEquals("locked", RoleChangeGuard.combine(guards).denial(request));
    }
}
