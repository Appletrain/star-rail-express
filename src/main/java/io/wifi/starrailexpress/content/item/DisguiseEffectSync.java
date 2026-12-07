// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.item;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import org.agmas.noellesroles.init.ModEffects;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
public final class DisguiseEffectSync {
    private DisguiseEffectSync() {
    }
    private static final int REFRESH_INTERVAL = 10;
    private static final int SYNC_DURATION = 40;
    public static final Map<UUID, Boolean> HAD_DISGUISE = new HashMap<>();
    public static void init() { ServerTickEvents.END_SERVER_TICK.register(DisguiseEffectSync::onServerTick); }
    private static void onServerTick(MinecraftServer server) {
        if (server.overworld().getGameTime() % REFRESH_INTERVAL != 0) { return; }
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) {
            if (!HAD_DISGUISE.isEmpty())
                HAD_DISGUISE.clear();
            return;
        }
        for (ServerPlayer player : players) {
            MobEffectInstance instance = player.getEffect(ModEffects.DISGUISE);
            boolean had = HAD_DISGUISE.getOrDefault(player.getUUID(), false);
            if (instance != null) {
                HAD_DISGUISE.put(player.getUUID(), true);
                MobEffectInstance hidden = new MobEffectInstance(
                        ModEffects.DISGUISE, SYNC_DURATION, instance.getAmplifier(), false, false, false);
                ClientboundUpdateMobEffectPacket update = new ClientboundUpdateMobEffectPacket(player.getId(), hidden, false);
                broadcastExcept(players, player, update);
            } else if (had) {
                HAD_DISGUISE.remove(player.getUUID());
                ClientboundRemoveMobEffectPacket remove = new ClientboundRemoveMobEffectPacket(player.getId(),
                        ModEffects.DISGUISE);
                broadcastExcept(players, player, remove);
            }
        }
    }
    private static void broadcastExcept(List<ServerPlayer> players, ServerPlayer except,
            net.minecraft.network.protocol.Packet<?> packet) {
        for (ServerPlayer receiver : players) {
            if (receiver == except)
                continue;
            receiver.connection.send(packet);
        }
    }
}
