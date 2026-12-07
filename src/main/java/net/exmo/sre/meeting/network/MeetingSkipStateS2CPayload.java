// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.meeting.network;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import static io.wifi.starrailexpress.SRE.MOD_ID;
public record MeetingSkipStateS2CPayload(int skipCount, int aliveCount) implements CustomPacketPayload {
    public static final Type<MeetingSkipStateS2CPayload> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MOD_ID, "meeting_skip_state"));
    public static final StreamCodec<FriendlyByteBuf, MeetingSkipStateS2CPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, MeetingSkipStateS2CPayload::skipCount, ByteBufCodecs.INT, MeetingSkipStateS2CPayload::aliveCount,
            MeetingSkipStateS2CPayload::new);
    @Override public Type<MeetingSkipStateS2CPayload> type() { return ID; }
}
