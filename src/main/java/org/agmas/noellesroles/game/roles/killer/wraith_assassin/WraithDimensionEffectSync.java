// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.wraith_assassin;
import io.wifi.starrailexpress.event.OnGameEnd;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import org.agmas.noellesroles.init.ModEffects;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
public final class WraithDimensionEffectSync {
    private static final int REFRESH_INTERVAL = 10;
    private static final int SYNC_DURATION = 40;
    private static final Set<UUID> HAD_DIMENSION = new HashSet<>();
    private static final Set<UUID> HAD_MANIFEST = new HashSet<>();
    private static boolean initialized = false;
    private WraithDimensionEffectSync() {
    }
    public static void init() {
        if (initialized) { return; }
        initialized = true;
        ServerTickEvents.END_SERVER_TICK.register(WraithDimensionEffectSync::onServerTick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (handler.getPlayer() != null) {
                UUID uuid = handler.getPlayer().getUUID();
                HAD_DIMENSION.remove(uuid);
                HAD_MANIFEST.remove(uuid);
            }
        });
        OnGameEnd.EVENT.register((serverLevel, gameWorldComponent) -> {
            HAD_DIMENSION.clear();
            HAD_MANIFEST.clear();
        });
    }
    private static void onServerTick(MinecraftServer server) {
        if (server.overworld().getGameTime() % REFRESH_INTERVAL != 0) { return; }
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) {
            HAD_DIMENSION.clear();
            HAD_MANIFEST.clear();
            return;
        }
        pruneOffline(server, HAD_DIMENSION);
        pruneOffline(server, HAD_MANIFEST);
        syncEffect(players, ModEffects.WRAITH_DIMENSION, HAD_DIMENSION);
        syncEffect(players, ModEffects.WRAITH_MANIFEST, HAD_MANIFEST);
    }
    private static void pruneOffline(MinecraftServer server, Set<UUID> set) {
        Iterator<UUID> it = set.iterator();
        while (it.hasNext()) {
            if (server.getPlayerList().getPlayer(it.next()) == null) { it.remove(); }
        }
    }
    private static void syncEffect(List<ServerPlayer> players, Holder<MobEffect> effect, Set<UUID> tracked) {
        for (ServerPlayer player : players) {
            MobEffectInstance instance = player.getEffect(effect);
            UUID uuid = player.getUUID();
            boolean had = tracked.contains(uuid);
            if (instance != null) {
                tracked.add(uuid);
                MobEffectInstance hidden = new MobEffectInstance(effect, SYNC_DURATION, instance.getAmplifier(), false,
                        false, false);
                broadcastExcept(players, player, new ClientboundUpdateMobEffectPacket(player.getId(), hidden, false));
            } else if (had) {
                tracked.remove(uuid);
                broadcastExcept(players, player, new ClientboundRemoveMobEffectPacket(player.getId(), effect));
            }
        }
    }
    private static void broadcastExcept(List<ServerPlayer> players, ServerPlayer except, Packet<?> packet) {
        for (ServerPlayer receiver : players) {
            if (receiver != except) { receiver.connection.send(packet); }
        }
    }
}
