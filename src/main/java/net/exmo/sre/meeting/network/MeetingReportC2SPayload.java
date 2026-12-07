// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.meeting.network;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import static io.wifi.starrailexpress.SRE.MOD_ID;
public record MeetingReportC2SPayload(int bodyEntityId) implements CustomPacketPayload {
    public static final Type<MeetingReportC2SPayload> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MOD_ID, "meeting_report"));
    public static final StreamCodec<FriendlyByteBuf, MeetingReportC2SPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, MeetingReportC2SPayload::bodyEntityId, MeetingReportC2SPayload::new);
    @Override public Type<MeetingReportC2SPayload> type() { return ID; }
}
