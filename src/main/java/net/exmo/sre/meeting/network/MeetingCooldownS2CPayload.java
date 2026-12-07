// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.meeting.network;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import java.util.List;
import java.util.UUID;
import static io.wifi.starrailexpress.SRE.MOD_ID;
public record MeetingCooldownS2CPayload(long cooldownEndGameTime, List<UUID> reportedBodies) implements CustomPacketPayload {
    public static final Type<MeetingCooldownS2CPayload> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MOD_ID, "meeting_cooldown"));
    public static final StreamCodec<FriendlyByteBuf, MeetingCooldownS2CPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, MeetingCooldownS2CPayload::cooldownEndGameTime,
            UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list()), MeetingCooldownS2CPayload::reportedBodies,
            MeetingCooldownS2CPayload::new);
    @Override public Type<MeetingCooldownS2CPayload> type() { return ID; }
}
