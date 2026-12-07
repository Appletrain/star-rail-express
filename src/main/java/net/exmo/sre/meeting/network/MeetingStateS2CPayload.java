// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.meeting.network;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import java.util.List;
import java.util.UUID;
import static io.wifi.starrailexpress.SRE.MOD_ID;
public record MeetingStateS2CPayload(int phase, double centerX, double centerY, double centerZ,
        long phaseEndGameTime, String reporterName, String victimName,
        List<UUID> participants, List<UUID> speakers) implements CustomPacketPayload {
    public static final Type<MeetingStateS2CPayload> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MOD_ID, "meeting_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MeetingStateS2CPayload> CODEC = StreamCodec.of((buf, payload) -> {
                buf.writeVarInt(payload.phase);
                buf.writeDouble(payload.centerX);
                buf.writeDouble(payload.centerY);
                buf.writeDouble(payload.centerZ);
                buf.writeLong(payload.phaseEndGameTime);
                buf.writeUtf(payload.reporterName);
                buf.writeUtf(payload.victimName);
                buf.writeVarInt(payload.participants.size());
                for (UUID uuid : payload.participants) { buf.writeUUID(uuid); }
                buf.writeVarInt(payload.speakers.size());
                for (UUID uuid : payload.speakers) { buf.writeUUID(uuid); }
            }, buf -> {
                int phase = buf.readVarInt();
                double x = buf.readDouble();
                double y = buf.readDouble();
                double z = buf.readDouble();
                long end = buf.readLong();
                String reporter = buf.readUtf();
                String victim = buf.readUtf();
                int participantCount = buf.readVarInt();
                List<UUID> participants = new java.util.ArrayList<>(participantCount);
                for (int i = 0; i < participantCount; i++) { participants.add(buf.readUUID()); }
                int speakerCount = buf.readVarInt();
                List<UUID> speakers = new java.util.ArrayList<>(speakerCount);
                for (int i = 0; i < speakerCount; i++) { speakers.add(buf.readUUID()); }
                return new MeetingStateS2CPayload(phase, x, y, z, end, reporter, victim, participants, speakers);
            });
    @Override public Type<MeetingStateS2CPayload> type() { return ID; }
}
