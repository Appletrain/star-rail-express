package io.wifi.starrailexpress.api.registry;

import org.junit.jupiter.api.Test;
import java.util.Map;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class RoleHostOrderTest {
    @Test void clientInitializerRunsThroughRegistrationAndPropagatesFailure() {
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        RoleClientBootstrap.Initializer ok = calls::incrementAndGet;
        ok.register(null);
        assertEquals(1, calls.get());
        RoleClientBootstrap.Initializer bad = () -> { throw new IllegalStateException("client init"); };
        assertThrows(IllegalStateException.class, () -> bad.register(null));
    }

    @Test void independentAndHostedOrdersAreDeterministic() {
        var independent = RoleHostOrder.select(Map.of());
        assertNull(independent.host());
        assertEquals(2, independent.phase("extra"));
        var hosted = RoleHostOrder.select(Map.of("service", Set.of("overrides")));
        assertEquals(0, hosted.phase("starrailexpress"));
        assertEquals(1, hosted.phase("service"));
        assertEquals(2, hosted.phase("addon"));
        assertEquals(3, hosted.phase("overrides"));
        var conflict = assertThrows(IllegalStateException.class,
                () -> RoleHostOrder.select(Map.of("second", Set.of(), "first", Set.of())));
        assertTrue(conflict.getMessage().contains("[first, second]"));
    }
}
