// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
public record AdmirerGazeC2SPacket(boolean gazing) implements CustomPacketPayload {
    public static final Type<AdmirerGazeC2SPacket> ID = new Type<>(
        ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "admirer_gaze")
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, AdmirerGazeC2SPacket> CODEC = StreamCodec.composite(
        ByteBufCodecs.BOOL, AdmirerGazeC2SPacket::gazing, AdmirerGazeC2SPacket::new
    );
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
