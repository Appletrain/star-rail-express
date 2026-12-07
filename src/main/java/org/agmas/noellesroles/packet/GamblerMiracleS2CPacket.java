// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
public record GamblerMiracleS2CPacket(Vec3 victimPos) implements CustomPacketPayload {
    public static final ResourceLocation PAYLOAD_ID =
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "gambler_miracle");
    public static final Type<GamblerMiracleS2CPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, GamblerMiracleS2CPacket> CODEC =
            StreamCodec.ofMember(GamblerMiracleS2CPacket::write, GamblerMiracleS2CPacket::read);
    private void write(FriendlyByteBuf buf) { buf.writeVec3(victimPos); }
    public static GamblerMiracleS2CPacket read(FriendlyByteBuf buf) { return new GamblerMiracleS2CPacket(buf.readVec3()); }
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
