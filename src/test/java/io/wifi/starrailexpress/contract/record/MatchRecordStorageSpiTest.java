package io.wifi.starrailexpress.contract.record;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class MatchRecordStorageSpiTest {
    private static final long PREFIX_MASK = 0xFFFFFFFF00000000L;
    private static final long TEST_TAG = 0xAC02C0DEL << 32;

    @Test
    void allocateIdChainsListenersAndReturnsValidUuid() {
        var event = net.fabricmc.fabric.api.event.EventFactory.createArrayBacked(
                MatchRecordStorageSpi.class,
                listeners -> (world, id) -> {
                    for (var listener : listeners) id = listener.resolveMatchId(world, id);
                    return id;
                });
        event.register((world, fallback) -> {
            UUID raw = UUID.fromString(fallback);
            return new UUID((raw.getMostSignificantBits() & ~PREFIX_MASK) | TEST_TAG,
                    raw.getLeastSignificantBits()).toString();
        });

        String decorated = event.invoker().resolveMatchId(null, "b344579e-1d6d-4378-b681-c041a7efa2fb");
        assertEquals("ac02c0de-1d6d-4378-b681-c041a7efa2fb", decorated);
        assertNotNull(MatchRecordStorageSpi.allocateMatchId(null));
    }
}
