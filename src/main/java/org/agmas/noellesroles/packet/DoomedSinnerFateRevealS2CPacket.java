// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;
import java.util.ArrayList;
import java.util.List;
public record DoomedSinnerFateRevealS2CPacket(String targetName, List<String> killMethods) implements CustomPacketPayload {
    public static final Type<DoomedSinnerFateRevealS2CPacket> ID =
            new Type<>(Noellesroles.id("doomed_sinner_fate_reveal"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DoomedSinnerFateRevealS2CPacket> CODEC =
            StreamCodec.ofMember(DoomedSinnerFateRevealS2CPacket::encode, DoomedSinnerFateRevealS2CPacket::decode);
    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeUtf(targetName);
        buf.writeVarInt(killMethods.size());
        killMethods.forEach(buf::writeUtf);
    }
    public static DoomedSinnerFateRevealS2CPacket decode(RegistryFriendlyByteBuf buf) {
        String targetName = buf.readUtf();
        int size = buf.readVarInt();
        List<String> killMethods = new ArrayList<>();
        for (int i = 0; i < size; i++) { killMethods.add(buf.readUtf()); }
        return new DoomedSinnerFateRevealS2CPacket(targetName, killMethods);
    }
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
