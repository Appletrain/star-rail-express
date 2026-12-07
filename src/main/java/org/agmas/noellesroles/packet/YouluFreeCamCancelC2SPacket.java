// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
public record YouluFreeCamCancelC2SPacket() implements CustomPacketPayload {
    public static final ResourceLocation PAYLOAD_ID = ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID,
            "youlu_free_cam_cancel_c2s");
    public static final Type<YouluFreeCamCancelC2SPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, YouluFreeCamCancelC2SPacket> CODEC = StreamCodec
            .ofMember(YouluFreeCamCancelC2SPacket::write, YouluFreeCamCancelC2SPacket::read);
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    public void write(FriendlyByteBuf buf) {
    }
    public static YouluFreeCamCancelC2SPacket read(FriendlyByteBuf buf) { return new YouluFreeCamCancelC2SPacket(); }
}
