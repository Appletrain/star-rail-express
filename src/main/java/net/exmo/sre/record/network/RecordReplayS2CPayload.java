// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.record.network;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
public record RecordReplayS2CPayload(String matchId, String json) implements CustomPacketPayload {
    public static final Type<RecordReplayS2CPayload> ID = new Type<>(SRE.id("record_replay"));
    public static final StreamCodec<FriendlyByteBuf, RecordReplayS2CPayload> CODEC =
            CustomPacketPayload.codec(RecordReplayS2CPayload::write, RecordReplayS2CPayload::new);
    private RecordReplayS2CPayload(FriendlyByteBuf buffer) { this(buffer.readUtf(64), buffer.readUtf(1_048_576)); }
    private void write(FriendlyByteBuf buffer) {
        buffer.writeUtf(matchId, 64);
        buffer.writeUtf(json, 1_048_576);
    }
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
