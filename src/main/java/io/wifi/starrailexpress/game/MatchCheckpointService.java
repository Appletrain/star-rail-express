// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.ExtraSlotComponent;
import io.wifi.starrailexpress.contract.match.GameLifecycleEvents;
import io.wifi.starrailexpress.contract.match.MatchCheckpointApi;
import io.wifi.starrailexpress.contract.match.MatchCheckpointApi.CaptureOptions;
import io.wifi.starrailexpress.contract.match.MatchCheckpointApi.RestoreOptions;
import io.wifi.starrailexpress.contract.match.MatchCheckpointEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Default L1 implementation of {@link MatchCheckpointApi}.
 *
 * <p>Guarantees temporal consistency for ground drops ({@link ItemEntity}), container block entities,
 * player transient crafting/cursor slots, {@link ExtraSlotComponent}, and optional player body
 * snapshots across all rollback moments and role skills.</p>
 */
public final class MatchCheckpointService implements MatchCheckpointApi.Service {
    /** Content-layer adapter supplied at bootstrap so engine code avoids direct content entity imports. */
    public interface BodyAdapter {
        @Nullable EntityType<? extends Entity> entityType();
        @Nullable UUID ownerOf(Entity entity);
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("starrailexpress|MatchCheckpoint");
    private static final int PLAYER_CONTAINER_CHUNK_RADIUS = 4;

    private static final MatchCheckpointService INSTANCE = new MatchCheckpointService();

    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();
    private final ConcurrentLinkedQueue<PendingRestore> pendingRestores = new ConcurrentLinkedQueue<>();
    private volatile @Nullable BodyAdapter bodyAdapter;

    private MatchCheckpointService() {}

    public static void install() {
        if (!MatchCheckpointApi.isInstalled()) {
            MatchCheckpointApi.install(INSTANCE);
        }
    }

    public static void install(@Nullable BodyAdapter bodyAdapter) {
        INSTANCE.bodyAdapter = bodyAdapter;
        install();
    }

    /** Drains deferred restores at tick boundaries (after {@code killPlayer} drops, before next entity tick). */
    public static void tick(MinecraftServer server) {
        INSTANCE.drainPending(server);
    }

    /**
     * Pure spatial filter determining whether a world position belongs to the checkpoint's match space.
     *
     * <ul>
     *   <li>When {@code areaOverride} is non-null (scoped local skill), matches strictly inside {@code areaOverride}.</li>
     *   <li>Otherwise (match-wide moment), covers the entire dimension EXCEPT positions strictly inside
     *       {@code readyArea} and outside {@code playArea}. When {@code readyArea} overlaps {@code playArea}
     *       (e.g. default/unconfigured worlds), nothing inside {@code playArea} is excluded.</li>
     * </ul>
     */
    public static boolean isInMatchSpace(
            Vec3 pos,
            @Nullable AABB playArea,
            @Nullable AABB readyArea,
            @Nullable AABB areaOverride) {
        if (pos == null) {
            return false;
        }
        if (areaOverride != null) {
            return areaOverride.contains(pos);
        }
        if (readyArea != null && readyArea.contains(pos) && (playArea == null || !playArea.contains(pos))) {
            return false;
        }
        return true;
    }

    /** Strips entity {@code UUID} so restored entities always receive fresh UUIDs and never collide. */
    public static CompoundTag sanitizeEntitySnapshotNbt(CompoundTag tag) {
        if (tag != null) {
            tag.remove("UUID");
        }
        return tag;
    }

    @Override
    public UUID capture(ServerLevel level, CaptureOptions options) {
        UUID windowId = options.windowId() != null ? options.windowId() : UUID.randomUUID();
        if (options.fireBeforeCaptureEvents()) {
            MatchCheckpointEvents.BEFORE_CAPTURE.invoker().beforeCheckpointCapture(level, windowId);
            GameLifecycleEvents.BEFORE_REFUGEE_SNAPSHOT.invoker().run(level);
        }

        AreasWorldComponent areas = AreasWorldComponent.KEY.getNullable(level);
        AABB playArea = areas != null ? areas.getPlayArea() : null;
        AABB readyArea = areas != null ? areas.getReadyArea() : null;
        AABB areaOverride = options.areaOverride();

        List<CompoundTag> itemSnapshots = options.captureWorldItems()
                ? captureWorldItems(level, playArea, readyArea, areaOverride)
                : List.of();
        Map<BlockPos, List<ItemStack>> containerSnapshots = options.captureContainers()
                ? captureContainers(level, playArea, readyArea, areaOverride)
                : Map.of();
        List<CompoundTag> bodySnapshots = options.captureBodies()
                ? captureBodies(level, playArea, readyArea, areaOverride, options.excludedBodyOwners())
                : List.of();

        Session previous = sessions.put(windowId, new Session(
                windowId,
                level.dimension(),
                options,
                itemSnapshots,
                containerSnapshots,
                bodySnapshots));
        if (previous != null && previous.options.emitLifecycleEvents()) {
            MatchCheckpointEvents.DISCARDED.invoker().onCheckpointDiscarded(windowId, level);
        }

        if (options.emitLifecycleEvents()) {
            MatchCheckpointEvents.CAPTURED.invoker().onCheckpointCaptured(windowId, level);
        }
        LOGGER.debug("Captured match checkpoint window={} dim={} items={} containers={} bodies={}",
                windowId, level.dimension().location(), itemSnapshots.size(), containerSnapshots.size(), bodySnapshots.size());
        return windowId;
    }

