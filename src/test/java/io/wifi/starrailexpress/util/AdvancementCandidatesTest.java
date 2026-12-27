// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class AdvancementCandidatesTest {
    private final AdvancementCandidates<String, AtomicBoolean> candidates = new AdvancementCandidates<>();
    private final LinkedHashMap<String, AtomicBoolean> progress = new LinkedHashMap<>();

    private void assertFallback() {
        assertFalse(candidates.visitIfCurrent(progress, (key, row) -> fail("must leave the full walk to vanilla")));
    }

    private List<String> savedKeys() {
        var saved = new ArrayList<String>();
        assertTrue(candidates.visitIfCurrent(progress, (key, row) -> {
            assertSame(progress.get(key), row);
            if (row.get()) saved.add(key); // asData checks hasProgress again at save time.
        }));
        return saved;
    }

    @Test void preservesIterationOrderAndChecksRevocationsOnTheLiveObject() {
        progress.put("z", new AtomicBoolean(true));
        progress.put("ignored", new AtomicBoolean(false));
        progress.put("a", new AtomicBoolean(true));
        progress.put("middle", new AtomicBoolean(true));
        assertFallback();
        candidates.prepare(progress, AtomicBoolean::get);
        candidates.prepare(progress, ignored -> fail("valid shortlist should not be rebuilt"));
        assertEquals(List.of("z", "a", "middle"), savedKeys());
        progress.get("a").set(false);
        assertEquals(List.of("z", "middle"), savedKeys());
    }

    @Test void grantingAnExcludedCriterionInvalidatesAllPlayersIncludingEmptyShortlists() {
        var second = new AdvancementCandidates<String, AtomicBoolean>();
        progress.put("later", new AtomicBoolean(false));
        candidates.prepare(progress, AtomicBoolean::get);
        second.prepare(progress, AtomicBoolean::get);
        assertEquals(List.of(), savedKeys());
        AdvancementCandidates.granted();
        progress.get("later").set(true);
        assertFallback();
        assertFalse(second.visitIfCurrent(progress, (key, row) -> fail()));
        candidates.prepare(progress, AtomicBoolean::get);
        assertEquals(List.of("later"), savedKeys());
    }

    @Test void sameSizeReplacementRequiresTheStartProgressOrReloadInvalidation() {
        progress.put("one", new AtomicBoolean(true));
        candidates.prepare(progress, AtomicBoolean::get);
        candidates.invalidate();
        progress.put("one", new AtomicBoolean(false));
        assertFallback();
        candidates.prepare(progress, AtomicBoolean::get);
        assertEquals(List.of(), savedKeys());
        progress.put("new", new AtomicBoolean(true));
        assertFallback();
        candidates.prepare(progress, AtomicBoolean::get);
        assertEquals(List.of("new"), savedKeys());
        progress.clear();
        assertFallback();
    }

    @Test void grantDuringPreparationDoesNotPublishAStaleShortlist() {
        progress.put("one", new AtomicBoolean(false));
        candidates.prepare(progress, row -> {
            AdvancementCandidates.granted();
            row.set(true);
            return false;
        });
        assertFallback();
        candidates.prepare(progress, AtomicBoolean::get);
        assertEquals(List.of("one"), savedKeys());
    }
}
