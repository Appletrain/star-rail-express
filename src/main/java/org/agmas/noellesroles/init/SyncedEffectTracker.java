// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.init;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Pure state machine and packet/byte telemetry engine for server-to-tracking-observer
 * synchronization of custom {@code MobEffect}s.
 *
 * <p>Replaces six separate 10-tick full-server broadcast loops with one change-driven +
 * lease-renewal engine:
 * <ul>
 *   <li>Initial activation and amplifier changes sync immediately.</li>
 *   <li>Removal syncs immediately so client effects never linger.</li>
 *   <li>Steady-state effects renew every {@link #RENEW_INTERVAL} ticks with a
 *       {@link #SYNC_DURATION}-tick lease (100-tick / 5-second safety margin against early expiry).</li>
 *   <li>New tracking observers receive an immediate resync of live active effects; since
 *       {@code SYNC_DURATION - RENEW_INTERVAL = 100 > 0}, newly tracked observers also never expire early.</li>
 * </ul>
 */
public final class SyncedEffectTracker {
    public static final int SYNC_DURATION = 400;
    public static final int RENEW_INTERVAL = 300;
    public static final int SLOT_COUNT = 20;

    public enum Category {
        VOICE,
        DISGUISE,
        FOOTSTEP_VANISH,
        NOSTALGIST_BACKWORLD,
        BACKWORLD_OUTLINE,
        WRAITH_DIMENSION
    }

    public record CategoryStats(
            long updatePackets,
            long renewalPackets,
            long removePackets,
            long trackingResyncPackets,
            long estimatedBytes) {
        public long totalPackets() {
            return updatePackets + renewalPackets + removePackets + trackingResyncPackets;
        }
    }

    public interface PacketEmitter {
        /**
         * Sends an effect add/update/renewal packet to all tracking recipients of the subject.
         *
         * @return number of recipients that received the packet
         */
        int emitUpdate(int slot, int amplifier, int durationTicks, boolean renewal);

        /**
         * Sends an effect removal packet to all tracking recipients of the subject.
         *
         * @return number of recipients that received the packet
         */
        int emitRemove(int slot);
    }

    public interface SingleObserverEmitter {
        /**
         * Sends an effect update packet to a single newly tracking observer.
         *
         * @return true if sent
         */
        boolean emitResync(int slot, int amplifier, int durationTicks);
    }

    private static final class MutableCategoryStats {
        final AtomicLong updatePackets = new AtomicLong();
        final AtomicLong renewalPackets = new AtomicLong();
        final AtomicLong removePackets = new AtomicLong();
        final AtomicLong trackingResyncPackets = new AtomicLong();
        final AtomicLong estimatedBytes = new AtomicLong();

        CategoryStats snapshot() {
            return new CategoryStats(
                    updatePackets.get(),
                    renewalPackets.get(),
                    removePackets.get(),
                    trackingResyncPackets.get(),
                    estimatedBytes.get());
        }

        void reset() {
            updatePackets.set(0L);
            renewalPackets.set(0L);
            removePackets.set(0L);
            trackingResyncPackets.set(0L);
            estimatedBytes.set(0L);
        }
    }

    private static final class PlayerState {
        int entityId;
        int activeMask;
        final int[] amplifiers = new int[SLOT_COUNT];
        final long[] nextRenewTick = new long[SLOT_COUNT];

        PlayerState(int entityId) {
            this.entityId = entityId;
        }
    }

    private final Category[] slotCategories;
    private final int disguiseSlot;
    private final Map<UUID, PlayerState> states = new HashMap<>();
    private final EnumMap<Category, MutableCategoryStats> stats = new EnumMap<>(Category.class);

    public SyncedEffectTracker(Category[] slotCategories, int disguiseSlot) {
        if (slotCategories.length != SLOT_COUNT) {
            throw new IllegalArgumentException("Expected " + SLOT_COUNT + " slots, got " + slotCategories.length);
        }
        this.slotCategories = slotCategories.clone();
        this.disguiseSlot = disguiseSlot;
        for (Category category : Category.values()) {
            stats.put(category, new MutableCategoryStats());
        }
    }

    public boolean isEmpty() {
        return states.isEmpty();
    }

    public boolean hasState(UUID playerId) {
        return states.containsKey(playerId);
    }

    public boolean isDisguiseActive(UUID playerId) {
        PlayerState state = states.get(playerId);
        return state != null && disguiseSlot >= 0 && (state.activeMask & (1 << disguiseSlot)) != 0;
    }

    /**
     * Reconciles a player's current synced effect bitmask and amplifiers against tracked state.
     *
     * @return {@code true} if the disguise bit is active after reconciliation
     */
    public boolean reconcilePlayer(
            UUID playerId,
            int entityId,
            long tick,
            int currentMask,
            int[] currentAmplifiers,
            int[] effectRegistryIds,
            PacketEmitter emitter) {
        PlayerState state = states.get(playerId);
        if (state == null && currentMask == 0) {
            return false;
        }
        if (state != null && state.entityId != entityId) {
            // Respawn or dimension transition replaced the entity instance; observers already
            // received entity removal for the old entityId, so treat the new entityId as fresh.
            state.entityId = entityId;
            state.activeMask = 0;
        }
        if (state == null) {
            state = new PlayerState(entityId);
            states.put(playerId, state);
        }

        int prevMask = state.activeMask;
        int unionMask = prevMask | currentMask;
        int bits = unionMask;
        while (bits != 0) {
            int slot = Integer.numberOfTrailingZeros(bits);
            bits &= bits - 1;
            int bit = 1 << slot;
            boolean wasActive = (prevMask & bit) != 0;
            boolean isActive = (currentMask & bit) != 0;
            if (isActive) {
                int amp = currentAmplifiers[slot];
                if (!wasActive || state.amplifiers[slot] != amp) {
                    int sent = emitter.emitUpdate(slot, amp, SYNC_DURATION, false);
                    state.amplifiers[slot] = amp;
                    state.nextRenewTick[slot] = tick + RENEW_INTERVAL;
                    if (sent > 0) {
                        recordUpdate(slot, entityId, effectRegistryIds[slot], amp, SYNC_DURATION, sent, false);
                    }
                } else if (tick >= state.nextRenewTick[slot]) {
                    int sent = emitter.emitUpdate(slot, amp, SYNC_DURATION, true);
                    state.nextRenewTick[slot] = tick + RENEW_INTERVAL;
                    if (sent > 0) {
                        recordUpdate(slot, entityId, effectRegistryIds[slot], amp, SYNC_DURATION, sent, true);
                    }
                }
            } else if (wasActive) {
                int sent = emitter.emitRemove(slot);
                state.nextRenewTick[slot] = 0L;
                if (sent > 0) {
                    recordRemove(slot, entityId, effectRegistryIds[slot], sent);
                }
            }
        }

        state.activeMask = currentMask;
        if (currentMask == 0) {
            states.remove(playerId);
            return false;
        }
        return disguiseSlot >= 0 && (currentMask & (1 << disguiseSlot)) != 0;
    }

    /**
     * Resyncs all currently active synced effects of {@code subject} to one newly tracking observer.
     */
    public int emitTrackingResync(
            int entityId,
            int liveMask,
            int[] liveAmplifiers,
            int[] effectRegistryIds,
            SingleObserverEmitter emitter) {
        if (liveMask == 0) {
            return 0;
        }
        int sentTotal = 0;
        int bits = liveMask;
        while (bits != 0) {
            int slot = Integer.numberOfTrailingZeros(bits);
            bits &= bits - 1;
            int amp = liveAmplifiers[slot];
            if (emitter.emitResync(slot, amp, SYNC_DURATION)) {
                sentTotal++;
                MutableCategoryStats bucket = stats.get(slotCategories[slot]);
                bucket.trackingResyncPackets.incrementAndGet();
                bucket.estimatedBytes.addAndGet(
                        estimateUpdatePacketBytes(entityId, effectRegistryIds[slot], amp, SYNC_DURATION));
            }
        }
        return sentTotal;
    }

    public void removePlayer(UUID playerId) {
        states.remove(playerId);
    }

    public void pruneMissingPlayers(Set<UUID> onlineIds) {
        if (states.isEmpty()) {
            return;
        }
        Iterator<UUID> it = states.keySet().iterator();
        while (it.hasNext()) {
            if (!onlineIds.contains(it.next())) {
                it.remove();
            }
        }
    }

    public void clear() {
        states.clear();
    }

    public Map<Category, CategoryStats> snapshotStats() {
        EnumMap<Category, CategoryStats> out = new EnumMap<>(Category.class);
        for (Map.Entry<Category, MutableCategoryStats> entry : stats.entrySet()) {
            out.put(entry.getKey(), entry.getValue().snapshot());
        }
        return out;
    }

    public void resetStats() {
        for (MutableCategoryStats bucket : stats.values()) {
            bucket.reset();
        }
    }

    private void recordUpdate(
            int slot,
            int entityId,
            int effectRegistryId,
            int amp,
            int duration,
            int recipients,
            boolean renewal) {
        MutableCategoryStats bucket = stats.get(slotCategories[slot]);
        if (renewal) {
            bucket.renewalPackets.addAndGet(recipients);
        } else {
            bucket.updatePackets.addAndGet(recipients);
        }
        long packetBytes = estimateUpdatePacketBytes(entityId, effectRegistryId, amp, duration);
        bucket.estimatedBytes.addAndGet(packetBytes * recipients);
    }

    private void recordRemove(int slot, int entityId, int effectRegistryId, int recipients) {
        MutableCategoryStats bucket = stats.get(slotCategories[slot]);
        bucket.removePackets.addAndGet(recipients);
        long packetBytes = estimateRemovePacketBytes(entityId, effectRegistryId);
        bucket.estimatedBytes.addAndGet(packetBytes * recipients);
    }

    /**
     * Estimates wire bytes of {@code ClientboundUpdateMobEffectPacket}:
     * packetId(1) + VarInt(entityId) + VarInt(effectId + 1) + VarInt(amp) + VarInt(duration) + flags(1).
     */
    public static int estimateUpdatePacketBytes(int entityId, int effectRegistryId, int amplifier, int durationTicks) {
        return 1 + varIntSize(entityId) + varIntSize(Math.max(0, effectRegistryId) + 1)
                + varIntSize(amplifier) + varIntSize(durationTicks) + 1;
    }

    /**
     * Estimates wire bytes of {@code ClientboundRemoveMobEffectPacket}:
     * packetId(1) + VarInt(entityId) + VarInt(effectId + 1).
     */
    public static int estimateRemovePacketBytes(int entityId, int effectRegistryId) {
        return 1 + varIntSize(entityId) + varIntSize(Math.max(0, effectRegistryId) + 1);
    }

    static int varIntSize(int value) {
        int v = value;
        int bytes = 1;
        while ((v & ~0x7F) != 0) {
            v >>>= 7;
            bytes++;
        }
        return bytes;
    }
}
