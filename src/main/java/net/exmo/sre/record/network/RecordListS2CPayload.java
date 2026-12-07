// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.record.network;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
public record RecordListS2CPayload(int offset, int total, String json) implements CustomPacketPayload {
    public static final Type<RecordListS2CPayload> ID = new Type<>(SRE.id("record_list"));
    public static final StreamCodec<FriendlyByteBuf, RecordListS2CPayload> CODEC =
            CustomPacketPayload.codec(RecordListS2CPayload::write, RecordListS2CPayload::new);
    private RecordListS2CPayload(FriendlyByteBuf buffer) {
        this(buffer.readVarInt(), buffer.readVarInt(), buffer.readUtf(1_048_576));
    }
    private void write(FriendlyByteBuf buffer) {
        buffer.writeVarInt(offset);
        buffer.writeVarInt(total);
        buffer.writeUtf(json, 1_048_576);
    }
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
