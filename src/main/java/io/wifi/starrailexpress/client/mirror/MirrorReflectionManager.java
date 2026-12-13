// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.mirror;

import com.mojang.authlib.GameProfile;
import io.wifi.starrailexpress.content.block.MirrorBlock;
import io.wifi.starrailexpress.content.block_entity.MirrorBlockEntity;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class MirrorReflectionManager {
    public record PerfStats(
            long totalEntityChecks,
            long totalBlockChecks,
            long totalBlockWrites,
            long totalTopologyRebuilds,
            long totalFullSyncs,
            long totalIncrementalSyncs,
            int activeMirrors,
            int activeCopies,
            int indexedMirrors,
            int trackedReflectableEntities
    ) {}

    private static final int FALLBACK_SURFACE_CHECK_INTERVAL = 20;
    private static final double ACTIVATION_DISTANCE = 32.0D;
    private static final double VIEWER_MOVE_RECHECK_SQ = 0.25D;
    private static final int FIRST_COPY_ID = -2_000_000;

    private static final Map<BlockPos, MirrorReflection> ACTIVE = new HashMap<>();
    private static final Map<BlockPos, MirrorReflection.Surface> ACTIVE_SURFACES = new HashMap<>();
    private static final IntSet COPY_IDS = new IntOpenHashSet();
    private static final MirrorBlockIndex MIRROR_INDEX = new MirrorBlockIndex();
    private static final Int2ObjectOpenHashMap<Entity> REFLECTABLE_ENTITIES = new Int2ObjectOpenHashMap<>();
    private static final List<Entity> TICK_CANDIDATES = new ArrayList<>();

    private static @Nullable ClientLevel boundLevel;
    private static boolean initialSeedDone;
    private static int nextCopyId = FIRST_COPY_ID;
    private static int applyingMirrorBlocksDepth;

    private static long cachedGroupsTopologyVersion = Long.MIN_VALUE;
    private static List<MirrorBlockIndex.SurfaceGroup> cachedGroups = List.of();
    private static long lastEvaluatedTopologyVersion = Long.MIN_VALUE;
    private static int lastViewerId = Integer.MIN_VALUE;
    private static @Nullable Vec3 lastViewerEye;
    private static int fallbackSurfaceCheckCountdown;

    private static long totalEntityChecks;
    private static long totalBlockChecks;
    private static long totalBlockWrites;
    private static long totalTopologyRebuilds;
    private static long totalFullSyncs;
    private static long totalIncrementalSyncs;

    private MirrorReflectionManager() {
    }

    public static void init() {
        ClientTickEvents.END_WORLD_TICK.register(MirrorReflectionManager::tick);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null && boundLevel != null) {
                forget();
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            if (client.isSameThread()) {
                forget();
            } else {
                client.execute(MirrorReflectionManager::forget);
            }
        });
        ClientChunkEvents.CHUNK_LOAD.register(MirrorReflectionManager::onChunkLoad);
        ClientChunkEvents.CHUNK_UNLOAD.register(MirrorReflectionManager::onChunkUnload);
        ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register(MirrorReflectionManager::onBlockEntityLoad);
        ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register(MirrorReflectionManager::onBlockEntityUnload);
        ClientEntityEvents.ENTITY_LOAD.register(MirrorReflectionManager::onEntityLoad);
        ClientEntityEvents.ENTITY_UNLOAD.register(MirrorReflectionManager::onEntityUnload);
        MirrorBlockEntity.setClientUpdateHook((level, pos) -> {
            if (level instanceof ClientLevel clientLevel && clientLevel == boundLevel) {
                MIRROR_INDEX.markMetadataChanged(pos);
            }
        });
    }

    public static PerfStats getPerfStats() {
        int copies = 0;
        for (MirrorReflection reflection : ACTIVE.values()) {
            copies += reflection.copyCount();
        }
        return new PerfStats(
                totalEntityChecks,
                totalBlockChecks,
                totalBlockWrites,
                totalTopologyRebuilds,
                totalFullSyncs,
                totalIncrementalSyncs,
                ACTIVE.size(),
                copies,
                MIRROR_INDEX.size(),
                REFLECTABLE_ENTITIES.size()
        );
    }

    public static void resetPerfStats() {
        totalEntityChecks = 0L;
        totalBlockChecks = 0L;
        totalBlockWrites = 0L;
        totalTopologyRebuilds = 0L;
        totalFullSyncs = 0L;
        totalIncrementalSyncs = 0L;
    }

    public static void onClientBlockChanged(ClientLevel level, BlockPos pos, BlockState oldState, BlockState newState) {
        if (applyingMirrorBlocksDepth > 0 || boundLevel != level) {
            return;
        }
        boolean wasMirror = oldState.getBlock() instanceof MirrorBlock;
        boolean isMirror = newState.getBlock() instanceof MirrorBlock;
        if (wasMirror || isMirror || MIRROR_INDEX.contains(pos)) {
            if (isMirror) {
                if (!MIRROR_INDEX.addMirror(pos)) {
                    MIRROR_INDEX.markMetadataChanged(pos);
                }
            } else {
                MIRROR_INDEX.removeMirror(pos);
            }
        }
        if (ACTIVE.isEmpty()) {
            return;
        }
        for (MirrorReflection reflection : ACTIVE.values()) {
            reflection.onClientBlockChanged(pos, oldState, newState);
        }
    }

    static void beginApplyingMirrorBlocks() {
        applyingMirrorBlocksDepth++;
    }

    static void endApplyingMirrorBlocks() {
        if (applyingMirrorBlocksDepth > 0) {
            applyingMirrorBlocksDepth--;
        }
    }

    static void recordEntityChecks(int count) {
        totalEntityChecks += count;
    }

    static void recordBlockSyncStats(int checks, int writes) {
        totalBlockChecks += checks;
        totalBlockWrites += writes;
    }

    static void recordFullSync() {
        totalFullSyncs++;
    }

    static void recordIncrementalSync() {
        totalIncrementalSyncs++;
    }

    private static void onChunkLoad(ClientLevel level, LevelChunk chunk) {
        ensureBoundLevel(level);
        List<BlockPos> found = null;
        for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
            if (entry.getValue() instanceof MirrorBlockEntity) {
                if (found == null) {
                    found = new ArrayList<>();
                }
                found.add(entry.getKey());
            }
        }
        ChunkPos pos = chunk.getPos();
        MIRROR_INDEX.replaceChunk(pos.x, pos.z, found == null ? List.of() : found);
        notifyActiveChunkChange(pos.x, pos.z);
    }

    private static void onChunkUnload(ClientLevel level, LevelChunk chunk) {
        if (boundLevel != level) {
            return;
        }
        ChunkPos pos = chunk.getPos();
        MIRROR_INDEX.removeChunk(pos.x, pos.z);
        notifyActiveChunkChange(pos.x, pos.z);
    }

    private static void notifyActiveChunkChange(int chunkX, int chunkZ) {
        if (ACTIVE.isEmpty()) {
            return;
        }
        for (MirrorReflection reflection : ACTIVE.values()) {
            reflection.onChunkChanged(chunkX, chunkZ);
        }
    }

    private static void onBlockEntityLoad(BlockEntity blockEntity, ClientLevel level) {
        if (!(blockEntity instanceof MirrorBlockEntity)) {
            return;
        }
        ensureBoundLevel(level);
        if (!MIRROR_INDEX.addMirror(blockEntity.getBlockPos())) {
            MIRROR_INDEX.markMetadataChanged(blockEntity.getBlockPos());
        }
    }

    private static void onBlockEntityUnload(BlockEntity blockEntity, ClientLevel level) {
        if (!(blockEntity instanceof MirrorBlockEntity) || boundLevel != level) {
            return;
        }
        MIRROR_INDEX.removeMirror(blockEntity.getBlockPos());
    }

    private static void onEntityLoad(Entity entity, ClientLevel level) {
        ensureBoundLevel(level);
        if (canReflect(entity)) {
            REFLECTABLE_ENTITIES.put(entity.getId(), entity);
        }
    }

    private static void onEntityUnload(Entity entity, ClientLevel level) {
        if (boundLevel != level) {
            return;
        }
        REFLECTABLE_ENTITIES.remove(entity.getId());
    }

    private static void ensureBoundLevel(ClientLevel level) {
        if (boundLevel != level) {
            forget();
            boundLevel = level;
            initialSeedDone = false;
        }
    }

    private static void tick(ClientLevel level) {
        ensureBoundLevel(level);
        Minecraft mc = Minecraft.getInstance();
        Entity viewer = mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player;
        if (viewer == null) {
            return;
        }
        if (!initialSeedDone) {
            seedLoadedWorldOnce(level, viewer);
            initialSeedDone = true;
        }
        if (MIRROR_INDEX.isEmpty() && ACTIVE.isEmpty()) {
            return;
        }

        Vec3 eye = viewer.getEyePosition();
        long currentTopologyVersion = MIRROR_INDEX.topologyVersion();
        boolean needsSurfaceReconcile = currentTopologyVersion != lastEvaluatedTopologyVersion
                || viewer.getId() != lastViewerId
                || lastViewerEye == null
                || eye.distanceToSqr(lastViewerEye) >= VIEWER_MOVE_RECHECK_SQ
                || --fallbackSurfaceCheckCountdown <= 0;

        if (needsSurfaceReconcile) {
            fallbackSurfaceCheckCountdown = FALLBACK_SURFACE_CHECK_INTERVAL;
            lastEvaluatedTopologyVersion = currentTopologyVersion;
            lastViewerId = viewer.getId();
            lastViewerEye = eye;
            reconcileActiveSurfaces(level, eye, currentTopologyVersion);
        }

        if (ACTIVE.isEmpty()) {
            return;
        }

        double unionMinX = Double.POSITIVE_INFINITY;
        double unionMinY = Double.POSITIVE_INFINITY;
        double unionMinZ = Double.POSITIVE_INFINITY;
        double unionMaxX = Double.NEGATIVE_INFINITY;
        double unionMaxY = Double.NEGATIVE_INFINITY;
        double unionMaxZ = Double.NEGATIVE_INFINITY;
        for (MirrorReflection reflection : ACTIVE.values()) {
            AABB box = reflection.sourceBox();
            if (box.minX < unionMinX) unionMinX = box.minX;
            if (box.minY < unionMinY) unionMinY = box.minY;
            if (box.minZ < unionMinZ) unionMinZ = box.minZ;
            if (box.maxX > unionMaxX) unionMaxX = box.maxX;
            if (box.maxY > unionMaxY) unionMaxY = box.maxY;
            if (box.maxZ > unionMaxZ) unionMaxZ = box.maxZ;
        }

        TICK_CANDIDATES.clear();
        if (!REFLECTABLE_ENTITIES.isEmpty()) {
            Iterator<Int2ObjectMap.Entry<Entity>> it = REFLECTABLE_ENTITIES.int2ObjectEntrySet().fastIterator();
            while (it.hasNext()) {
                Entity entity = it.next().getValue();
                if (entity == null || entity.isRemoved() || entity.level() != level || !canReflect(entity)) {
                    it.remove();
                    continue;
                }
                totalEntityChecks++;
                AABB eb = entity.getBoundingBox();
                if (eb.maxX > unionMinX && eb.minX < unionMaxX
                        && eb.maxY > unionMinY && eb.minY < unionMaxY
                        && eb.maxZ > unionMinZ && eb.minZ < unionMaxZ) {
                    TICK_CANDIDATES.add(entity);
                }
            }
        }

        try {
            for (MirrorReflection reflection : ACTIVE.values()) {
                reflection.tick(TICK_CANDIDATES);
            }
        } finally {
            TICK_CANDIDATES.clear();
        }
    }

    private static void seedLoadedWorldOnce(ClientLevel level, Entity viewer) {
        Minecraft mc = Minecraft.getInstance();
        int activationRadius = Mth.ceil(ACTIVATION_DISTANCE / 16.0D) + 1;
        int viewRadius = mc != null && mc.options != null ? mc.options.getEffectiveRenderDistance() : activationRadius;
        int chunkRadius = Math.min(16, Math.max(activationRadius, viewRadius));
        ChunkPos center = viewer.chunkPosition();
        for (int cx = center.x - chunkRadius; cx <= center.x + chunkRadius; cx++) {
            for (int cz = center.z - chunkRadius; cz <= center.z + chunkRadius; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) {
                    continue;
                }
                for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
                    if (entry.getValue() instanceof MirrorBlockEntity) {
                        MIRROR_INDEX.addMirror(entry.getKey());
                    }
                }
            }
        }
        for (Entity entity : level.entitiesForRendering()) {
            if (canReflect(entity)) {
                REFLECTABLE_ENTITIES.put(entity.getId(), entity);
            }
        }
    }

    public static void resetSession() {
        forget();
    }

    private static void forget() {
        for (MirrorReflection r : ACTIVE.values()) {
            try {
                r.close();
            } catch (Throwable ignored) {
            }
        }
        ACTIVE.clear();
        ACTIVE_SURFACES.clear();
        COPY_IDS.clear();
        MIRROR_INDEX.clear();
        REFLECTABLE_ENTITIES.clear();
        TICK_CANDIDATES.clear();
        cachedGroups = List.of();
        cachedGroupsTopologyVersion = Long.MIN_VALUE;
        lastEvaluatedTopologyVersion = Long.MIN_VALUE;
        lastViewerId = Integer.MIN_VALUE;
        lastViewerEye = null;
        fallbackSurfaceCheckCountdown = 0;
        initialSeedDone = false;
        applyingMirrorBlocksDepth = 0;
        nextCopyId = FIRST_COPY_ID;
        boundLevel = null;
    }

    private static void reconcileActiveSurfaces(ClientLevel level, Vec3 eye, long currentTopologyVersion) {
        if (currentTopologyVersion != cachedGroupsTopologyVersion) {
            cachedGroups = MirrorBlockIndex.buildGroups(MIRROR_INDEX.positions(), pos -> resolveMirrorNode(level, pos));
            cachedGroupsTopologyVersion = currentTopologyVersion;
            totalTopologyRebuilds++;
        }
        Map<BlockPos, MirrorReflection.Surface> found = MirrorBlockIndex.selectActiveSurfaces(
                cachedGroups, eye, ACTIVATION_DISTANCE);

        Iterator<Map.Entry<BlockPos, MirrorReflection>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, MirrorReflection> entry = it.next();
            BlockPos anchor = entry.getKey();
            MirrorReflection.Surface surface = found.get(anchor);
            if (surface == null || !surface.equals(ACTIVE_SURFACES.get(anchor))) {
                entry.getValue().close();
                ACTIVE_SURFACES.remove(anchor);
                it.remove();
            }
        }
        for (Map.Entry<BlockPos, MirrorReflection.Surface> entry : found.entrySet()) {
            BlockPos anchor = entry.getKey();
            if (!ACTIVE.containsKey(anchor)) {
                int staggerOffset = MirrorBlockIndex.staggerOffsetFor(anchor, MirrorReflection.VERIFY_INTERVAL);
                ACTIVE.put(anchor, new MirrorReflection(level, entry.getValue(), staggerOffset));
                ACTIVE_SURFACES.put(anchor, entry.getValue());
            }
        }
    }

    private static @Nullable MirrorBlockIndex.MirrorNode resolveMirrorNode(ClientLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) {
            return null;
        }
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof MirrorBlock)) {
            return null;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof MirrorBlockEntity mirror)) {
            return null;
        }
        Direction facing = state.getValue(HorizontalDirectionalBlock.FACING);
        return new MirrorBlockIndex.MirrorNode(facing, mirror.getDepth(), mirror.getLateralMargin());
    }

    static boolean canReflect(Entity entity) {
        if (entity == null || COPY_IDS.contains(entity.getId())) {
            return false;
        }
        return entity instanceof LivingEntity || entity instanceof ItemEntity;
    }

    static @Nullable Entity createCopy(ClientLevel level, Entity source) {
        Entity copy;
        if (source instanceof Player player) {
            GameProfile profile = new GameProfile(UUID.randomUUID(), player.getGameProfile().getName());
            copy = new MirrorPlayerCopy(level, profile, player.getUUID());
        } else {
            copy = source.getType().create(level);
            if (copy == null) {
                return null;
            }
            try {
                CompoundTag tag = new CompoundTag();
                source.saveWithoutId(tag);
                copy.load(tag);
            } catch (Throwable ignored) {
            }
            copy.setUUID(UUID.randomUUID());
            copy.noPhysics = true;
            copy.setNoGravity(true);
            copy.setSilent(true);
        }
        copy.setId(nextCopyId--);
        COPY_IDS.add(copy.getId());
        return copy;
    }

    static void discardCopy(ClientLevel level, Entity copy) {
        COPY_IDS.remove(copy.getId());
        level.removeEntity(copy.getId(), Entity.RemovalReason.DISCARDED);
    }
}
