package org.agmas.noellesroles.init;

import org.agmas.noellesroles.init.SyncedEffectTracker.Category;
import org.agmas.noellesroles.init.SyncedEffectTracker.CategoryStats;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SyncedEffectTrackerTest {

    private static final int VOICE_SLOT_0 = 0;
    private static final int DISGUISE_SLOT = 14;
    private static final int WRAITH_DIM_SLOT = 18;
    private static final int WRAITH_MANIFEST_SLOT = 19;

    private static Category[] defaultCategories() {
        return new Category[] {
                Category.VOICE, Category.VOICE, Category.VOICE, Category.VOICE,
                Category.VOICE, Category.VOICE, Category.VOICE, Category.VOICE,
                Category.VOICE, Category.VOICE, Category.VOICE, Category.VOICE,
                Category.VOICE, Category.VOICE,
                Category.DISGUISE,
                Category.FOOTSTEP_VANISH,
                Category.NOSTALGIST_BACKWORLD,
                Category.BACKWORLD_OUTLINE,
                Category.WRAITH_DIMENSION,
                Category.WRAITH_DIMENSION
        };
    }

    private static int[] defaultRegistryIds() {
        int[] ids = new int[SyncedEffectTracker.SLOT_COUNT];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = 40 + i;
        }
        return ids;
    }

    @Test
    void changeDrivenRenewalNeverExpiresEarlyAndRemovesImmediately() {
        SyncedEffectTracker tracker = new SyncedEffectTracker(defaultCategories(), DISGUISE_SLOT);
        int[] regIds = defaultRegistryIds();
        UUID speaker = UUID.randomUUID();
        int[] amps = new int[SyncedEffectTracker.SLOT_COUNT];
        amps[VOICE_SLOT_0] = 1;

        int[] clientLease = {0};
        int[] updates = {0};
        int[] renewals = {0};
        int[] removes = {0};

        SyncedEffectTracker.PacketEmitter emitter = new SyncedEffectTracker.PacketEmitter() {
            @Override
            public int emitUpdate(int slot, int amplifier, int durationTicks, boolean renewal) {
                assertEquals(VOICE_SLOT_0, slot);
                assertEquals(amps[slot], amplifier);
                clientLease[0] = durationTicks;
                if (renewal) renewals[0]++; else updates[0]++;
                return 3;
            }

            @Override
            public int emitRemove(int slot) {
                assertEquals(VOICE_SLOT_0, slot);
                clientLease[0] = 0;
                removes[0]++;
                return 3;
            }
        };

        // Run 1200 ticks (60 seconds) with steady effect
        for (long tick = 0; tick < 1200; tick++) {
            if (tick > 0) {
                clientLease[0]--;
                assertTrue(clientLease[0] > 0, "Client lease expired early at tick " + tick);
            }
            tracker.reconcilePlayer(speaker, 101, tick, 1 << VOICE_SLOT_0, amps, regIds, emitter);
        }
        assertEquals(1, updates[0], "Initial activation should send exactly 1 update");
        assertEquals(3, renewals[0], "Renewals should occur at ticks 300, 600, 900");
        assertEquals(0, removes[0]);

        // Amplifier change at tick 1200 triggers immediate update and resets renewal window
        amps[VOICE_SLOT_0] = 2;
        tracker.reconcilePlayer(speaker, 101, 1200, 1 << VOICE_SLOT_0, amps, regIds, emitter);
        assertEquals(2, updates[0], "Amplifier change must trigger immediate update");
        assertEquals(SyncedEffectTracker.SYNC_DURATION, clientLease[0]);

        // No renewal at 1201..1499
        for (long tick = 1201; tick < 1500; tick++) {
            clientLease[0]--;
            assertTrue(clientLease[0] > 0);
            tracker.reconcilePlayer(speaker, 101, tick, 1 << VOICE_SLOT_0, amps, regIds, emitter);
        }
        assertEquals(3, renewals[0], "Renewal timer must reset after amplifier change");

        // Removal at tick 1500 sends remove packet immediately and cleans up player state
        tracker.reconcilePlayer(speaker, 101, 1500, 0, amps, regIds, emitter);
        assertEquals(1, removes[0], "Effect removal must emit remove immediately");
        assertEquals(0, clientLease[0]);
        assertFalse(tracker.hasState(speaker), "Cleared player should have no retained state");
    }

    @Test
    void newlyTrackingObserverReceivesResyncAndNeverExpiresBeforeNextBroadcastRenewal() {
        SyncedEffectTracker tracker = new SyncedEffectTracker(defaultCategories(), DISGUISE_SLOT);
        int[] regIds = defaultRegistryIds();
        UUID speaker = UUID.randomUUID();
        int[] amps = new int[SyncedEffectTracker.SLOT_COUNT];
        amps[VOICE_SLOT_0] = 0;
        amps[WRAITH_DIM_SLOT] = 0;

        int mask = (1 << VOICE_SLOT_0) | (1 << WRAITH_DIM_SLOT);
        int[] observerLeaseVoice = {0};
        int[] observerLeaseWraith = {0};
        boolean[] observerTracking = {false};

        SyncedEffectTracker.PacketEmitter emitter = new SyncedEffectTracker.PacketEmitter() {
            @Override
            public int emitUpdate(int slot, int amplifier, int durationTicks, boolean renewal) {
                if (!observerTracking[0]) return 0;
                if (slot == VOICE_SLOT_0) observerLeaseVoice[0] = durationTicks;
                if (slot == WRAITH_DIM_SLOT) observerLeaseWraith[0] = durationTicks;
                return 1;
            }

            @Override
            public int emitRemove(int slot) {
                if (!observerTracking[0]) return 0;
                if (slot == VOICE_SLOT_0) observerLeaseVoice[0] = 0;
                if (slot == WRAITH_DIM_SLOT) observerLeaseWraith[0] = 0;
                return 1;
            }
        };

        // Tick 0: speaker gains effects while observer is in another dimension / out of tracking range
        tracker.reconcilePlayer(speaker, 200, 0, mask, amps, regIds, emitter);
        assertEquals(0, observerLeaseVoice[0]);

        // Tick 1: observer enters dimension/range (worst-case 299 ticks before next renewal at tick 300)
        observerTracking[0] = true;
        int resynced = tracker.emitTrackingResync(200, mask, amps, regIds, (slot, amp, duration) -> {
            if (slot == VOICE_SLOT_0) observerLeaseVoice[0] = duration;
            if (slot == WRAITH_DIM_SLOT) observerLeaseWraith[0] = duration;
            return true;
        });
        assertEquals(2, resynced);
        assertEquals(SyncedEffectTracker.SYNC_DURATION, observerLeaseVoice[0]);
        assertEquals(SyncedEffectTracker.SYNC_DURATION, observerLeaseWraith[0]);

        // Advance to tick 600; newly tracked observer must never drop to 0
        for (long tick = 2; tick <= 600; tick++) {
            observerLeaseVoice[0]--;
            observerLeaseWraith[0]--;
            assertTrue(observerLeaseVoice[0] > 0, "Voice lease expired for late tracker at tick " + tick);
            assertTrue(observerLeaseWraith[0] > 0, "Wraith lease expired for late tracker at tick " + tick);
            tracker.reconcilePlayer(speaker, 200, tick, mask, amps, regIds, emitter);
        }

        Map<Category, CategoryStats> stats = tracker.snapshotStats();
        assertEquals(1, stats.get(Category.VOICE).trackingResyncPackets());
        assertEquals(1, stats.get(Category.WRAITH_DIMENSION).trackingResyncPackets());
        assertTrue(stats.get(Category.VOICE).estimatedBytes() > 0);
        assertTrue(stats.get(Category.WRAITH_DIMENSION).estimatedBytes() > 0);
    }

    @Test
    void respawnOrDimensionChangeResetsEntityIdWithoutSpuriousRemoveAndTracksDisguise() {
        SyncedEffectTracker tracker = new SyncedEffectTracker(defaultCategories(), DISGUISE_SLOT);
        int[] regIds = defaultRegistryIds();
        UUID player = UUID.randomUUID();
        int[] amps = new int[SyncedEffectTracker.SLOT_COUNT];

        List<String> events = new ArrayList<>();
        SyncedEffectTracker.PacketEmitter emitter = new SyncedEffectTracker.PacketEmitter() {
            @Override
            public int emitUpdate(int slot, int amplifier, int durationTicks, boolean renewal) {
                events.add("UPD:" + slot + ":" + renewal);
                return 2;
            }

            @Override
            public int emitRemove(int slot) {
                events.add("REM:" + slot);
                return 2;
            }
        };

        boolean disguise1 = tracker.reconcilePlayer(player, 10, 1, 1 << DISGUISE_SLOT, amps, regIds, emitter);
        assertTrue(disguise1);
        assertTrue(tracker.isDisguiseActive(player));
        assertEquals(List.of("UPD:14:false"), events);
        events.clear();

        // Respawn creates entityId=11 with no effects: must NOT emit REM for entityId=11
        boolean disguise2 = tracker.reconcilePlayer(player, 11, 2, 0, amps, regIds, emitter);
        assertFalse(disguise2);
        assertFalse(tracker.isDisguiseActive(player));
        assertFalse(tracker.hasState(player));
        assertTrue(events.isEmpty(), "Respawn with cleared effects must not send remove on new entityId");

        // Dimension switch keeps WRAITH_MANIFEST on entityId=12 -> fresh update sent
        tracker.reconcilePlayer(player, 11, 3, 1 << WRAITH_MANIFEST_SLOT, amps, regIds, emitter);
        events.clear();
        tracker.reconcilePlayer(player, 12, 4, 1 << WRAITH_MANIFEST_SLOT, amps, regIds, emitter);
        assertEquals(List.of("UPD:19:false"), events);

        // Pruning offline players cleans stale entries
        tracker.pruneMissingPlayers(Set.of());
        assertTrue(tracker.isEmpty());
    }

    @Test
    void steadyStateFortyPlayerVoiceLoadDramaticallyReducesPacketsAndBytes() {
        SyncedEffectTracker tracker = new SyncedEffectTracker(defaultCategories(), DISGUISE_SLOT);
        int[] regIds = defaultRegistryIds();
        int playerCount = 40;
        int observersPerSpeaker = playerCount - 1;
        UUID[] ids = new UUID[playerCount];
        for (int i = 0; i < playerCount; i++) {
            ids[i] = UUID.randomUUID();
        }
        int[] amps = new int[SyncedEffectTracker.SLOT_COUNT];
        int mask = 1 << VOICE_SLOT_0;

        SyncedEffectTracker.PacketEmitter emitter = new SyncedEffectTracker.PacketEmitter() {
            @Override public int emitUpdate(int slot, int amplifier, int durationTicks, boolean renewal) {
                return observersPerSpeaker;
            }
            @Override public int emitRemove(int slot) {
                return observersPerSpeaker;
            }
        };

        // Simulate 60 seconds (1200 ticks) at 20 TPS
        for (long tick = 0; tick < 1200; tick++) {
            for (int i = 0; i < playerCount; i++) {
                tracker.reconcilePlayer(ids[i], 1000 + i, tick, mask, amps, regIds, emitter);
            }
        }

        CategoryStats voiceStats = tracker.snapshotStats().get(Category.VOICE);
        // Legacy 10-tick broadcast over 1200 ticks = 120 broadcasts * 40 * 39 = 187,200 packets (3,120/s)
        long legacyPackets = 120L * playerCount * observersPerSpeaker;
        // New: 1 initial + 3 renewals (ticks 300, 600, 900) = 4 * 40 * 39 = 6,240 packets (~104/s, 96.7% reduction)
        assertEquals(4L * playerCount * observersPerSpeaker, voiceStats.totalPackets());
        assertTrue(voiceStats.totalPackets() < legacyPackets / 20,
                "Expected >95% packet reduction vs legacy 10-tick polling");
        assertTrue(voiceStats.estimatedBytes() > 0);
        // Exact per-packet byte estimate sanity check
        int singlePacketBytes = SyncedEffectTracker.estimateUpdatePacketBytes(1000, regIds[VOICE_SLOT_0], 0,
                SyncedEffectTracker.SYNC_DURATION);
        assertTrue(singlePacketBytes >= 6 && singlePacketBytes <= 12);
    }
}
