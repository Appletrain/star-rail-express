// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

import java.util.UUID;

/**
 * Authoritative S2C lifecycle packet for Singer music playback.
 *
 * <p>Replaces fire-and-forget {@code ServerLevel#playSound} so clients run an entity-following
 * {@code AbstractTickableSoundInstance} with consistent distance attenuation for both mono and
 * stereo tracks and deterministic stop semantics.</p>
 */
public record SingerMusicS2CPacket(byte action, UUID singerUuid, int discId, int durationTicks,
                                   double x, double y, double z) implements CustomPacketPayload {
    public static final byte ACTION_START = 1;
    public static final byte ACTION_STOP_SINGER = 2;
    public static final byte ACTION_STOP_ALL = 3;

    private static final UUID ZERO_UUID = new UUID(0L, 0L);

    public static final ResourceLocation PACKET_ID =
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "singer_music");
    public static final Type<SingerMusicS2CPacket> ID = new Type<>(PACKET_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, SingerMusicS2CPacket> CODEC =
            StreamCodec.ofMember(SingerMusicS2CPacket::write, SingerMusicS2CPacket::read);

    public static SingerMusicS2CPacket start(UUID singerUuid, int discId, int durationTicks,
                                             double x, double y, double z) {
        return new SingerMusicS2CPacket(ACTION_START, singerUuid, discId, durationTicks, x, y, z);
    }

    public static SingerMusicS2CPacket stopSinger(UUID singerUuid) {
        return new SingerMusicS2CPacket(ACTION_STOP_SINGER, singerUuid, 0, 0, 0.0, 0.0, 0.0);
    }

    public static SingerMusicS2CPacket stopAll() {
        return new SingerMusicS2CPacket(ACTION_STOP_ALL, ZERO_UUID, 0, 0, 0.0, 0.0, 0.0);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeByte(this.action);
        if (this.action == ACTION_START) {
            buf.writeUUID(this.singerUuid);
            buf.writeVarInt(this.discId);
            buf.writeVarInt(this.durationTicks);
            buf.writeDouble(this.x);
            buf.writeDouble(this.y);
            buf.writeDouble(this.z);
        } else if (this.action == ACTION_STOP_SINGER) {
            buf.writeUUID(this.singerUuid);
        }
    }

    public static SingerMusicS2CPacket read(FriendlyByteBuf buf) {
        byte action = buf.readByte();
        if (action == ACTION_START) {
            UUID singerUuid = buf.readUUID();
            int discId = buf.readVarInt();
            int durationTicks = buf.readVarInt();
            double x = buf.readDouble();
            double y = buf.readDouble();
            double z = buf.readDouble();
            return new SingerMusicS2CPacket(action, singerUuid, discId, durationTicks, x, y, z);
        }
        if (action == ACTION_STOP_SINGER) {
            return new SingerMusicS2CPacket(action, buf.readUUID(), 0, 0, 0.0, 0.0, 0.0);
        }
        return stopAll();
    }
}
