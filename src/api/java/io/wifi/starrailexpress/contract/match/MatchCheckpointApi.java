// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.contract.match;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Unified server-side checkpoint contract for time-rollback moments and skills. */
public final class MatchCheckpointApi {
    private static volatile Service service;

    private MatchCheckpointApi() {}

    public static synchronized void install(Service impl) {
        if (service != null) throw new IllegalStateException("MatchCheckpointApi already installed");
        service = Objects.requireNonNull(impl);
    }

    public static boolean isInstalled() { return service != null; }

    private static Service req() {
        Service s = service;
        if (s == null) throw new IllegalStateException("MatchCheckpointApi not installed");
        return s;
    }

    public static UUID capture(ServerLevel level) { return capture(level, CaptureOptions.defaults()); }
    public static UUID capture(ServerLevel level, CaptureOptions options) {
        return req().capture(Objects.requireNonNull(level), Objects.requireNonNull(options));
    }

    public static boolean restore(UUID windowId, MinecraftServer server) {
        return restore(windowId, server, RestoreOptions.defaults());
    }
    public static boolean restore(UUID windowId, MinecraftServer server, RestoreOptions options) {
        return windowId != null && server != null && req().restore(windowId, server, Objects.requireNonNull(options));
    }

    public static boolean restoreAfterCurrentTick(UUID windowId, MinecraftServer server,
            RestoreOptions options, @Nullable Runnable afterWorldRestore) {
        return windowId != null && server != null
                && req().restoreAfterCurrentTick(windowId, server, Objects.requireNonNull(options), afterWorldRestore);
    }

    public static void discard(@Nullable UUID windowId) {
        Service s = service;
        if (windowId != null && s != null) s.discard(windowId);
    }

    public static boolean hasCheckpoint(@Nullable UUID windowId) {
        Service s = service;
        return windowId != null && s != null && s.hasCheckpoint(windowId);
    }

    public static int capturedItemCount(@Nullable UUID windowId) {
        Service s = service;
        return windowId == null || s == null ? -1 : s.capturedItemCount(windowId);
    }

    public static int capturedContainerCount(@Nullable UUID windowId) {
        Service s = service;
        return windowId == null || s == null ? -1 : s.capturedContainerCount(windowId);
    }

    public static void clearPlayerTransientSlots(@Nullable ServerPlayer player) {
        Service s = service;
        if (player != null && s != null) s.clearPlayerTransientSlots(player);
    }

    public static Map<ResourceLocation, ItemStack> snapshotExtraSlots(@Nullable ServerPlayer player) {
        Service s = service;
        return player == null || s == null ? Map.of() : s.snapshotExtraSlots(player);
    }

    public static void restoreExtraSlots(@Nullable ServerPlayer player, @Nullable Map<ResourceLocation, ItemStack> slots) {
        Service s = service;
        if (player != null && s != null) s.restoreExtraSlots(player, slots == null ? Map.of() : slots);
    }

    public static void clearLevel(@Nullable ServerLevel level) {
        Service s = service;
        if (level != null && s != null) s.clearLevel(level);
    }

    public static void clearAll() {
        Service s = service;
        if (s != null) s.clearAll();
    }

    public interface Service {
        UUID capture(ServerLevel level, CaptureOptions options);
        boolean restore(UUID windowId, MinecraftServer server, RestoreOptions options);
        boolean restoreAfterCurrentTick(UUID windowId, MinecraftServer server, RestoreOptions options,
                @Nullable Runnable afterWorldRestore);
        void discard(UUID windowId);
        boolean hasCheckpoint(UUID windowId);
        int capturedItemCount(UUID windowId);
        int capturedContainerCount(UUID windowId);
        void clearPlayerTransientSlots(ServerPlayer player);
        Map<ResourceLocation, ItemStack> snapshotExtraSlots(ServerPlayer player);
        void restoreExtraSlots(ServerPlayer player, Map<ResourceLocation, ItemStack> slots);
        void clearLevel(ServerLevel level);
        void clearAll();
    }

    public static final class CaptureOptions {
        private static final CaptureOptions DEFAULTS = new CaptureOptions(null, true, true, false, Set.of(), null, true, true);
        private final @Nullable UUID windowId;
        private final boolean captureWorldItems;
        private final boolean captureContainers;
        private final boolean captureBodies;
        private final Set<UUID> excludedBodyOwners;
        private final @Nullable AABB areaOverride;
        private final boolean fireBeforeCaptureEvents;
        private final boolean emitLifecycleEvents;

        public CaptureOptions(@Nullable UUID windowId, boolean captureWorldItems, boolean captureContainers,
                boolean captureBodies, @Nullable Set<UUID> excludedBodyOwners, @Nullable AABB areaOverride,
                boolean fireBeforeCaptureEvents, boolean emitLifecycleEvents) {
            this.windowId = windowId;
            this.captureWorldItems = captureWorldItems;
            this.captureContainers = captureContainers;
            this.captureBodies = captureBodies;
            this.excludedBodyOwners = excludedBodyOwners == null || excludedBodyOwners.isEmpty() ? Set.of() : Set.copyOf(excludedBodyOwners);
            this.areaOverride = areaOverride;
            this.fireBeforeCaptureEvents = fireBeforeCaptureEvents;
            this.emitLifecycleEvents = emitLifecycleEvents;
        }

