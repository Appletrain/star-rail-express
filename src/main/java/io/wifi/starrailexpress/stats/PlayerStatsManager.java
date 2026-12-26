// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.stats;

import com.google.gson.JsonSyntaxException;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.game.data.PlayerStatsData;
import io.wifi.starrailexpress.network.PlayerDataPartSyncPayload;
import io.wifi.starrailexpress.network.PlayerStatsSyncPayload;
import io.wifi.starrailexpress.util.PlayerStatsSerializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import io.wifi.starrailexpress.game.ServerDisconnect;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.Util;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.LongSupplier;

public final class PlayerStatsManager {
    private static final Logger LOGGER = LoggerFactory.getLogger(PlayerStatsManager.class);
    private static final String DATABASE_KEY = "stats";
    private static final String STATS_DIR = "play_stats";
    static final long SAVE_INTERVAL_MS = 5_000L;
    private static final int STAGGER_BUCKETS = 100;
    private static final long STAGGER_STEP_MS = SAVE_INTERVAL_MS / STAGGER_BUCKETS;
    static final int MAX_PLAYERS_PROCESSED_PER_TICK = 4;
    private static final long DATABASE_LOAD_RETRY_MS = 15_000L;
    private static final long DATABASE_FLUSH_TIMEOUT_MS = 4_000L;

    record CachedSnapshot(long updatedAt, long contentVersion, String json) {}

    private static final Map<UUID, Entry> STATS = new ConcurrentHashMap<>();
    private static int tickCursor;

    // Package-private hooks for deterministic unit tests (default to production implementations).
    static volatile BiFunction<PlayerStats, Long, String> serializer = PlayerStatsSerializer::toJson;
    static volatile Function<UUID, Path> pathResolver = PlayerStatsManager::defaultSaveFilePath;
    static volatile LongSupplier clock = System::currentTimeMillis;

    private PlayerStatsManager() {
    }

