// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
public record StalkerGazeC2SPacket(boolean gazing) implements CustomPacketPayload {
    public static final Type<StalkerGazeC2SPacket> ID = new Type<>(
        ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "stalker_gaze")
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, StalkerGazeC2SPacket> CODEC = StreamCodec.composite(
        ByteBufCodecs.BOOL, StalkerGazeC2SPacket::gazing, StalkerGazeC2SPacket::new
    );
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
