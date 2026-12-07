// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.nostalgist;
import io.wifi.starrailexpress.event.OnGameEnd;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import org.agmas.noellesroles.init.ModEffects;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
public final class NostalgistBackworldEffectSync {
    private NostalgistBackworldEffectSync() {
    }
    private static final int REFRESH_INTERVAL = 10;
    private static final int SYNC_DURATION = 40;
    private static final Set<UUID> ACTIVE_PLAYERS = new HashSet<>();
    private static boolean initialized = false;
    public static void init() {
        if (initialized) { return; }
        initialized = true;
        ServerTickEvents.END_SERVER_TICK.register(NostalgistBackworldEffectSync::onServerTick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (handler.getPlayer() != null) {
                ACTIVE_PLAYERS.remove(handler.getPlayer().getUUID());
            }
        });
        OnGameEnd.EVENT.register((serverLevel, gameWorldComponent) -> ACTIVE_PLAYERS.clear());
    }
    private static void onServerTick(MinecraftServer server) {
        if (server.overworld().getGameTime() % REFRESH_INTERVAL != 0) { return; }
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) {
            if (!ACTIVE_PLAYERS.isEmpty()) ACTIVE_PLAYERS.clear();
            return;
        }
        Iterator<UUID> iterator = ACTIVE_PLAYERS.iterator();
        while (iterator.hasNext()) {
            UUID uuid = iterator.next();
            if (server.getPlayerList().getPlayer(uuid) == null) {
                iterator.remove();
            }
        }
        for (ServerPlayer player : players) {
            MobEffectInstance instance = player.getEffect(ModEffects.NOSTALGIST_BACKWORLD);
            boolean had = ACTIVE_PLAYERS.contains(player.getUUID());
            if (instance != null) {
                ACTIVE_PLAYERS.add(player.getUUID());
                MobEffectInstance hidden = new MobEffectInstance(
                        ModEffects.NOSTALGIST_BACKWORLD, SYNC_DURATION, instance.getAmplifier(), false, false, false);
                ClientboundUpdateMobEffectPacket update =
                        new ClientboundUpdateMobEffectPacket(player.getId(), hidden, false);
                broadcastExcept(players, player, update);
            } else if (had) {
                ACTIVE_PLAYERS.remove(player.getUUID());
                ClientboundRemoveMobEffectPacket remove =
                        new ClientboundRemoveMobEffectPacket(player.getId(), ModEffects.NOSTALGIST_BACKWORLD);
                broadcastExcept(players, player, remove);
            }
        }
    }
    private static void broadcastExcept(List<ServerPlayer> players, ServerPlayer except,
                                        net.minecraft.network.protocol.Packet<?> packet) {
        for (ServerPlayer receiver : players) {
            if (receiver == except) continue;
            receiver.connection.send(packet);
        }
    }
}
