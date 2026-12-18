// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.network;
import io.wifi.starrailexpress.contract.record.ReplayTelemetryEvents;
import io.wifi.starrailexpress.network.original.GunDropPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.NotNull;
public class PacketTracker {
    public static <T extends CustomPacketPayload> void sendToClient(ServerPlayer player, T payload) {
        if (payload instanceof GunDropPayload) ReplayTelemetryEvents.EVENT.invoker().gunDrop(player);
        long size = calculatePayloadSize(payload);
        NetworkStatistics.getInstance().recordPacketSend(payload.type().id(), size, PacketFlow.CLIENTBOUND, player.getName().getString());
        try {
        } catch (Exception e) {
        }
        ServerPlayNetworking.send(player, payload);
    }
    public static <T extends CustomPacketPayload> void sendToClients(Iterable<ServerPlayer> players, T payload) {
        long size = calculatePayloadSize(payload);
        for (ServerPlayer player : players) {
            String packetIdWithPrefix = "CCA_" + payload.type().id();
            NetworkStatistics.getInstance().recordPacketSend(packetIdWithPrefix, size, PacketFlow.CLIENTBOUND, player.getName().getString());
            try {
            } catch (Exception e) {
            }
        }
        players.forEach(serverPlayer -> ServerPlayNetworking.send(serverPlayer, payload)
        );
    }
    private static long calculatePayloadSize(@NotNull CustomPacketPayload payload) { return 64; }
    public static void recordReceivedPacket(ResourceLocation packetId, long size, PacketFlow flow) {
        NetworkStatistics.getInstance().recordPacketReceive(packetId, size, flow);
    }
    public static void recordReceivedPacket(String packetId, long size, PacketFlow flow, String sourcePlayer) {
        NetworkStatistics.getInstance().recordPacketReceive(packetId, size, flow, sourcePlayer);
    }
    public static void recordReceivedPacket(String packetId, long size, PacketFlow flow) {
        NetworkStatistics.getInstance().recordPacketReceive(packetId, size, flow);
    }
}
