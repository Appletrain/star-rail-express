// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.game.GameUtils.SPAliveResult;
import io.wifi.starrailexpress.rules.CollisionRules;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.jetbrains.annotations.Nullable;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.ref.WeakReference;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;

/**
 * Zero-allocation per-tick + epoch-coherent collision, pushableBy, role, and modifier cache.
 * Automatically invalidates within the same tick whenever roles, modifiers, game status,
 * active skill states, scoreboard teams, or rule lists mutate.
 */
public final class CollisionRuntimeCache {
    private static final AtomicInteger EPOCH = new AtomicInteger(1);

    private static final SPAliveResult[] SP_ALIVE_VALUES = SPAliveResult.values();

    public static final Predicate<Entity> CANDIDATE_PUSH_FILTER = CollisionRuntimeCache::canCandidateBePushed;

    @Nullable
    private static final Class<?> LITHIUM_PUSHABLE_PREDICATE_CLASS;
    @Nullable
    private static final MethodHandle LITHIUM_PREDICATE_AND_HANDLE;

    private static volatile WeakReference<Level> cachedClientLevelRef = new WeakReference<>(null);
    private static volatile WeakReference<Player> cachedClientLocalPlayerRef = new WeakReference<>(null);

    static {
        Class<?> predClass = null;
        MethodHandle andHandle = null;
        try {
            predClass = Class.forName("net.caffeinemc.mods.lithium.common.entity.pushable.EntityPushablePredicate");
            andHandle = MethodHandles.publicLookup().findStatic(
                    predClass,
                    "and",
                    MethodType.methodType(Predicate.class, Predicate.class, Predicate.class));
        } catch (Throwable ignored) {
            // Lithium is optional; fallback FastAndPredicate is used when absent.
        }
        LITHIUM_PUSHABLE_PREDICATE_CLASS = predClass;
        LITHIUM_PREDICATE_AND_HANDLE = andHandle;
    }

    private CollisionRuntimeCache() {
    }

    public static int currentEpoch() {
        return EPOCH.get();
    }

    public static void bumpEpoch() {
        EPOCH.incrementAndGet();
    }

    public static void invalidateEntity(@Nullable Entity entity) {
        if (entity instanceof SRECollisionCacheHolder holder) {
            holder.sre$invalidateCollisionCache();
            holder.sre$setRoleCacheKey(Long.MIN_VALUE);
            holder.sre$setSpAliveCacheKey(Long.MIN_VALUE);
        }
        EPOCH.incrementAndGet();
    }

    public static long computeEntityCacheKey(Entity entity) {
        Level level = entity.level();
        long gameTime = level != null ? level.getGameTime() : 0L;
        int epoch = EPOCH.get();
        long flags = 0L;
        if (entity.isInvisible()) {
            flags |= 1L;
        }
        if (entity.isSpectator()) {
            flags |= 2L;
        }
        if (entity instanceof Player player && player.isCreative()) {
            flags |= 4L;
        }
        long levelSalt = level != null ? ((long) System.identityHashCode(level) << 44) : 0L;
        long key = (gameTime << 24) ^ ((long) (epoch & 0x00FF_FFFF) << 3) ^ levelSalt ^ flags;
        return key == Long.MIN_VALUE ? (Long.MIN_VALUE + 1L) : key;
    }

    public static long computeTeamCacheKey(@Nullable Level level) {
        if (level == null) {
            return Long.MIN_VALUE + 2L;
        }
        long key = (level.getGameTime() << 24)
                ^ (long) (EPOCH.get() & 0x00FF_FFFF)
                ^ ((long) System.identityHashCode(level) << 44);
        return key == Long.MIN_VALUE ? (Long.MIN_VALUE + 1L) : key;
    }

