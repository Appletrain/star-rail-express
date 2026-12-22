package net.exmo.sre.record.client;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ClientMatchRecordCacheTest {
    @Test void aNewSessionCanRequestAnAlreadyViewedPage() {
        ClientMatchRecordCache.applyWindow(0, 17, List.of());
        assertTrue(ClientMatchRecordCache.markPageRequested(1));
        assertFalse(ClientMatchRecordCache.markPageRequested(1));
        ClientMatchRecordCache.clear();
        assertEquals(0, ClientMatchRecordCache.getTotal());
        assertTrue(ClientMatchRecordCache.markPageRequested(1));
        ClientMatchRecordCache.clear();
    }
}