    @Override
    public boolean restore(UUID windowId, MinecraftServer server, RestoreOptions options) {
        Session session = sessions.remove(windowId);
        if (session == null) {
            return false;
        }
        pendingRestores.removeIf(p -> windowId.equals(p.windowId));
        ServerLevel level = server.getLevel(session.dimension);
        if (level == null) {
            if (session.options.emitLifecycleEvents()) {
                MatchCheckpointEvents.DISCARDED.invoker().onCheckpointDiscarded(windowId, null);
            }
            return false;
        }

        AreasWorldComponent areas = AreasWorldComponent.KEY.getNullable(level);
        AABB playArea = areas != null ? areas.getPlayArea() : null;
        AABB readyArea = areas != null ? areas.getReadyArea() : null;
        AABB areaOverride = session.options.areaOverride();

        // 1. Clear cursor-carried stacks & 2x2 crafting grids and close open containers BEFORE touching drops
        if (options.clearPlayerCursorAndCrafting()) {
            Set<UUID> excluded = options.excludedPlayersFromContainerClose();
            for (ServerPlayer player : level.players()) {
                if (player == null || excluded.contains(player.getUUID())
                        || io.wifi.starrailexpress.api.PlayerParticipationFilter.isExcluded(player)) {
                    continue;
                }
                if (areaOverride != null && !areaOverride.contains(player.position())) {
                    continue;
                }
                clearPlayerTransientSlots(player);
            }
        }

        // 2. Restore container block entities
        if (options.restoreContainers() && session.options.captureContainers()) {
            restoreContainers(level, session.containerSnapshots);
        }

        // 3. Discard ALL ground drops created during the moment/skill and respawn pre-moment drops
        if (options.restoreWorldItems() && session.options.captureWorldItems()) {
            restoreWorldItems(level, playArea, readyArea, areaOverride, session.itemSnapshots);
        }

        // 4. Optionally restore player bodies
        boolean shouldRestoreBodies = options.restoreBodies() != null
                ? options.restoreBodies()
                : session.options.captureBodies();
        if (shouldRestoreBodies) {
            Set<UUID> excludedBodies = new HashSet<>(session.options.excludedBodyOwners());
            excludedBodies.addAll(options.excludedBodyOwners());
            restoreBodies(level, playArea, readyArea, areaOverride, session.bodySnapshots, excludedBodies);
        }

        // 5. Notify lifecycle listeners (e.g. Core MatchRollbackEvents -> Lottery live ledger)
        if (session.options.emitLifecycleEvents()) {
            Set<UUID> restoredPlayers = options.restoredPlayers();
            if (options.skipRestoreEventIfNoPlayers() && restoredPlayers != null && restoredPlayers.isEmpty()) {
                MatchCheckpointEvents.DISCARDED.invoker().onCheckpointDiscarded(windowId, level);
            } else {
                MatchCheckpointEvents.RESTORED.invoker().onCheckpointRestored(
                        windowId, level, restoredPlayers == null ? Set.of() : restoredPlayers);
            }
        }

        LOGGER.debug("Restored match checkpoint window={} dim={} items={} containers={}",
                windowId, level.dimension().location(), session.itemSnapshots.size(), session.containerSnapshots.size());
        return true;
    }

    @Override
    public boolean restoreAfterCurrentTick(
            UUID windowId,
            MinecraftServer server,
            RestoreOptions options,
            @Nullable Runnable afterWorldRestore) {
        Session session = sessions.get(windowId);
        if (session == null) {
            return false;
        }
        synchronized (session) {
            if (session.restoreScheduled || !sessions.containsKey(windowId)) {
                return false;
            }
            session.restoreScheduled = true;
        }
        pendingRestores.add(new PendingRestore(windowId, session.dimension, options, afterWorldRestore));
        return true;
    }