    public static void registerEvents() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> onPlayerJoin(handler.getPlayer()));
        ServerDisconnect.connection((handler, server) -> onPlayerDisconnect(handler.getPlayer()));
        ServerTickEvents.END_SERVER_TICK.register(PlayerStatsManager::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(PlayerStatsManager::flushAllLocalBlocking);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            STATS.clear();
            tickCursor = 0;
        });
    }

    public static PlayerStats get(ServerPlayer player) { return get(player.getUUID()); }
    public static PlayerStats get(Player player) { return get(player.getUUID()); }
    public static PlayerStats get(UUID playerUuid) {
        return STATS.computeIfAbsent(playerUuid, PlayerStatsManager::newEntry).stats;
    }

    /** Non-allocating read-only lookup of a loaded player's total matches played. */
    public static int getTotalGamesPlayed(@org.jetbrains.annotations.Nullable UUID playerUuid) {
        if (playerUuid == null) { return 0; }
        Entry entry = STATS.get(playerUuid);
        return entry == null ? 0 : Math.max(0, entry.stats.getTotalGamesPlayed());
    }

    public static void syncTo(ServerPlayer viewer, UUID targetUuid) {
        Entry entry = STATS.get(targetUuid);
        if (entry == null) { return; }
        sendSnapshot(viewer, entry, false);
    }

    public static void flushDatabaseAsync(UUID playerUuid) {
        Entry entry = STATS.get(playerUuid);
        if (isOnlineEntry(entry)) { saveDatabaseAsync(null, entry, true); }
    }

    public static boolean flushDatabaseBlocking(UUID playerUuid) {
        Entry entry = STATS.get(playerUuid);
        if (!isOnlineEntry(entry) || !isDatabaseEnabled() || !entry.databaseLoaded) { return false; }
        long updatedAt = Math.max(1L, entry.updatedAt);
        boolean success = false;
        if (success) {
            entry.databaseDirty = false;
            entry.nextDatabaseSaveTime = clock.getAsLong() + SAVE_INTERVAL_MS;
        }
        return success;
    }

    static long staggerOffsetMs(UUID playerUuid) {
        return Math.floorMod(playerUuid.hashCode(), STAGGER_BUCKETS) * STAGGER_STEP_MS;
    }

    static CachedSnapshot getOrBuildSnapshot(Entry entry) {
        long updatedAt = entry.updatedAt;
        long contentVersion = entry.stats.getContentVersion();
        CachedSnapshot cached = entry.cachedSnapshot;
        if (cached != null && cached.updatedAt() == updatedAt && cached.contentVersion() == contentVersion) {
            return cached;
        }
        String json = serializer.apply(entry.stats, updatedAt);
        CachedSnapshot built = new CachedSnapshot(updatedAt, contentVersion, json);
        entry.cachedSnapshot = built;
        return built;
    }

    private static Entry newEntry(UUID playerUuid) {
        long now = clock.getAsLong();
        Entry entry = new Entry(new PlayerStats(playerUuid), staggerOffsetMs(playerUuid), now);
        entry.stats.setDirtyListener(() -> markDirty(entry));
        return entry;
    }

    private static void markDirty(Entry entry) {
        long now = clock.getAsLong();
        entry.updatedAt = Math.max(now, entry.updatedAt + 1L);
        entry.cachedSnapshot = null;
        entry.localDirty = true;
        entry.databaseDirty = true;
        entry.clientDirty = true;
    }

    private static void onPlayerJoin(ServerPlayer player) {
        long now = clock.getAsLong();
        Entry entry = STATS.computeIfAbsent(player.getUUID(), PlayerStatsManager::newEntry);
        entry.online = true;
        loadLocal(entry);
        sendSnapshot(player, entry, true);
        // Align per-player periodic save/sync to the player's staggered slot in (0, SAVE_INTERVAL_MS]
        // so save & sync reuse one snapshot while different players spread evenly across the 5-second window.
        long alignedNext = now + (entry.staggerOffsetMs > 0L ? entry.staggerOffsetMs : SAVE_INTERVAL_MS);
        entry.nextLocalSaveTime = alignedNext;
        entry.nextClientSyncTime = alignedNext;
        entry.nextDatabaseSaveTime = alignedNext;
        pullDatabase(player, entry);
    }

    private static void onPlayerDisconnect(ServerPlayer player) {
        Entry entry = STATS.get(player.getUUID());
        if (entry == null) { return; }
        entry.online = false;
        entry.forceDatabaseFlushPending = false;
        saveLocalBlocking(entry);
        STATS.remove(player.getUUID(), entry);
    }

    private static void tick(MinecraftServer server) {
        if (!SREConfig.instance().isStatsEnabled) { return; }
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        int total = players.size();
        if (total == 0) { return; }
        long now = clock.getAsLong();
        int startIndex = Math.floorMod(tickCursor, total);
        int processed = 0;
        int visited = 0;
        for (int i = 0; i < total && processed < MAX_PLAYERS_PROCESSED_PER_TICK; i++) {
            int idx = (startIndex + i) % total;
            visited = i + 1;
            ServerPlayer player = players.get(idx);
            Entry entry = STATS.get(player.getUUID());
            if (!isOnlineEntry(entry) || entry.localLoadFailed) { continue; }
            boolean didWork = false;
            if (entry.localDirty && !entry.localSaveInFlight && now >= entry.nextLocalSaveTime) {
                saveLocalAsync(entry, now);
                didWork = true;
            }
            if (entry.databaseDirty && !entry.databaseSaveInFlight && now >= entry.nextDatabaseSaveTime) {
                saveDatabaseAsync(player, entry, false);
                didWork = true;
            }
            if (isDatabaseEnabled() && !entry.databaseLoaded && !entry.databaseLoadInFlight
                    && now - entry.lastDatabaseLoadAttempt >= DATABASE_LOAD_RETRY_MS) {
                pullDatabase(player, entry);
                didWork = true;
            }
            if (entry.clientDirty && now >= entry.nextClientSyncTime) {
                sendSnapshot(player, entry, true);
                didWork = true;
            }
            if (didWork) {
                processed++;
            }
        }
        tickCursor = (startIndex + visited) % total;
    }

    static void loadLocal(Entry entry) {
        // A fast reconnect can reuse the live entry before its queued disconnect runs.
        // The in-memory snapshot may already be newer than the last persisted file.
        if (entry.localLoaded) return;
        Path path = getSaveFilePath(entry.stats.getPlayerUuid());
        // An inaccessible file can fail both exists() and notExists(). Only a confirmed
        // absence permits creating a new profile. Failed loads are retried on rejoin.
        if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) {
            entry.updatedAt = 0L;
            entry.persistedOnDisk = false;
            entry.cachedSnapshot = null;
            entry.localLoadFailed = false;
            entry.localLoaded = true;
            return;
        }
        try {
            PlayerStatsData data = PlayerStatsSerializer.fromJson(Files.readString(path, StandardCharsets.UTF_8));
            long fileTime = Files.getLastModifiedTime(path).toMillis();
            entry.stats.replaceWith(data);
            entry.updatedAt = data.getUpdatedAt() > 0L ? data.getUpdatedAt() : fileTime;
            entry.lastPersistedUpdatedAt = entry.updatedAt;
            entry.lastPersistedContentVersion = entry.stats.getContentVersion();
            entry.persistedOnDisk = true;
            entry.cachedSnapshot = null;
            entry.localDirty = false;
            entry.databaseDirty = false;
            entry.clientDirty = false;
            entry.localLoadFailed = false;
            entry.localLoaded = true;
            LOGGER.info("Loaded player stats for {} from local storage", entry.stats.getPlayerUuid());
        } catch (IOException | JsonSyntaxException exception) {
            entry.localLoadFailed = true;
            LOGGER.error("Failed to load local stats for {}. Saves disabled until a successful reload",
                    entry.stats.getPlayerUuid(), exception);
        }
    }

    private static void pullDatabase(ServerPlayer player, Entry entry) {}

    private static void sendSnapshot(ServerPlayer player, Entry entry, boolean updateSchedule) {
        if (entry.localLoadFailed || !SREConfig.instance().isStatsEnabled) { return; }
        CachedSnapshot snapshot = getOrBuildSnapshot(entry);
        ServerPlayNetworking.send(player, new PlayerStatsSyncPayload(entry.stats.getPlayerUuid(), snapshot.json()));
        ServerPlayNetworking.send(player,
                new PlayerDataPartSyncPayload(entry.stats.getPlayerUuid(), DATABASE_KEY, snapshot.json(), snapshot.updatedAt()));
        if (updateSchedule) {
            entry.clientDirty = false;
            entry.nextClientSyncTime = clock.getAsLong() + SAVE_INTERVAL_MS;
        }
    }

    private static void saveLocalAsync(Entry entry, long now) {
        if (entry.localLoadFailed || entry.localSaveInFlight) { return; }
        entry.localSaveInFlight = true;
        entry.localDirty = false;
        entry.nextLocalSaveTime = now + SAVE_INTERVAL_MS;
        CachedSnapshot snapshot = getOrBuildSnapshot(entry);
        Util.ioPool().execute(() -> {
            try {
                writeLocal(entry, snapshot.json(), snapshot.updatedAt(), snapshot.contentVersion());
            } catch (IOException exception) {
                entry.localDirty = true;
                LOGGER.error("Failed to save local stats for {}", entry.stats.getPlayerUuid(), exception);
            } finally {
                entry.localSaveInFlight = false;
            }
        });
    }

    static void saveLocalBlocking(Entry entry) {
        if (entry.localLoadFailed || (!entry.localLoaded && !entry.localDirty)) { return; }
        if (!entry.localDirty && entry.persistedOnDisk
                && entry.lastPersistedUpdatedAt >= entry.updatedAt
                && entry.lastPersistedContentVersion == entry.stats.getContentVersion()) {
            return;
        }
        try {
            CachedSnapshot snapshot = getOrBuildSnapshot(entry);
            writeLocal(entry, snapshot.json(), snapshot.updatedAt(), snapshot.contentVersion());
            entry.localDirty = false;
            entry.nextLocalSaveTime = clock.getAsLong() + SAVE_INTERVAL_MS;
        } catch (IOException exception) {
            LOGGER.error("Failed to flush local stats for {}", entry.stats.getPlayerUuid(), exception);
        }
    }

    static void writeLocal(Entry entry, String json, long updatedAt, long contentVersion) throws IOException {
        synchronized (entry.localWriteLock) {
            if (entry.localLoadFailed) { return; }
            if (entry.persistedOnDisk && (updatedAt < entry.lastPersistedUpdatedAt
                    || (updatedAt == entry.lastPersistedUpdatedAt
                    && contentVersion <= entry.lastPersistedContentVersion))) {
                return;
            }
            Path path = getSaveFilePath(entry.stats.getPlayerUuid());
            Files.createDirectories(path.getParent());
            Path temporary = Files.createTempFile(path.getParent(), path.getFileName().toString(), ".tmp");
            try {
                Files.writeString(temporary, json, StandardCharsets.UTF_8, StandardOpenOption.TRUNCATE_EXISTING);
                try {
                    Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                    Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
                }
                entry.lastPersistedUpdatedAt = updatedAt;
                entry.lastPersistedContentVersion = contentVersion;
                entry.persistedOnDisk = true;
            } finally {
                Files.deleteIfExists(temporary);
            }
        }
    }

    private static void saveDatabaseAsync(ServerPlayer player, Entry entry, boolean force) {
        if (!isOnlineEntry(entry) || !isDatabaseEnabled() || !entry.databaseLoaded || (!force && !entry.databaseDirty)) {
            return;
        }
        if (entry.databaseSaveInFlight) {
            entry.forceDatabaseFlushPending |= force;
            return;
        }
        entry.databaseSaveInFlight = true;
        entry.databaseDirty = false;
        entry.nextDatabaseSaveTime = clock.getAsLong() + SAVE_INTERVAL_MS;
        getOrBuildSnapshot(entry);
    }

    static void flushAllLocalBlocking(MinecraftServer server) {
        for (Entry entry : STATS.values()) {
            saveLocalBlocking(entry);
        }
    }

    static Entry entryForTest(UUID playerUuid) {
        return STATS.computeIfAbsent(playerUuid, PlayerStatsManager::newEntry);
    }

    static void resetForTest() {
        STATS.clear();
        tickCursor = 0;
        serializer = PlayerStatsSerializer::toJson;
        pathResolver = PlayerStatsManager::defaultSaveFilePath;
        clock = System::currentTimeMillis;
    }

    private static boolean isDatabaseEnabled() { return false; }

    private static boolean isOnlineEntry(Entry entry) {
        return entry != null && entry.online && STATS.get(entry.stats.getPlayerUuid()) == entry;
    }

    private static Path getSaveFilePath(UUID playerUuid) {
        return pathResolver.apply(playerUuid);
    }

    private static Path defaultSaveFilePath(UUID playerUuid) {
        return FabricLoader.getInstance().getConfigDir().resolve(STATS_DIR).resolve(playerUuid + ".json");
    }

    static final class Entry {
        final PlayerStats stats;
        final Object localWriteLock = new Object();
        final long staggerOffsetMs;
        volatile boolean online;
        volatile boolean localLoaded;
        volatile boolean localLoadFailed;
        volatile boolean databaseLoaded;
        volatile boolean databaseLoadInFlight;
        volatile boolean localDirty;
        volatile boolean databaseDirty;
        volatile boolean clientDirty;
        volatile boolean localSaveInFlight;
        volatile boolean databaseSaveInFlight;
        volatile boolean forceDatabaseFlushPending;
        volatile boolean databaseConflictPending;
        volatile boolean persistedOnDisk;
        volatile long updatedAt;
        volatile long lastPersistedUpdatedAt;
        volatile long lastPersistedContentVersion;
        volatile long nextLocalSaveTime;
        volatile long nextDatabaseSaveTime;
        volatile long lastDatabaseLoadAttempt;
        volatile long nextClientSyncTime;
        volatile CachedSnapshot cachedSnapshot;

        Entry(PlayerStats stats, long staggerOffsetMs, long now) {
            this.stats = stats;
            this.staggerOffsetMs = staggerOffsetMs;
            long initialDue = now + staggerOffsetMs;
            this.nextLocalSaveTime = initialDue;
            this.nextDatabaseSaveTime = initialDue;
            this.nextClientSyncTime = initialDue;
        }
    }
}
