// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.network;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
public class NetworkUtils {
    public static long estimatePacketSize(Packet<?> packet) {
        try {
            if (packet instanceof ClientboundCustomPayloadPacket) {
                return estimateCustomPayloadSize(((ClientboundCustomPayloadPacket) packet).payload());
            } else if (packet instanceof ServerboundCustomPayloadPacket) {
                return estimateCustomPayloadSize(((ServerboundCustomPayloadPacket) packet).payload());
            }
            return estimateGenericPacketSize(packet);
        } catch (Exception e) { return 64; }
    }
    private  static <T extends CustomPacketPayload> long  estimateCustomPayloadSize(T payload) {
        if (payload == null) { return 0; }
        try {
            ByteBuf buffer = Unpooled.buffer();
            RegistryFriendlyByteBuf friendlyByteBuf = new RegistryFriendlyByteBuf(buffer, RegistryAccess.EMPTY);
            int size = buffer.readableBytes();
            buffer.release();
            return size;
        } catch (Exception e) { return 128; }
    }
    private static long estimateGenericPacketSize(Packet<?> packet) { return 128; }
}
