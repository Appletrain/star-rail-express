// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.renderer;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.Entity;

import java.util.UUID;

/** Render-only players are never added to the level. Keep poses independent for each source. */
public final class RenderPlayerCache {
    private record Entry(PlayerInfo info, RemotePlayer player) {}
    private static final Cache<Entity, Entry> PLAYERS = CacheBuilder.newBuilder()
            .weakKeys().maximumSize(128).build();

    private RenderPlayerCache() {}

    static RemotePlayer get(Entity source, ClientLevel level, UUID id, PlayerInfo info) {
        Entry entry = PLAYERS.getIfPresent(source);
        if (entry != null && entry.info == info && entry.player.level() == level
                && entry.player.getUUID().equals(id)) return entry.player;
        String name = info == null ? "Dummy" : info.getProfile().getName();
        RemotePlayer player = new RemotePlayer(level, new GameProfile(id, name));
        PLAYERS.put(source, new Entry(info, player));
        return player;
    }

    public static void unload(Entity source) { PLAYERS.invalidate(source); }
    public static void clear() { PLAYERS.invalidateAll(); }
}