    @Nullable
    public static SREGameWorldComponent getGameWorld(Entity entity) {
        Level level = entity.level();
        if (level == null) {
            return null;
        }
        if (entity instanceof SRECollisionCacheHolder holder) {
            if (holder.sre$getCachedComponentLevel() == level) {
                SREGameWorldComponent cached = holder.sre$getCachedGameWorld();
                if (cached != null) {
                    return cached;
                }
            }
            SREGameWorldComponent resolved = SREGameWorldComponent.KEY.get(level);
            holder.sre$setCachedComponentLevel(level);
            holder.sre$setCachedGameWorld(resolved);
            holder.sre$setCachedWorldModifier(null);
            return resolved;
        }
        return SREGameWorldComponent.KEY.get(level);
    }

    @Nullable
    public static WorldModifierComponent getWorldModifiers(Entity entity) {
        Level level = entity.level();
        if (level == null) {
            return null;
        }
        if (entity instanceof SRECollisionCacheHolder holder) {
            if (holder.sre$getCachedComponentLevel() == level) {
                WorldModifierComponent cached = holder.sre$getCachedWorldModifier();
                if (cached != null) {
                    return cached;
                }
            } else {
                holder.sre$setCachedComponentLevel(level);
                holder.sre$setCachedGameWorld(null);
            }
            WorldModifierComponent resolved = WorldModifierComponent.KEY.get(level);
            holder.sre$setCachedWorldModifier(resolved);
            return resolved;
        }
        return WorldModifierComponent.KEY.get(level);
    }

    public static boolean isGameRunning(@Nullable Player player) {
        if (player == null) {
            return false;
        }
        SREGameWorldComponent gwc = getGameWorld(player);
        return gwc != null && gwc.isRunning();
    }

    @Nullable
    public static SRERole getPlayerRole(@Nullable Player player) {
        if (player == null) {
            return null;
        }
        Level level = player.level();
        if (level == null) {
            return null;
        }
        if (player instanceof SRECollisionCacheHolder holder) {
            long key = computeTeamCacheKey(level);
            if (holder.sre$getRoleCacheKey() == key) {
                return holder.sre$getCachedRole();
            }
            SREGameWorldComponent gwc = getGameWorld(player);
            SRERole role = gwc != null ? gwc.getRoleUncached(player) : SRERoleWorldComponent.KEY.get(level).getRole(player.getUUID());
            holder.sre$setCachedRole(role);
            holder.sre$setRoleCacheKey(key);
            return role;
        }
        SREGameWorldComponent gwc = SREGameWorldComponent.KEY.get(level);
        return gwc != null ? gwc.getRoleUncached(player) : null;
    }

    public static boolean isRole(@Nullable Player player, @Nullable SRERole expectedRole) {
        if (player == null) {
            return expectedRole == null;
        }
        return getPlayerRole(player) == expectedRole;
    }

    public static SPAliveResult getSplitPersonalityAlive(@Nullable Player player, @Nullable WorldModifierComponent wmc) {
        if (player == null) {
            return SPAliveResult.DEAD;
        }
        if (wmc == null) {
            wmc = getWorldModifiers(player);
            if (wmc == null) {
                return SPAliveResult.NOT;
            }
        }
        if (player instanceof SRECollisionCacheHolder holder && player.level() != null) {
            long key = computeEntityCacheKey(player);
            if (holder.sre$getSpAliveCacheKey() == key) {
                byte ord = holder.sre$getSpAliveOrdinal();
                if (ord >= 0 && ord < SP_ALIVE_VALUES.length) {
                    return SP_ALIVE_VALUES[ord];
                }
            }
            SPAliveResult computed = computeSplitPersonalityAliveUncached(player, wmc);
            holder.sre$setSpAliveOrdinal((byte) computed.ordinal());
            holder.sre$setSpAliveCacheKey(key);
            return computed;
        }
        return computeSplitPersonalityAliveUncached(player, wmc);
    }