        public static CaptureOptions defaults() { return DEFAULTS; }
        public @Nullable UUID windowId() { return windowId; }
        public boolean captureWorldItems() { return captureWorldItems; }
        public boolean captureContainers() { return captureContainers; }
        public boolean captureBodies() { return captureBodies; }
        public Set<UUID> excludedBodyOwners() { return excludedBodyOwners; }
        public @Nullable AABB areaOverride() { return areaOverride; }
        public boolean fireBeforeCaptureEvents() { return fireBeforeCaptureEvents; }
        public boolean emitLifecycleEvents() { return emitLifecycleEvents; }

        public CaptureOptions withWindowId(@Nullable UUID id) {
            return new CaptureOptions(id, captureWorldItems, captureContainers, captureBodies, excludedBodyOwners, areaOverride, fireBeforeCaptureEvents, emitLifecycleEvents);
        }
        public CaptureOptions withCaptureBodies(boolean v) {
            return new CaptureOptions(windowId, captureWorldItems, captureContainers, v, excludedBodyOwners, areaOverride, fireBeforeCaptureEvents, emitLifecycleEvents);
        }
        public CaptureOptions withExcludedBodyOwners(@Nullable Set<UUID> owners) {
            return new CaptureOptions(windowId, captureWorldItems, captureContainers, captureBodies, owners, areaOverride, fireBeforeCaptureEvents, emitLifecycleEvents);
        }
        public CaptureOptions withAreaOverride(@Nullable AABB box) {
            return new CaptureOptions(windowId, captureWorldItems, captureContainers, captureBodies, excludedBodyOwners, box, fireBeforeCaptureEvents, emitLifecycleEvents);
        }
        public CaptureOptions withFireBeforeCaptureEvents(boolean v) {
            return new CaptureOptions(windowId, captureWorldItems, captureContainers, captureBodies, excludedBodyOwners, areaOverride, v, emitLifecycleEvents);
        }
        public CaptureOptions withEmitLifecycleEvents(boolean v) {
            return new CaptureOptions(windowId, captureWorldItems, captureContainers, captureBodies, excludedBodyOwners, areaOverride, fireBeforeCaptureEvents, v);
        }
    }

    public static final class RestoreOptions {
        private static final RestoreOptions DEFAULTS = new RestoreOptions(true, true, null, Set.of(), true, Set.of(), null, false);
        private final boolean restoreWorldItems;
        private final boolean restoreContainers;
        private final @Nullable Boolean restoreBodies;
        private final Set<UUID> excludedBodyOwners;
        private final boolean clearPlayerCursorAndCrafting;
        private final Set<UUID> excludedPlayersFromContainerClose;
        private final @Nullable Set<UUID> restoredPlayers;
        private final boolean skipRestoreEventIfNoPlayers;

        public RestoreOptions(boolean restoreWorldItems, boolean restoreContainers, @Nullable Boolean restoreBodies,
                @Nullable Set<UUID> excludedBodyOwners, boolean clearPlayerCursorAndCrafting,
                @Nullable Set<UUID> excludedPlayersFromContainerClose, @Nullable Set<UUID> restoredPlayers,
                boolean skipRestoreEventIfNoPlayers) {
            this.restoreWorldItems = restoreWorldItems;
            this.restoreContainers = restoreContainers;
            this.restoreBodies = restoreBodies;
            this.excludedBodyOwners = excludedBodyOwners == null || excludedBodyOwners.isEmpty() ? Set.of() : Set.copyOf(excludedBodyOwners);
            this.clearPlayerCursorAndCrafting = clearPlayerCursorAndCrafting;
            this.excludedPlayersFromContainerClose = excludedPlayersFromContainerClose == null || excludedPlayersFromContainerClose.isEmpty()
                    ? Set.of() : Set.copyOf(excludedPlayersFromContainerClose);
            this.restoredPlayers = restoredPlayers == null ? null : Set.copyOf(restoredPlayers);
            this.skipRestoreEventIfNoPlayers = skipRestoreEventIfNoPlayers;
        }

        public static RestoreOptions defaults() { return DEFAULTS; }
        public boolean restoreWorldItems() { return restoreWorldItems; }
        public boolean restoreContainers() { return restoreContainers; }
        public @Nullable Boolean restoreBodies() { return restoreBodies; }
        public Set<UUID> excludedBodyOwners() { return excludedBodyOwners; }
        public boolean clearPlayerCursorAndCrafting() { return clearPlayerCursorAndCrafting; }
        public Set<UUID> excludedPlayersFromContainerClose() { return excludedPlayersFromContainerClose; }
        public @Nullable Set<UUID> restoredPlayers() { return restoredPlayers; }
        public boolean skipRestoreEventIfNoPlayers() { return skipRestoreEventIfNoPlayers; }

        public RestoreOptions withExcludedBodyOwners(@Nullable Set<UUID> owners) {
            return new RestoreOptions(restoreWorldItems, restoreContainers, restoreBodies, owners, clearPlayerCursorAndCrafting, excludedPlayersFromContainerClose, restoredPlayers, skipRestoreEventIfNoPlayers);
        }
        public RestoreOptions withExcludedPlayers(@Nullable Set<UUID> players) {
            return new RestoreOptions(restoreWorldItems, restoreContainers, restoreBodies, excludedBodyOwners, clearPlayerCursorAndCrafting, players, restoredPlayers, skipRestoreEventIfNoPlayers);
        }
        public RestoreOptions withRestoredPlayers(@Nullable Set<UUID> players, boolean skipIfEmpty) {
            return new RestoreOptions(restoreWorldItems, restoreContainers, restoreBodies, excludedBodyOwners, clearPlayerCursorAndCrafting, excludedPlayersFromContainerClose, players, skipIfEmpty);
        }
    }
}
