package io.wifi.starrailexpress.game;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WinnerIdsTest {
    private final ResourceLocation first = ResourceLocation.parse("alpha:watch");
    private final ResourceLocation second = ResourceLocation.parse("beta:watch");

    @Test void qualifiedIdIsNotAPathComparison() {
        for (var roles : List.of(List.of(first, second), List.of(second, first))) {
            var key = WinnerIds.resolve(first.toString(), roles).orElseThrow().toString();
            assertTrue(WinnerIds.matches(first, key));
            assertFalse(WinnerIds.matches(second, key));
        }
    }

    @Test void legacyWinnerRequiresOneDistinctMatch() {
        assertEquals(first, WinnerIds.resolve("watch", List.of(first)).orElseThrow());
        assertTrue(WinnerIds.resolve("watch", List.of(first, second)).isEmpty());
        assertTrue(WinnerIds.resolve("watch", List.of(second, first)).isEmpty());
        assertTrue(WinnerIds.resolve("unknown", List.of(first)).isEmpty());
        assertTrue(WinnerIds.resolve("broken::watch", List.of(first)).isEmpty());
    }

    @Test void pathOnlyPluginsNeverReceiveAnAmbiguousOrForeignKey() {
        assertEquals("watch", WinnerIds.legacyPath("alpha:watch", List.of(first)).orElseThrow());
        assertEquals("watch", WinnerIds.legacyPath("watch", List.of(first)).orElseThrow());
        assertTrue(WinnerIds.legacyPath("beta:watch", List.of(first)).isEmpty());
        assertTrue(WinnerIds.legacyPath("alpha:watch", List.of(first, second)).isEmpty());
        assertTrue(WinnerIds.legacyPath("watch", List.of(second, first)).isEmpty());
        assertTrue(WinnerIds.legacyPath(null, List.of(first)).isEmpty());
    }
}
