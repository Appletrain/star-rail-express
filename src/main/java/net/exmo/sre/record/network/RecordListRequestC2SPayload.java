// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.record.network;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
public record RecordListRequestC2SPayload(int offset, int limit) implements CustomPacketPayload {
    public static final Type<RecordListRequestC2SPayload> ID = new Type<>(SRE.id("record_list_request"));
    public static final StreamCodec<FriendlyByteBuf, RecordListRequestC2SPayload> CODEC =
            CustomPacketPayload.codec(RecordListRequestC2SPayload::write, RecordListRequestC2SPayload::new);
    private RecordListRequestC2SPayload(FriendlyByteBuf buffer) { this(buffer.readVarInt(), buffer.readVarInt()); }
    private void write(FriendlyByteBuf buffer) {
        buffer.writeVarInt(offset);
        buffer.writeVarInt(limit);
    }
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
