package io.wifi.starrailexpress.game;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MapInitialItemsTest {
    @Test void commandUsesRawJsonWithOneStringPerStack() {
        String expected = "sre:area_manager set initialItems [\"minecraft:diamond;2\",\"minecraft:bread;5\"]";
        assertEquals(expected, MapInitialItems.command("minecraft:diamond;2, minecraft:bread;5"));
        assertEquals(expected, MapInitialItems.command("minecraft:diamond, 2, minecraft:bread, 5"));
        assertEquals("sre:area_manager set initialItems []", MapInitialItems.command("  "));
    }

    @Test void malformedOrOverlongListsNeverSubmitAPartialReplacement() {
        for (String bad : new String[]{"bad id;1", "bread;0", "bread;-2", "bread;1,", "bread,2,apple",
                "bread;1,apple;two", "bread;1;2", "bread;2147483648", "bread;1,".repeat(4096) + "bread;1"}) {
            assertNull(MapInitialItems.command(bad), bad);
        }
        assertNotNull(MapInitialItems.command("bread;1,".repeat(40) + "bread;1"));
        assertFalse(MapInitialItems.validEntry(null));
        assertFalse(MapInitialItems.validEntry(42));
    }
}
