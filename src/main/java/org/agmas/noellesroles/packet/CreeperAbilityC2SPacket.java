// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
public record CreeperAbilityC2SPacket() implements CustomPacketPayload {
    public static final Type<CreeperAbilityC2SPacket> ID = new Type<>(
        ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "creeper_ability")
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, CreeperAbilityC2SPacket> CODEC = StreamCodec.unit(new CreeperAbilityC2SPacket());
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
