// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
public record ManipulatorControlInputC2SPacket(int movementBits, float yaw, float pitch, boolean stop)
        implements CustomPacketPayload {
    public static final int BIT_FORWARD = 1;
    public static final int BIT_BACK = 2;
    public static final int BIT_LEFT = 4;
    public static final int BIT_RIGHT = 8;
    public static final int BIT_JUMP = 16;
    public static final int BIT_SPRINT = 32;
    public static final int BIT_USE = 64;
    public static final ResourceLocation PAYLOAD_ID =
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "manipulator_control_input");
    public static final CustomPacketPayload.Type<ManipulatorControlInputC2SPacket> ID =
            new CustomPacketPayload.Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, ManipulatorControlInputC2SPacket> CODEC =
            StreamCodec.ofMember(ManipulatorControlInputC2SPacket::write, ManipulatorControlInputC2SPacket::read);
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() { return ID; }
    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(this.movementBits);
        buf.writeFloat(this.yaw);
        buf.writeFloat(this.pitch);
        buf.writeBoolean(this.stop);
    }
    public static ManipulatorControlInputC2SPacket read(FriendlyByteBuf buf) {
        return new ManipulatorControlInputC2SPacket(buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readBoolean());
    }
}
