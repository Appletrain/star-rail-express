// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
public record SwapperFrontSwapC2SPacket() implements CustomPacketPayload {
    public static final Type<SwapperFrontSwapC2SPacket> ID = new Type<>(
        ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "swapper_front_swap"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SwapperFrontSwapC2SPacket> CODEC =
        StreamCodec.unit(new SwapperFrontSwapC2SPacket());
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
