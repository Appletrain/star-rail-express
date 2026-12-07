// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.network;
import io.wifi.starrailexpress.content.command.NetworkStatsCommand;
import io.wifi.starrailexpress.network.NetworkStatistics;
import io.wifi.starrailexpress.network.NetworkUtils;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Connection.class)
public abstract class NetworkStatisticsMixin {
    @Shadow @Nullable public abstract PacketListener getPacketListener();
    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketSendListener;)V",
            at = @At("HEAD"))
    private void onSendPacket(Packet<?> packet, PacketSendListener sendCallback, CallbackInfo ci) {
        if (!NetworkStatsCommand.started_record)return;
        try {
            long packetSize = NetworkUtils.estimatePacketSize(packet);
            String packetId = packet.getClass().getSimpleName();
            if (packet instanceof ClientboundCustomPayloadPacket customPayloadPacket) {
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
            String targetPlayer = null;
            Connection packetListener = ((Connection) (Object) this);
            if (packetListener instanceof Connection conn) {
                if (conn.getPacketListener() instanceof ServerPlayer serverPlayer) {
                    targetPlayer = serverPlayer.getName().getString();
                }
            }
            if (!(getPacketListener() instanceof ServerCommonPacketListenerImpl)) {
                NetworkStatistics.getInstance().recordPacketSend(packetId, packetSize, net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
            } else {
                NetworkStatistics.getInstance().recordPacketSend(packetId, packetSize, net.minecraft.network.protocol.PacketFlow.CLIENTBOUND, targetPlayer);
            }
        } catch (Exception e) {
        }
    }
}
