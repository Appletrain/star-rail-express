// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
public record ShadowFalconAbilityC2SPacket() implements CustomPacketPayload {
    public static final Type<ShadowFalconAbilityC2SPacket> ID = new Type<>(
        ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "shadow_falcon_ability")
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, ShadowFalconAbilityC2SPacket> CODEC = StreamCodec.unit(new ShadowFalconAbilityC2SPacket());
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
