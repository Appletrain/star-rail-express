// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.network;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
public class DrawingBoardPayload {
    public static final String ID = "drawing_board";
    public record DrawBoardSavePayload(int selectedColor, byte[] pixels) implements CustomPacketPayload {
        public static final Type<DrawBoardSavePayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(SRE.MOD_ID, ID + "_save"));
        public static final StreamCodec<FriendlyByteBuf, DrawBoardSavePayload> CODEC = StreamCodec.ofMember(
                DrawBoardSavePayload::encode, DrawBoardSavePayload::decode);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
        public void encode(FriendlyByteBuf buf) {
            buf.writeByte(selectedColor);
            buf.writeByteArray(pixels);
        }
        public static DrawBoardSavePayload decode(FriendlyByteBuf buf) {
            int color = buf.readByte();
            byte[] pixels = buf.readByteArray(256);
            return new DrawBoardSavePayload(color, pixels);
        }
    }
    public record DrawBoardRecognizePayload(int category) implements CustomPacketPayload {
        public static final Type<DrawBoardRecognizePayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(SRE.MOD_ID, ID + "_recognize"));
        public static final StreamCodec<FriendlyByteBuf, DrawBoardRecognizePayload> CODEC = StreamCodec.ofMember(
                DrawBoardRecognizePayload::encode, DrawBoardRecognizePayload::decode);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
        public void encode(FriendlyByteBuf buf) { buf.writeInt(category); }
        public static DrawBoardRecognizePayload decode(FriendlyByteBuf buf) {
            int category = buf.readInt();
            return new DrawBoardRecognizePayload(category);
        }
    }
}
