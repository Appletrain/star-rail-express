// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
public record TelegrapherC2SPacket(String message) implements CustomPacketPayload {
    public static final ResourceLocation TELEGRAPHER_PAYLOAD_ID = ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "telegrapher_message");
    public static final Type<TelegrapherC2SPacket> ID = new Type<>(TELEGRAPHER_PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, TelegrapherC2SPacket> CODEC;
    public TelegrapherC2SPacket(String message) { this.message = message; }
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    public void write(FriendlyByteBuf buf) { buf.writeUtf(this.message != null ? this.message : "", 256); }
    public static TelegrapherC2SPacket read(FriendlyByteBuf buf) { return new TelegrapherC2SPacket(buf.readUtf(256)); }
    public String message() { return this.message; }
    static { CODEC = StreamCodec.ofMember(TelegrapherC2SPacket::write, TelegrapherC2SPacket::read); }
}
