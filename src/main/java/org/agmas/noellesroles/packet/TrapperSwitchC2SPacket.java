// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
public record TrapperSwitchC2SPacket() implements CustomPacketPayload {
    public static final Type<TrapperSwitchC2SPacket> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "trapper_switch"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TrapperSwitchC2SPacket> CODEC = StreamCodec.ofMember(
            (packet, buf) -> {
            }, buf -> new TrapperSwitchC2SPacket());
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
