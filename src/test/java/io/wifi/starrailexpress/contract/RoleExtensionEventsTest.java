// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.contract;

import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents;
import io.wifi.starrailexpress.contract.economy.QuestEvents;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RoleExtensionEventsTest {
    @Test
    void onlyEligibleTasksCanBeSelected() {
        var event = QuestEvents.SELECT_TASK;
        var options = Map.of("EAT", 1f);
        event.register((player, tasks) -> player == null ? "DISABLED" : null);
        assertNull(event.invoker().choose(null, options));
        event.register((player, tasks) -> {
            if (player != null) return null;
            assertThrows(UnsupportedOperationException.class, () -> tasks.clear());
            return "EAT";
        });
        assertEquals("EAT", event.invoker().choose(null, options));
    }

    @Test
    void consumedHitsShortCircuit() {
        var event = WeaponCombatEvents.ARROW_HIT;
        var calls = new AtomicInteger();
        assertFalse(event.invoker().handle(null, null, null));
        event.register((shooter, victim, arrow) -> arrow == null && calls.incrementAndGet() == 1);
        event.register((shooter, victim, arrow) -> arrow == null && calls.incrementAndGet() == 2);
        assertTrue(event.invoker().handle(null, null, null));
        assertEquals(1, calls.get());
    }

    @Test
    void poisonArrowPermissionShortCircuitsWhenAuthorized() {
        var event = WeaponCombatEvents.ALLOW_POISON_ARROW;
        var calls = new AtomicInteger();
        assertFalse(event.invoker().allow(null, null));
        event.register((shooter, arrow) -> arrow == null && calls.incrementAndGet() == 1);
        event.register((shooter, arrow) -> arrow == null && calls.incrementAndGet() == 2);
        assertTrue(event.invoker().allow(null, null));
        assertEquals(1, calls.get());
    }
}
