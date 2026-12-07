// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.network;
import io.netty.channel.ChannelHandlerContext;
import io.wifi.starrailexpress.content.command.NetworkStatsCommand;
import io.wifi.starrailexpress.network.NetworkStatistics;
import io.wifi.starrailexpress.network.NetworkUtils;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Connection.class)
public abstract class NetworkReceiveStatisticsMixin {
    @Shadow @Nullable public abstract PacketListener getPacketListener();
    @Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
            at = @At("HEAD"))
    private void onReceivePacket(ChannelHandlerContext context, Packet<?> packet, CallbackInfo ci) {
        if (!NetworkStatsCommand.started_record)return;
        try {
            long packetSize = NetworkUtils.estimatePacketSize(packet);
            String packetId = packet.getClass().getSimpleName();
            if (packet instanceof ServerboundCustomPayloadPacket customPayloadPacket) {
                try {
                    var payload = customPayloadPacket.payload();
                    if (payload != null) {
                        var type = payload.type();
                        if (type != null) {
                            ResourceLocation id = type.id();
                            if (id != null) { packetId = id.toString(); }
                        }
                    }
                } catch (Exception e) { packetId = "custom_payload"; }
            }
            String sourcePlayer = null;
            Connection connection = (Connection) (Object) this;
            if (connection.isConnected() && connection.getPacketListener() != null) {
                if (connection.getPacketListener() instanceof net.minecraft.server.network.ServerGamePacketListenerImpl listener) {
                    if (listener.player != null) { sourcePlayer = listener.player.getName().getString(); }
                }
            }
            if (!(getPacketListener() instanceof ServerGamePacketListenerImpl)) {
                NetworkStatistics.getInstance().recordPacketReceive(packetId, packetSize, net.minecraft.network.protocol.PacketFlow.SERVERBOUND, sourcePlayer);
            } else {
                NetworkStatistics.getInstance().recordPacketReceive(packetId, packetSize, net.minecraft.network.protocol.PacketFlow.CLIENTBOUND, sourcePlayer);
            }
        } catch (Exception e) {
        }
    }
}