    private static SPAliveResult computeSplitPersonalityAliveUncached(Player player, WorldModifierComponent wmc) {
        if (wmc.isModifier(player.getUUID(), SEModifiers.SPLIT_PERSONALITY)) {
            if (player.isSpectator()) {
                return !SplitPersonalityComponent.KEY.get(player).isDeath() ? SPAliveResult.ALIVE : SPAliveResult.DEAD;
            } else if (player.isCreative()) {
                return SPAliveResult.DEAD;
            } else {
                return SPAliveResult.ALIVE;
            }
        }
        return SPAliveResult.NOT;
    }

    private static int getOrPopulateCollisionFlags(Entity entity, SRECollisionCacheHolder holder) {
        long key = computeEntityCacheKey(entity);
        if (holder.sre$getCollisionCacheKey() == key) {
            return holder.sre$getCollisionCacheFlags();
        }
        int flags = 0;
        if (CollisionRules.evaluateCacheableCantPushableBy(entity)) {
            flags |= SRECollisionCacheHolder.FLAG_CANT_PUSHABLE_BY;
        }
        if (CollisionRules.evaluateCacheableCanCollideEntity(entity)) {
            flags |= SRECollisionCacheHolder.FLAG_CAN_COLLIDE_ENTITY;
        }
        if (entity instanceof Player player && CollisionRules.evaluateCacheableCantCollide(player)) {
            flags |= SRECollisionCacheHolder.FLAG_CANT_COLLIDE_PLAYER;
        }
        if (CollisionRules.evaluateCacheableNotPushable(entity)) {
            flags |= SRECollisionCacheHolder.FLAG_NOT_PUSHABLE;
        }
        if (CollisionRules.evaluateCacheableNoPush(entity)) {
            flags |= SRECollisionCacheHolder.FLAG_NO_PUSH;
        }
        holder.sre$setCollisionCacheFlags(flags);
        holder.sre$setCollisionCacheKey(key);
        return flags;
    }

    public static boolean isCantPushableBy(@Nullable Entity entity) {
        if (entity == null || !CollisionRules.hasCantPushableByRules()) {
            return false;
        }
        if (entity instanceof SRECollisionCacheHolder holder && entity.level() != null) {
            int flags = getOrPopulateCollisionFlags(entity, holder);
            if ((flags & SRECollisionCacheHolder.FLAG_CANT_PUSHABLE_BY) != 0) {
                return true;
            }
            return CollisionRules.evaluateCustomCantPushableBy(entity);
        }
        return CollisionRules.evaluateAllCantPushableByUncached(entity);
    }

    public static boolean canCandidateBePushed(@Nullable Entity candidate) {
        return !isCantPushableBy(candidate);
    }

    public static boolean isNotPushable(@Nullable Entity entity) {
        if (entity == null || !CollisionRules.hasNotPushableRules()) {
            return false;
        }
        if (entity instanceof SRECollisionCacheHolder holder && entity.level() != null) {
            int flags = getOrPopulateCollisionFlags(entity, holder);
            if ((flags & SRECollisionCacheHolder.FLAG_NOT_PUSHABLE) != 0) {
                return true;
            }
            return CollisionRules.evaluateCustomNotPushable(entity);
        }
        return CollisionRules.evaluateAllNotPushableUncached(entity);
    }

    public static boolean isNoPush(@Nullable Entity entity) {
        if (entity == null || !CollisionRules.hasNoPushRules()) {
            return false;
        }
        if (entity instanceof SRECollisionCacheHolder holder && entity.level() != null) {
            int flags = getOrPopulateCollisionFlags(entity, holder);
            if ((flags & SRECollisionCacheHolder.FLAG_NO_PUSH) != 0) {
                return true;
            }
            return CollisionRules.evaluateCustomNoPush(entity);
        }
        return CollisionRules.evaluateAllNoPushUncached(entity);
    }

    public static boolean blocksPush(@Nullable Entity self, @Nullable Entity other) {
        if (!CollisionRules.hasNoPushRules()) {
            return false;
        }
        return isNoPush(self) || isNoPush(other);
    }

