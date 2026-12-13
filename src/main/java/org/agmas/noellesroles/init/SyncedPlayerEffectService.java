// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.init;

import io.wifi.starrailexpress.content.item.DisguiseEffectSync;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import org.agmas.noellesroles.init.SyncedEffectTracker.Category;
import org.agmas.noellesroles.init.SyncedEffectTracker.CategoryStats;

import java.util.Collection;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Unified server-side synchronization service for all 20 custom player effects previously
 * polled by six separate 10-tick broadcast handlers.
 */
public final class SyncedPlayerEffectService {
    private static final int DISGUISE_SLOT = 14;

    private static final Holder<MobEffect>[] SYNCED_EFFECTS = buildEffects();
    private static final Category[] SLOT_CATEGORIES = buildCategories();
    private static final IdentityHashMap<MobEffect, Integer> EFFECT_TO_SLOT = buildEffectIndex();
    private static final int[] EFFECT_REGISTRY_IDS = new int[SyncedEffectTracker.SLOT_COUNT];
    private static final SyncedEffectTracker TRACKER = new SyncedEffectTracker(SLOT_CATEGORIES, DISGUISE_SLOT);
    // Server-thread-only reusable scratch state; every entity/collection reference is nulled in finally.
    private static final int[] TICK_SCRATCH_AMPS = new int[SyncedEffectTracker.SLOT_COUNT];
    private static final Set<UUID> TICK_ONLINE_IDS = new HashSet<>();
    private static final ReusableTickEmitter TICK_EMITTER = new ReusableTickEmitter();

    private static boolean initialized = false;
    private static boolean registryIdsResolved = false;

    private static final class ReusableTickEmitter implements SyncedEffectTracker.PacketEmitter {
        private ServerPlayer subject;
        private Collection<ServerPlayer> cachedObservers;

        void bind(ServerPlayer subject) {
            this.subject = subject;
            this.cachedObservers = null;
        }

        void release() {
            this.subject = null;
            this.cachedObservers = null;
        }

        private Collection<ServerPlayer> observers() {
            if (this.cachedObservers != null) {
                return this.cachedObservers;
            }
            Collection<ServerPlayer> resolved;
            try {
                resolved = PlayerLookup.tracking(this.subject);
            } catch (IllegalArgumentException ignored) {
                resolved = List.of();
            }
            this.cachedObservers = resolved;
            return resolved;
        }

        @Override
        public int emitUpdate(int slot, int amplifier, int durationTicks, boolean renewal) {
            Collection<ServerPlayer> observers = observers();
            if (observers.isEmpty()) {
                return 0;
            }
            Holder<MobEffect> effect = SYNCED_EFFECTS[slot];
            MobEffectInstance hidden = new MobEffectInstance(
                    effect, durationTicks, amplifier, false, false, false);
            Packet<?> packet = new ClientboundUpdateMobEffectPacket(this.subject.getId(), hidden, false);
            return sendToObservers(observers, this.subject, packet);
        }

        @Override
        public int emitRemove(int slot) {
            Collection<ServerPlayer> observers = observers();
            if (observers.isEmpty()) {
                return 0;
            }
            Packet<?> packet = new ClientboundRemoveMobEffectPacket(this.subject.getId(), SYNCED_EFFECTS[slot]);
            return sendToObservers(observers, this.subject, packet);
        }
    }

    private SyncedPlayerEffectService() {}

    @SuppressWarnings("unchecked")
    private static Holder<MobEffect>[] buildEffects() {
        return new Holder[] {
                ModEffects.HEAVY_METAL_VOICE,
                ModEffects.VOICE_ECHO,
                ModEffects.VOICE_BEEP,
                ModEffects.VOICE_ROBOT,
                ModEffects.VOICE_HELMET,
                ModEffects.VOICE_UNDERWATER,
                ModEffects.VOICE_REVERB,
                ModEffects.VOICE_SYNTH,
                ModEffects.VOICE_DISTORTION,
                ModEffects.VOICE_CHORUS,
                ModEffects.VOICE_TREMOLO,
                ModEffects.VOICE_STUTTER,
                ModEffects.VOICE_REVERSE,
                ModEffects.VOICE_HELIUM,
                ModEffects.DISGUISE,
                ModEffects.FOOTSTEP_VANISH,
                ModEffects.NOSTALGIST_BACKWORLD,
                ModEffects.BACKWORLD_OUTLINE,
                ModEffects.WRAITH_DIMENSION,
                ModEffects.WRAITH_MANIFEST
        };
    }

