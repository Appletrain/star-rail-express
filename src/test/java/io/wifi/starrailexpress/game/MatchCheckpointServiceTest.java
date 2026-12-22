// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.contract.match.MatchCheckpointApi;
import io.wifi.starrailexpress.contract.match.MatchCheckpointEvents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MatchCheckpointServiceTest {

    @Test
    void secureDefaultsCoverWorldItemsContainersAndTransientSlots() {
        var capture = MatchCheckpointApi.CaptureOptions.defaults();
        assertTrue(capture.captureWorldItems());
        assertTrue(capture.captureContainers());
        assertFalse(capture.captureBodies());
        assertTrue(capture.fireBeforeCaptureEvents());
        assertTrue(capture.emitLifecycleEvents());
        assertNull(capture.areaOverride());

        var restore = MatchCheckpointApi.RestoreOptions.defaults();
        assertTrue(restore.restoreWorldItems());
        assertTrue(restore.restoreContainers());
        assertTrue(restore.clearPlayerCursorAndCrafting());
        assertNull(restore.restoreBodies());
    }

    @Test
    void matchSpaceExcludesDisjointLobbyButCoversPlayAreaAndOverflow() {
        AABB playArea = new AABB(0, 0, 0, 100, 30, 100);
        AABB readyArea = new AABB(500, 0, 500, 550, 30, 550);

        // Inside playArea: included
        assertTrue(MatchCheckpointService.isInMatchSpace(new Vec3(10, 5, 10), playArea, readyArea, null));
        // Dropped slightly outside playArea (roof/track), not in lobby: included
        assertTrue(MatchCheckpointService.isInMatchSpace(new Vec3(120, 35, 10), playArea, readyArea, null));
        // Strictly inside disjoint readyArea (lobby): excluded
        assertFalse(MatchCheckpointService.isInMatchSpace(new Vec3(510, 5, 510), playArea, readyArea, null));

        // Overlapping default areas (readyArea == playArea): nothing inside playArea is excluded
        assertTrue(MatchCheckpointService.isInMatchSpace(new Vec3(10, 5, 10), playArea, playArea, null));

        // Scoped areaOverride (e.g. local rewind skill): strictly bounded by override
        AABB localBox = new AABB(10, 0, 10, 20, 10, 20);
        assertTrue(MatchCheckpointService.isInMatchSpace(new Vec3(15, 5, 15), playArea, readyArea, localBox));
        assertFalse(MatchCheckpointService.isInMatchSpace(new Vec3(25, 5, 15), playArea, readyArea, localBox));
    }

    @Test
    void sanitizeEntitySnapshotNbtStripsUuidToPreventCollision() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("UUID", UUID.randomUUID());
        tag.putShort("Age", (short) 42);
        tag.putUUID("Owner", UUID.randomUUID());

        MatchCheckpointService.sanitizeEntitySnapshotNbt(tag);
        assertFalse(tag.hasUUID("UUID"));
        assertFalse(tag.contains("UUID"));
        assertEquals(42, tag.getShort("Age"));
        assertTrue(tag.hasUUID("Owner"));
    }

    @Test
    void checkpointEventsIsolateNonFatalErrorsAndPreserveOrder() {
        List<String> log = new ArrayList<>();
        UUID windowId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();

        MatchCheckpointEvents.CAPTURED.register((id, level) -> {
            if (windowId.equals(id)) {
                log.add("cap-1");
                throw new IllegalStateException("non-fatal listener error");
            }
        });
        MatchCheckpointEvents.CAPTURED.register((id, level) -> {
            if (windowId.equals(id)) {
                log.add("cap-2");
            }
        });
        MatchCheckpointEvents.RESTORED.register((id, level, players) -> {
            if (windowId.equals(id)) {
                log.add("res:" + players.size());
            }
        });
        MatchCheckpointEvents.DISCARDED.register((id, level) -> {
            if (windowId.equals(id)) {
                log.add("disc");
            }
        });

        MatchCheckpointEvents.CAPTURED.invoker().onCheckpointCaptured(windowId, null);
        MatchCheckpointEvents.RESTORED.invoker().onCheckpointRestored(windowId, null, Set.of(playerId));
        MatchCheckpointEvents.DISCARDED.invoker().onCheckpointDiscarded(windowId, null);

        assertEquals(List.of("cap-1", "cap-2", "res:1", "disc"), log);
    }
}