    public static boolean isCanCollideEntity(@Nullable Entity entity) {
        if (entity == null || !CollisionRules.hasCanCollideEntityRules()) {
            return false;
        }
        if (entity instanceof SRECollisionCacheHolder holder && entity.level() != null) {
            int flags = getOrPopulateCollisionFlags(entity, holder);
            if ((flags & SRECollisionCacheHolder.FLAG_CAN_COLLIDE_ENTITY) != 0) {
                return true;
            }
            return CollisionRules.evaluateCustomCanCollideEntity(entity);
        }
        return CollisionRules.evaluateAllCanCollideEntityUncached(entity);
    }

    public static boolean matchesAnyCanCollideEntity(@Nullable Entity self, @Nullable Entity other) {
        if (!CollisionRules.hasCanCollideEntityRules()) {
            return false;
        }
        return isCanCollideEntity(self) || isCanCollideEntity(other);
    }

    public static boolean isCantCollidePlayer(@Nullable Player player) {
        if (player == null || !CollisionRules.hasCantCollideRules()) {
            return false;
        }
        if (player instanceof SRECollisionCacheHolder holder && player.level() != null) {
            int flags = getOrPopulateCollisionFlags(player, holder);
            if ((flags & SRECollisionCacheHolder.FLAG_CANT_COLLIDE_PLAYER) != 0) {
                return true;
            }
            return CollisionRules.evaluateCustomCantCollide(player);
        }
        return CollisionRules.evaluateAllCantCollideUncached(player);
    }

    public static boolean canPlayersCollide(Player self, Player other) {
        if (!CollisionRules.hasCantCollideRules()) {
            return true;
        }
        return !isCantCollidePlayer(self) && !isCantCollidePlayer(other);
    }

    @SuppressWarnings("unchecked")
    public static Predicate<Entity> combinePushablePredicate(Predicate<Entity> original, Predicate<Entity> additional) {
        if (LITHIUM_PREDICATE_AND_HANDLE != null
                && LITHIUM_PUSHABLE_PREDICATE_CLASS != null
                && LITHIUM_PUSHABLE_PREDICATE_CLASS.isInstance(original)) {
            try {
                return (Predicate<Entity>) LITHIUM_PREDICATE_AND_HANDLE.invokeExact(original, additional);
            } catch (Throwable ignored) {
                // Fall back to FastAndPredicate if signature ever changes across Lithium versions.
            }
        }
        return new FastAndPredicate(original, additional);
    }

    public static boolean isLithiumPushablePredicate(@Nullable Predicate<?> predicate) {
        return predicate != null
                && LITHIUM_PUSHABLE_PREDICATE_CLASS != null
                && LITHIUM_PUSHABLE_PREDICATE_CLASS.isInstance(predicate);
    }

    @Nullable
    public static Player getClientLocalPlayer(Level clientLevel) {
        Player cachedPlayer = cachedClientLocalPlayerRef.get();
        if (cachedPlayer != null
                && cachedClientLevelRef.get() == clientLevel
                && cachedPlayer.level() == clientLevel
                && !cachedPlayer.isRemoved()
                && cachedPlayer.isLocalPlayer()) {
            return cachedPlayer;
        }
        List<? extends Player> players = clientLevel.players();
        for (int i = 0, n = players.size(); i < n; i++) {
            Player p = players.get(i);
            if (p != null && p.isLocalPlayer()) {
                cachedClientLevelRef = new WeakReference<>(clientLevel);
                cachedClientLocalPlayerRef = new WeakReference<>(p);
                return p;
            }
        }
        return null;
    }

    public static boolean intersectsXZThenY(AABB a, AABB b) {
        return a.minX < b.maxX && a.maxX > b.minX
                && a.minZ < b.maxZ && a.maxZ > b.minZ
                && a.minY < b.maxY && a.maxY > b.minY;
    }

    private record FastAndPredicate(Predicate<Entity> first, Predicate<Entity> second) implements Predicate<Entity> {
        @Override
        public boolean test(Entity entity) {
            return first.test(entity) && second.test(entity);
        }
    }
}
