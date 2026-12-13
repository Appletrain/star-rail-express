// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Bounded non-blocking chunk readiness &amp; prefetch window for main-thread map reset tasks.
 *
 * <p>Checks {@link net.minecraft.server.level.ServerChunkCache#getChunkNow(int, int)} before
 * reading or mutating any chunk. Unloaded chunks are requested via a short-lived region ticket
 * capped at {@code maxInFlight} simultaneous tickets so Minecraft's chunk I/O workers load them
 * off-thread without blocking the server tick. Tickets are released immediately once chunks leave
 * the active/lookahead window or when the task finishes/cancels.</p>
 */
final class ResetChunkLoadWindow {
    private static final Logger LOGGER = LoggerFactory.getLogger(ResetChunkLoadWindow.class);
    static final int DEFAULT_MAX_IN_FLIGHT = 8;
    static final int DEFAULT_TIMEOUT_TICKS = 100;
    private static final int TICKET_EXPIRY_TICKS = 200;

    private static final TicketType<ChunkPos> RESET_CHUNK_TICKET = TicketType.create(
            "sre_map_reset", Comparator.comparingLong(ChunkPos::toLong), TICKET_EXPIRY_TICKS);

    interface ChunkBridge {
        @Nullable Object getLoadedChunk(int cx, int cz);
        void requestChunk(ChunkPos pos);
        void releaseChunk(ChunkPos pos);
        @Nullable Object forceLoadChunk(int cx, int cz);
        long currentTick();
    }

    private static final class ServerLevelChunkBridge implements ChunkBridge {
        private final ServerLevel level;

        ServerLevelChunkBridge(ServerLevel level) {
            this.level = level;
        }

        @Override
        public @Nullable LevelChunk getLoadedChunk(int cx, int cz) {
            return level.getChunkSource().getChunkNow(cx, cz);
        }

        @Override
        public void requestChunk(ChunkPos pos) {
            // Radius 1 gives level 32 at pos and level 33 (FULL) on its 1-chunk border required by prepareAccessibleChunk.
            level.getChunkSource().addRegionTicket(RESET_CHUNK_TICKET, pos, 1, pos);
        }

        @Override
        public void releaseChunk(ChunkPos pos) {
            level.getChunkSource().removeRegionTicket(RESET_CHUNK_TICKET, pos, 1, pos);
        }

        @Override
        public LevelChunk forceLoadChunk(int cx, int cz) {
            return level.getChunk(cx, cz);
        }

        @Override
        public long currentTick() {
            return level.getServer() != null ? level.getServer().getTickCount() : level.getGameTime();
        }
    }

    private static final class TicketRecord {
        final long requestedAtTick;
        int waitCalls;

        TicketRecord(long requestedAtTick) {
            this.requestedAtTick = requestedAtTick;
        }
    }

    private final ChunkBridge bridge;
    private final int maxInFlight;
    private final int timeoutTicks;
    private final Map<ChunkPos, TicketRecord> activeTickets = new LinkedHashMap<>();
    private final Set<ChunkPos> reusableRetain = new LinkedHashSet<>();
    private int waitTicks;
    private int timeoutFallbacks;

    ResetChunkLoadWindow(ServerLevel level) {
        this(new ServerLevelChunkBridge(level), DEFAULT_MAX_IN_FLIGHT, DEFAULT_TIMEOUT_TICKS);
    }

    ResetChunkLoadWindow(ChunkBridge bridge, int maxInFlight, int timeoutTicks) {
        this.bridge = bridge;
        this.maxInFlight = Math.max(1, maxInFlight);
        this.timeoutTicks = Math.max(1, timeoutTicks);
    }

    /**
     * Checks whether all {@code required} chunks are currently loaded.
     *
     * <p>Any active ticket outside {@code required ∪ lookahead} is immediately released. Missing
     * chunks in {@code required} are requested with priority (evicting pure lookahead tickets if
     * the in-flight limit is full); remaining slots are filled with unloaded {@code lookahead}
     * chunks. If a required chunk remains unloaded past {@code timeoutTicks}, it falls back to
     * loading that single stalled chunk synchronously so match start cannot deadlock.</p>
     *
     * @return {@code true} iff every chunk in {@code required} is now loaded and ready for use
     */
    boolean ensureReady(Collection<ChunkPos> required, Collection<ChunkPos> lookahead) {
        reusableRetain.clear();
        if (required != null) {
            reusableRetain.addAll(required);
        }
        if (lookahead != null) {
            reusableRetain.addAll(lookahead);
        }

        // Release tickets that are no longer needed by the current or lookahead steps.
        if (!activeTickets.isEmpty()) {
            Iterator<Map.Entry<ChunkPos, TicketRecord>> it = activeTickets.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<ChunkPos, TicketRecord> entry = it.next();
                if (!reusableRetain.contains(entry.getKey())) {
                    bridge.releaseChunk(entry.getKey());
                    it.remove();
                }
            }
        }

        long nowTick = bridge.currentTick();
        boolean allReady = true;

        if (required != null) {
            for (ChunkPos pos : required) {
                if (bridge.getLoadedChunk(pos.x, pos.z) != null) {
                    continue;
                }
                TicketRecord record = activeTickets.get(pos);
                if (record == null) {
                    makeRoomForRequired(required);
                    bridge.requestChunk(pos);
                    activeTickets.put(pos, new TicketRecord(nowTick));
                    allReady = false;
                } else {
                    record.waitCalls++;
                    long waited = Math.max(nowTick - record.requestedAtTick, record.waitCalls);
                    if (waited >= timeoutTicks) {
                        LOGGER.warn("Map reset timed out waiting {} ticks for chunk ({}, {}); falling back to direct load",
                                waited, pos.x, pos.z);
                        bridge.forceLoadChunk(pos.x, pos.z);
                        timeoutFallbacks++;
                        if (bridge.getLoadedChunk(pos.x, pos.z) == null) {
                            allReady = false;
                        }
                    } else {
                        allReady = false;
                    }
                }
            }
        }

        // Prefetch unloaded lookahead chunks within remaining ticket capacity.
        if (lookahead != null && activeTickets.size() < maxInFlight) {
            for (ChunkPos pos : lookahead) {
                if (activeTickets.size() >= maxInFlight) {
                    break;
                }
                if (activeTickets.containsKey(pos)) {
                    continue;
                }
                if (bridge.getLoadedChunk(pos.x, pos.z) != null) {
                    continue;
                }
                bridge.requestChunk(pos);
                activeTickets.put(pos, new TicketRecord(nowTick));
            }
        }

        if (!allReady) {
            waitTicks++;
        }
        return allReady;
    }

    private void makeRoomForRequired(Collection<ChunkPos> required) {
        if (activeTickets.size() < maxInFlight) {
            return;
        }
        Iterator<Map.Entry<ChunkPos, TicketRecord>> it = activeTickets.entrySet().iterator();
        while (it.hasNext() && activeTickets.size() >= maxInFlight) {
            Map.Entry<ChunkPos, TicketRecord> entry = it.next();
            if (!required.contains(entry.getKey())) {
                bridge.releaseChunk(entry.getKey());
                it.remove();
            }
        }
    }

    /** Releases any held tickets that are not in {@code retain}. */
    void pruneExcept(Collection<ChunkPos> retain) {
        if (activeTickets.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<ChunkPos, TicketRecord>> it = activeTickets.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<ChunkPos, TicketRecord> entry = it.next();
            if (retain == null || !retain.contains(entry.getKey())) {
                bridge.releaseChunk(entry.getKey());
                it.remove();
            }
        }
    }

    /** Releases every active ticket immediately. Idempotent. */
    void releaseAll() {
        if (activeTickets.isEmpty()) {
            return;
        }
        for (ChunkPos pos : activeTickets.keySet()) {
            bridge.releaseChunk(pos);
        }
        activeTickets.clear();
    }

    int activeTicketCount() {
        return activeTickets.size();
    }

    int waitTicks() {
        return waitTicks;
    }

    int timeoutFallbacks() {
        return timeoutFallbacks;
    }
}
