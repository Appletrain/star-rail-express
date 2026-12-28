// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.world.level.Level;
import net.minecraft.world.scores.PlayerTeam;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.jetbrains.annotations.Nullable;

/**
 * Internal per-entity primitive/reference cache holder implemented by EntityMixin and PlayerEntityMixin.
 * Avoids HashMap/UUID lookups and cross-thread contention on collision and push hot paths.
 */
public interface SRECollisionCacheHolder {
    int FLAG_CANT_PUSHABLE_BY = 1;
    int FLAG_CAN_COLLIDE_ENTITY = 1 << 1;
    int FLAG_CANT_COLLIDE_PLAYER = 1 << 2;
    int FLAG_NOT_PUSHABLE = 1 << 3;
    int FLAG_NO_PUSH = 1 << 4;

    long sre$getCollisionCacheKey();

    void sre$setCollisionCacheKey(long key);

    int sre$getCollisionCacheFlags();

    void sre$setCollisionCacheFlags(int flags);

    default void sre$invalidateCollisionCache() {
        sre$setCollisionCacheKey(Long.MIN_VALUE);
    }

    long sre$getTeamCacheKey();

    void sre$setTeamCacheKey(long key);

    @Nullable
    PlayerTeam sre$getCachedTeam();

    void sre$setCachedTeam(@Nullable PlayerTeam team);

    @Nullable
    Level sre$getCachedComponentLevel();

    void sre$setCachedComponentLevel(@Nullable Level level);

    @Nullable
    SREGameWorldComponent sre$getCachedGameWorld();

    void sre$setCachedGameWorld(@Nullable SREGameWorldComponent component);

    @Nullable
    WorldModifierComponent sre$getCachedWorldModifier();

    void sre$setCachedWorldModifier(@Nullable WorldModifierComponent component);

    default long sre$getRoleCacheKey() {
        return Long.MIN_VALUE;
    }

    default void sre$setRoleCacheKey(long key) {
    }

    @Nullable
    default SRERole sre$getCachedRole() {
        return null;
    }

    default void sre$setCachedRole(@Nullable SRERole role) {
    }

    default long sre$getSpAliveCacheKey() {
        return Long.MIN_VALUE;
    }

    default void sre$setSpAliveCacheKey(long key) {
    }

    default byte sre$getSpAliveOrdinal() {
        return -1;
    }

    default void sre$setSpAliveOrdinal(byte ordinal) {
    }
}