    private static Category[] buildCategories() {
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

    private static IdentityHashMap<MobEffect, Integer> buildEffectIndex() {
        IdentityHashMap<MobEffect, Integer> map = new IdentityHashMap<>(SYNCED_EFFECTS.length * 2);
        for (int i = 0; i < SYNCED_EFFECTS.length; i++) {
            Holder<MobEffect> holder = SYNCED_EFFECTS[i];
            if (holder != null && holder.isBound()) {
                map.put(holder.value(), i);
            }
        }
        return map;
    }

    private static void ensureRegistryIdsResolved() {
        if (registryIdsResolved) {
            return;
        }
        for (int i = 0; i < SYNCED_EFFECTS.length; i++) {
            Holder<MobEffect> holder = SYNCED_EFFECTS[i];
            if (holder != null && holder.isBound()) {
                MobEffect effect = holder.value();
                EFFECT_TO_SLOT.putIfAbsent(effect, i);
                EFFECT_REGISTRY_IDS[i] = Math.max(0, BuiltInRegistries.MOB_EFFECT.getId(effect));
            }
        }
        registryIdsResolved = true;
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        ServerTickEvents.END_SERVER_TICK.register(SyncedPlayerEffectService::onServerTick);
        EntityTrackingEvents.START_TRACKING.register((trackedEntity, observer) -> {
            if (trackedEntity instanceof ServerPlayer subject && observer != null && observer != subject) {
                onStartTracking(subject, observer);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayer player = handler.getPlayer();
            if (player != null) {
                UUID uuid = player.getUUID();
                TRACKER.removePlayer(uuid);
                DisguiseEffectSync.HAD_DISGUISE.remove(uuid);
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            TRACKER.clear();
            TRACKER.resetStats();
            TICK_ONLINE_IDS.clear();
            TICK_EMITTER.release();
            DisguiseEffectSync.HAD_DISGUISE.clear();
        });
    }

    public static Map<Category, CategoryStats> getStatsSnapshot() {
        return TRACKER.snapshotStats();
    }

    public static void resetStats() {
        TRACKER.resetStats();
    }

    private static void onServerTick(MinecraftServer server) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) {
            if (!TRACKER.isEmpty()) {
                TRACKER.clear();
            }
            if (!DisguiseEffectSync.HAD_DISGUISE.isEmpty()) {
                DisguiseEffectSync.HAD_DISGUISE.clear();
            }
            return;
        }

        ensureRegistryIdsResolved();
        long tick = server.getTickCount();

        if ((tick & 63L) == 0L && !TRACKER.isEmpty()) {
            TICK_ONLINE_IDS.clear();
            try {
                for (int i = 0, n = players.size(); i < n; i++) {
                    TICK_ONLINE_IDS.add(players.get(i).getUUID());
                }
                TRACKER.pruneMissingPlayers(TICK_ONLINE_IDS);
                DisguiseEffectSync.HAD_DISGUISE.keySet().retainAll(TICK_ONLINE_IDS);
            } finally {
                TICK_ONLINE_IDS.clear();
            }
        }

        for (int i = 0, n = players.size(); i < n; i++) {
            ServerPlayer subject = players.get(i);
            UUID uuid = subject.getUUID();
            Map<Holder<MobEffect>, MobEffectInstance> activeMap = subject.getActiveEffectsMap();
            if (activeMap.isEmpty() && !TRACKER.hasState(uuid)) {
                continue;
            }

            int currentMask = scanActiveEffects(activeMap, TICK_SCRATCH_AMPS);
            if (currentMask == 0 && !TRACKER.hasState(uuid)) {
                continue;
            }

            boolean disguiseActive;
            TICK_EMITTER.bind(subject);
            try {
                disguiseActive = TRACKER.reconcilePlayer(
                        uuid,
                        subject.getId(),
                        tick,
                        currentMask,
                        TICK_SCRATCH_AMPS,
                        EFFECT_REGISTRY_IDS,
                        TICK_EMITTER);
            } finally {
                TICK_EMITTER.release();
            }

            if (disguiseActive) {
                DisguiseEffectSync.HAD_DISGUISE.put(uuid, Boolean.TRUE);
            } else {
                DisguiseEffectSync.HAD_DISGUISE.remove(uuid);
            }
        }
    }

    private static void onStartTracking(ServerPlayer subject, ServerPlayer observer) {
        if (observer.connection == null) {
            return;
        }
        Map<Holder<MobEffect>, MobEffectInstance> activeMap = subject.getActiveEffectsMap();
        if (activeMap.isEmpty()) {
            return;
        }
        ensureRegistryIdsResolved();
        int liveMask = scanActiveEffects(activeMap, TICK_SCRATCH_AMPS);
        if (liveMask == 0) {
            return;
        }
        TRACKER.emitTrackingResync(
                subject.getId(),
                liveMask,
                TICK_SCRATCH_AMPS,
                EFFECT_REGISTRY_IDS,
                (slot, amplifier, durationTicks) -> {
                    MobEffectInstance hidden = new MobEffectInstance(
                            SYNCED_EFFECTS[slot], durationTicks, amplifier, false, false, false);
                    observer.connection.send(new ClientboundUpdateMobEffectPacket(subject.getId(), hidden, false));
                    return true;
                });
    }

    private static int scanActiveEffects(Map<Holder<MobEffect>, MobEffectInstance> activeMap, int[] ampsOut) {
        if (activeMap.isEmpty()) {
            return 0;
        }
        int mask = 0;
        for (Map.Entry<Holder<MobEffect>, MobEffectInstance> entry : activeMap.entrySet()) {
            Holder<MobEffect> holder = entry.getKey();
            MobEffectInstance instance = entry.getValue();
            if (holder == null || instance == null || !holder.isBound()) {
                continue;
            }
            Integer slot = EFFECT_TO_SLOT.get(holder.value());
            if (slot != null) {
                int idx = slot;
                mask |= (1 << idx);
                ampsOut[idx] = instance.getAmplifier();
            }
        }
        return mask;
    }

    private static int sendToObservers(Collection<ServerPlayer> observers, ServerPlayer subject, Packet<?> packet) {
        int sent = 0;
        for (ServerPlayer receiver : observers) {
            if (receiver == subject || receiver.connection == null) {
                continue;
            }
            receiver.connection.send(packet);
            sent++;
        }
        return sent;
    }
}
