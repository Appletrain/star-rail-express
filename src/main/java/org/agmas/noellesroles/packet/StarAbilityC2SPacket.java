// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
public record StarAbilityC2SPacket() implements CustomPacketPayload {
    public static final Type<StarAbilityC2SPacket> ID = new Type<>(
        ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "star_ability")
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, StarAbilityC2SPacket> CODEC = StreamCodec.unit(new StarAbilityC2SPacket());
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