    @SuppressWarnings("removal")
    private void drainPending(MinecraftServer server) {
        if (server == null || pendingRestores.isEmpty()) {
            return;
        }
        PendingRestore pending;
        while ((pending = pendingRestores.poll()) != null) {
            try {
                boolean restored = restore(pending.windowId, server, pending.options);
                if (restored && pending.afterWorldRestore != null) {
                    pending.afterWorldRestore.run();
                }
            } catch (VirtualMachineError | ThreadDeath | LinkageError fatal) {
                throw fatal;
            } catch (Throwable t) {
                LOGGER.error("Deferred match checkpoint restore failed for window={}", pending.windowId, t);
            }
        }
    }

    @Override
    public void discard(UUID windowId) {
        pendingRestores.removeIf(p -> windowId.equals(p.windowId));
        Session removed = sessions.remove(windowId);
        if (removed != null && removed.options.emitLifecycleEvents()) {
            ServerLevel level = io.wifi.starrailexpress.SRE.SERVER != null
                    ? io.wifi.starrailexpress.SRE.SERVER.getLevel(removed.dimension)
                    : null;
            MatchCheckpointEvents.DISCARDED.invoker().onCheckpointDiscarded(windowId, level);
        }
    }

    @Override
    public boolean hasCheckpoint(UUID windowId) {
        return sessions.containsKey(windowId);
    }

    @Override
    public int capturedItemCount(UUID windowId) {
        Session s = sessions.get(windowId);
        return s == null ? -1 : s.itemSnapshots.size();
    }

    @Override
    public int capturedContainerCount(UUID windowId) {
        Session s = sessions.get(windowId);
        return s == null ? -1 : s.containerSnapshots.size();
    }

    @Override
    public void clearPlayerTransientSlots(ServerPlayer player) {
        if (player == null) {
            return;
        }
        if (player.containerMenu != null && !player.containerMenu.getCarried().isEmpty()) {
            player.containerMenu.setCarried(ItemStack.EMPTY);
        }
        if (player.inventoryMenu != null) {
            if (!player.inventoryMenu.getCarried().isEmpty()) {
                player.inventoryMenu.setCarried(ItemStack.EMPTY);
            }
            player.inventoryMenu.getCraftSlots().clearContent();
        }
        if (player.containerMenu != null && player.containerMenu != player.inventoryMenu) {
            player.closeContainer();
        }
    }

