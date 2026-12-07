// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
public record StalkerDashC2SPacket(boolean charging) implements CustomPacketPayload {
    public static final Type<StalkerDashC2SPacket> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "stalker_dash"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StalkerDashC2SPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, StalkerDashC2SPacket::charging, StalkerDashC2SPacket::new);
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
