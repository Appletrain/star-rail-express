// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.gunfx;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;
public record GunTracerS2CPacket(int shooterId, double toX, double toY, double toZ)
        implements CustomPacketPayload {
    public static final Type<GunTracerS2CPacket> ID = new Type<>(Noellesroles.id("gun_tracer"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GunTracerS2CPacket> CODEC =
            StreamCodec.ofMember(GunTracerS2CPacket::encode, GunTracerS2CPacket::decode);
    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(shooterId);
        buf.writeDouble(toX);
        buf.writeDouble(toY);
        buf.writeDouble(toZ);
    }
    public static GunTracerS2CPacket decode(RegistryFriendlyByteBuf buf) {
        return new GunTracerS2CPacket(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble());
    }
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