    @Override
    public Map<ResourceLocation, ItemStack> snapshotExtraSlots(ServerPlayer player) {
        ExtraSlotComponent extra = ExtraSlotComponent.KEY.maybeGet(player).orElse(null);
        if (extra == null || extra.SLOTS == null || extra.SLOTS.isEmpty()) {
            return Map.of();
        }
        Map<ResourceLocation, ItemStack> copy = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, ItemStack> entry : extra.SLOTS.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null && !entry.getValue().isEmpty()) {
                copy.put(entry.getKey(), entry.getValue().copy());
            }
        }
        return copy;
    }

    @Override
    public void restoreExtraSlots(ServerPlayer player, Map<ResourceLocation, ItemStack> slots) {
        ExtraSlotComponent extra = ExtraSlotComponent.KEY.maybeGet(player).orElse(null);
        if (extra == null) {
            return;
        }
        extra.SLOTS.clear();
        if (slots != null) {
            for (Map.Entry<ResourceLocation, ItemStack> entry : slots.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null && !entry.getValue().isEmpty()) {
                    extra.SLOTS.put(entry.getKey(), entry.getValue().copy());
                }
            }
        }
        extra.fullSync();
    }

    @Override
    public void clearLevel(ServerLevel level) {
        ResourceKey<Level> dim = level.dimension();
        pendingRestores.removeIf(p -> dim.equals(p.dimension));
        List<Session> toDiscard = new ArrayList<>();
        for (Map.Entry<UUID, Session> entry : List.copyOf(sessions.entrySet())) {
            if (dim.equals(entry.getValue().dimension)) {
                Session removed = sessions.remove(entry.getKey());
                if (removed != null) {
                    toDiscard.add(removed);
                }
            }
        }
        for (Session s : toDiscard) {
            if (s.options.emitLifecycleEvents()) {
                MatchCheckpointEvents.DISCARDED.invoker().onCheckpointDiscarded(s.windowId, level);
            }
        }
    }

    @Override
    public void clearAll() {
        pendingRestores.clear();
        List<Session> toDiscard = new ArrayList<>(sessions.values());
        sessions.clear();
        for (Session s : toDiscard) {
            if (s.options.emitLifecycleEvents()) {
                MatchCheckpointEvents.DISCARDED.invoker().onCheckpointDiscarded(s.windowId, null);
            }
        }
    }

    private static List<CompoundTag> captureWorldItems(
            ServerLevel level,
            @Nullable AABB playArea,
            @Nullable AABB readyArea,
            @Nullable AABB areaOverride) {
        List<CompoundTag> out = new ArrayList<>();
        for (ItemEntity item : level.getEntities(EntityType.ITEM,
                e -> e != null && !e.isRemoved() && !e.getItem().isEmpty())) {
            if (!isInMatchSpace(item.position(), playArea, readyArea, areaOverride)) {
                continue;
            }
            CompoundTag tag = new CompoundTag();
            item.saveWithoutId(tag);
            sanitizeEntitySnapshotNbt(tag);
            out.add(tag);
        }
        return out;
    }

    private static void restoreWorldItems(
            ServerLevel level,
            @Nullable AABB playArea,
            @Nullable AABB readyArea,
            @Nullable AABB areaOverride,
            List<CompoundTag> savedItems) {
        List<ItemEntity> toDiscard = new ArrayList<>();
        for (ItemEntity current : level.getEntities(EntityType.ITEM, e -> e != null && !e.isRemoved())) {
            if (isInMatchSpace(current.position(), playArea, readyArea, areaOverride)) {
                toDiscard.add(current);
            }
        }
        for (ItemEntity current : toDiscard) {
            current.setItem(ItemStack.EMPTY);
            current.discard();
        }
        for (CompoundTag savedTag : savedItems) {
            ItemEntity restored = EntityType.ITEM.create(level);
            if (restored == null) {
                continue;
            }
            CompoundTag copy = savedTag.copy();
            sanitizeEntitySnapshotNbt(copy);
            restored.load(copy);
            if (!restored.getItem().isEmpty()) {
                level.addFreshEntity(restored);
            }
        }
    }

    private static Map<BlockPos, List<ItemStack>> captureContainers(
            ServerLevel level,
            @Nullable AABB playArea,
            @Nullable AABB readyArea,
            @Nullable AABB areaOverride) {
        Map<BlockPos, List<ItemStack>> out = new LinkedHashMap<>();
        Set<Long> visitedChunks = new HashSet<>();

        AABB scanBox = areaOverride != null ? areaOverride : playArea;
        if (scanBox != null) {
            int minCX = SectionPos.blockToSectionCoord(Mth.floor(scanBox.minX));
            int maxCX = SectionPos.blockToSectionCoord(Mth.floor(scanBox.maxX));
            int minCZ = SectionPos.blockToSectionCoord(Mth.floor(scanBox.minZ));
            int maxCZ = SectionPos.blockToSectionCoord(Mth.floor(scanBox.maxZ));
            for (int cx = minCX; cx <= maxCX; cx++) {
                for (int cz = minCZ; cz <= maxCZ; cz++) {
                    scanChunkContainers(level, cx, cz, visitedChunks, playArea, readyArea, areaOverride, out);
                }
            }
        }
        if (areaOverride == null) {
            for (ServerPlayer player : level.players()) {
                ChunkPos center = new ChunkPos(player.blockPosition());
                for (int dx = -PLAYER_CONTAINER_CHUNK_RADIUS; dx <= PLAYER_CONTAINER_CHUNK_RADIUS; dx++) {
                    for (int dz = -PLAYER_CONTAINER_CHUNK_RADIUS; dz <= PLAYER_CONTAINER_CHUNK_RADIUS; dz++) {
                        scanChunkContainers(level, center.x + dx, center.z + dz,
                                visitedChunks, playArea, readyArea, null, out);
                    }
                }
            }
        }
        return out;
    }

    private static void scanChunkContainers(
            ServerLevel level,
            int cx,
            int cz,
            Set<Long> visitedChunks,
            @Nullable AABB playArea,
            @Nullable AABB readyArea,
            @Nullable AABB areaOverride,
            Map<BlockPos, List<ItemStack>> out) {
        if (!visitedChunks.add(ChunkPos.asLong(cx, cz))) {
            return;
        }
        LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
        if (chunk == null) {
            return;
        }
        for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
            BlockPos pos = entry.getKey();
            if (!isInMatchSpace(Vec3.atCenterOf(pos), playArea, readyArea, areaOverride)) {
                continue;
            }
            if (entry.getValue() instanceof Container container) {
                int size = container.getContainerSize();
                List<ItemStack> items = new ArrayList<>(size);
                for (int i = 0; i < size; i++) {
                    items.add(container.getItem(i).copy());
                }
                out.put(pos.immutable(), items);
            }
        }
    }

    private static void restoreContainers(ServerLevel level, Map<BlockPos, List<ItemStack>> snapshots) {
        for (Map.Entry<BlockPos, List<ItemStack>> entry : snapshots.entrySet()) {
            BlockPos pos = entry.getKey();
            if (!level.isLoaded(pos)) {
                continue;
            }
            BlockEntity be = level.getBlockEntity(pos);
            if (!(be instanceof Container container)) {
                continue;
            }
            List<ItemStack> saved = entry.getValue();
            int size = container.getContainerSize();
            for (int i = 0; i < size; i++) {
                ItemStack stack = i < saved.size() ? saved.get(i).copy() : ItemStack.EMPTY;
                container.setItem(i, stack);
            }
            container.setChanged();
        }
    }

    private static List<CompoundTag> captureBodies(
            ServerLevel level,
            @Nullable AABB playArea,
            @Nullable AABB readyArea,
            @Nullable AABB areaOverride,
            Set<UUID> excludedOwners) {
        BodyAdapter adapter = INSTANCE.bodyAdapter;
        EntityType<? extends Entity> bodyType = adapter != null ? adapter.entityType() : null;
        if (adapter == null || bodyType == null) {
            return List.of();
        }
        List<CompoundTag> out = new ArrayList<>();
        for (Entity body : level.getEntities(bodyType, e -> e != null && !e.isRemoved())) {
            if (!isInMatchSpace(body.position(), playArea, readyArea, areaOverride)) {
                continue;
            }
            UUID owner = adapter.ownerOf(body);
            if (owner != null && excludedOwners.contains(owner)) {
                continue;
            }
            CompoundTag tag = new CompoundTag();
            body.saveWithoutId(tag);
            sanitizeEntitySnapshotNbt(tag);
            out.add(tag);
        }
        return out;
    }

    private static void restoreBodies(
            ServerLevel level,
            @Nullable AABB playArea,
            @Nullable AABB readyArea,
            @Nullable AABB areaOverride,
            List<CompoundTag> savedBodies,
            Set<UUID> excludedOwners) {
        BodyAdapter adapter = INSTANCE.bodyAdapter;
        EntityType<? extends Entity> bodyType = adapter != null ? adapter.entityType() : null;
        if (adapter == null || bodyType == null) {
            return;
        }
        List<Entity> toDiscard = new ArrayList<>();
        for (Entity body : level.getEntities(bodyType, e -> e != null && !e.isRemoved())) {
            if (!isInMatchSpace(body.position(), playArea, readyArea, areaOverride)) {
                continue;
            }
            UUID owner = adapter.ownerOf(body);
            if (owner != null && excludedOwners.contains(owner)) {
                continue;
            }
            toDiscard.add(body);
        }
        for (Entity body : toDiscard) {
            body.discard();
        }
        for (CompoundTag savedTag : savedBodies) {
            Entity restored = bodyType.create(level);
            if (restored == null) {
                continue;
            }
            CompoundTag copy = savedTag.copy();
            sanitizeEntitySnapshotNbt(copy);
            restored.load(copy);
            level.addFreshEntity(restored);
        }
    }

    private static final class Session {
        final UUID windowId;
        final ResourceKey<Level> dimension;
        final CaptureOptions options;
        final List<CompoundTag> itemSnapshots;
        final Map<BlockPos, List<ItemStack>> containerSnapshots;
        final List<CompoundTag> bodySnapshots;
        boolean restoreScheduled;

        Session(UUID windowId,
                ResourceKey<Level> dimension,
                CaptureOptions options,
                List<CompoundTag> itemSnapshots,
                Map<BlockPos, List<ItemStack>> containerSnapshots,
                List<CompoundTag> bodySnapshots) {
            this.windowId = windowId;
            this.dimension = dimension;
            this.options = options;
            this.itemSnapshots = itemSnapshots;
            this.containerSnapshots = containerSnapshots;
            this.bodySnapshots = bodySnapshots;
        }
    }

    private record PendingRestore(
            UUID windowId,
            ResourceKey<Level> dimension,
            RestoreOptions options,
            @Nullable Runnable afterWorldRestore) {}
}
