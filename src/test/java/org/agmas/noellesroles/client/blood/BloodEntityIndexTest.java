package org.agmas.noellesroles.client.blood;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BloodEntityIndexTest {

    private record FakeOther(int id) {}

    private static final class FakeBody {
        final int id;
        boolean alive = true;
        int tickCount;

        FakeBody(int id, int tickCount) {
            this.id = id;
            this.tickCount = tickCount;
        }
    }

    private static final class FakeGrenade {
        final int id;
        boolean alive = true;

        FakeGrenade(int id) {
            this.id = id;
        }
    }

    private static int extractId(Object o) {
        if (o instanceof FakeBody b) return b.id;
        if (o instanceof FakeGrenade g) return g.id;
        if (o instanceof FakeOther other) return other.id;
        throw new IllegalArgumentException("Unexpected entity: " + o);
    }

    @Test
    void steadyStateWithManyNonBloodEntitiesChecksZeroEntitiesPerTick() {
        BloodEntityIndex<FakeBody, FakeGrenade> index =
                new BloodEntityIndex<>(FakeBody.class, FakeGrenade.class, BloodEntityIndexTest::extractId);
        Object world = new Object();
        List<Object> initialEntities = new ArrayList<>();
        for (int i = 1; i <= 200; i++) {
            initialEntities.add(new FakeOther(i));
        }

        index.ensureSeeded(world, initialEntities);
        assertEquals(1L, index.getSeedScanCount());
        assertEquals(200L, index.getTotalEntitiesChecked());
        assertEquals(0, index.getTrackedBodyCount());
        assertEquals(0, index.getTrackedGrenadeCount());

        for (int tick = 0; tick < 100; tick++) {
            index.ensureSeeded(world, initialEntities);
            BloodEntityIndex.TickSummary summary = index.tickTracked(
                    world, b -> b.alive, g -> g.alive, b -> fail("No bodies expected"));
            assertFalse(summary.hasBodies());
            assertFalse(summary.hasGrenades());
            assertEquals(0, summary.checkedEntities());
            assertEquals(0, index.getLastTickEntitiesChecked());
        }
        assertEquals(1L, index.getSeedScanCount(), "Must seed only once per world");
        assertEquals(200L, index.getTotalEntitiesChecked(), "Zero additional entity checks across 100 idle ticks");
    }

    @Test
    void tracksBodyAndGrenadeLifecycleAndPrunesRemovedEntities() {
        BloodEntityIndex<FakeBody, FakeGrenade> index =
                new BloodEntityIndex<>(FakeBody.class, FakeGrenade.class, BloodEntityIndexTest::extractId);
        Object world = new Object();
        index.ensureSeeded(world, List.of());

        FakeBody body = new FakeBody(10, 1);
        FakeGrenade grenade = new FakeGrenade(20);
        index.onEntityLoad(world, new FakeOther(99));
        index.onEntityLoad(world, body);
        index.onEntityLoad(world, grenade);

        assertEquals(1, index.getTrackedBodyCount());
        assertEquals(1, index.getTrackedGrenadeCount());

        List<FakeBody> visited = new ArrayList<>();
        BloodEntityIndex.TickSummary summary = index.tickTracked(world, b -> b.alive, g -> g.alive, visited::add);
        assertTrue(summary.hasBodies());
        assertTrue(summary.hasGrenades());
        assertEquals(2, summary.checkedEntities());
        assertEquals(List.of(body), visited);

        // Unload grenade explicitly, mark body dead implicitly to test lazy pruning
        index.onEntityUnload(world, grenade.id);
        body.alive = false;

        visited.clear();
        BloodEntityIndex.TickSummary after = index.tickTracked(world, b -> b.alive, g -> g.alive, visited::add);
        assertFalse(after.hasBodies());
        assertFalse(after.hasGrenades());
        assertTrue(visited.isEmpty());
        assertEquals(0, index.getTrackedBodyCount());
        assertEquals(0, index.getTrackedGrenadeCount());
    }

    @Test
    void worldSwitchAndDisconnectClearOldEntriesAndIgnoreStaleUnloads() {
        BloodEntityIndex<FakeBody, FakeGrenade> index =
                new BloodEntityIndex<>(FakeBody.class, FakeGrenade.class, BloodEntityIndexTest::extractId);
        Object worldA = new Object();
        Object worldB = new Object();

        FakeBody bodyA = new FakeBody(1, 1);
        index.ensureSeeded(worldA, List.of(bodyA));
        assertEquals(1, index.getTrackedBodyCount());

        // Switching to world B resets tracked entities and seeds once for world B
        FakeBody bodyB = new FakeBody(1, 1);
        index.ensureSeeded(worldB, List.of(bodyB));
        assertEquals(2L, index.getSeedScanCount());
        assertEquals(1, index.getTrackedBodyCount());

        // Stale unload from world A must not evict world B's entity with same id
        index.onEntityUnload(worldA, 1);
        assertEquals(1, index.getTrackedBodyCount());

        // Disconnect clears everything cleanly
        index.reset();
        assertFalse(index.isBound());
        assertEquals(0, index.getTrackedBodyCount());
        assertEquals(0, index.getTrackedGrenadeCount());
    }
}
