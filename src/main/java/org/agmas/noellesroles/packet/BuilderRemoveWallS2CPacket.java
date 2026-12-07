// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
import java.util.UUID;
public record BuilderRemoveWallS2CPacket(UUID wallId) implements CustomPacketPayload {
    public static final ResourceLocation PACKET_ID = ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID,
            "builder_remove_wall");
    public static final Type<BuilderRemoveWallS2CPacket> ID = new Type<>(PACKET_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, BuilderRemoveWallS2CPacket> CODEC;
    public Type<? extends CustomPacketPayload> type() { return ID; }
    public void write(FriendlyByteBuf buf) { buf.writeUUID(wallId); }
    public static BuilderRemoveWallS2CPacket read(FriendlyByteBuf buf) {
        return new BuilderRemoveWallS2CPacket(buf.readUUID());
    }
    static { CODEC = StreamCodec.ofMember(BuilderRemoveWallS2CPacket::write, BuilderRemoveWallS2CPacket::read); }
}
