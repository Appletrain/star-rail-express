// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.singer;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.agmas.noellesroles.client.audio.SingerMusicSoundInstance;
import org.agmas.noellesroles.packet.SingerMusicS2CPacket;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SingerMusicTest {

    @Test
    void packetRoundTripsStartStopSingerAndStopAll() {
        UUID singerId = UUID.randomUUID();

        SingerMusicS2CPacket start = SingerMusicS2CPacket.start(singerId, 5, 1200, 12.5, 64.0, -33.25);
        FriendlyByteBuf buf1 = new FriendlyByteBuf(Unpooled.buffer());
        start.write(buf1);
        SingerMusicS2CPacket decodedStart = SingerMusicS2CPacket.read(buf1);
        assertEquals(SingerMusicS2CPacket.ACTION_START, decodedStart.action());
        assertEquals(singerId, decodedStart.singerUuid());
        assertEquals(5, decodedStart.discId());
        assertEquals(1200, decodedStart.durationTicks());
        assertEquals(12.5, decodedStart.x(), 1e-6);
        assertEquals(64.0, decodedStart.y(), 1e-6);
        assertEquals(-33.25, decodedStart.z(), 1e-6);

        SingerMusicS2CPacket stopSinger = SingerMusicS2CPacket.stopSinger(singerId);
        FriendlyByteBuf buf2 = new FriendlyByteBuf(Unpooled.buffer());
        stopSinger.write(buf2);
        SingerMusicS2CPacket decodedStopSinger = SingerMusicS2CPacket.read(buf2);
        assertEquals(SingerMusicS2CPacket.ACTION_STOP_SINGER, decodedStopSinger.action());
        assertEquals(singerId, decodedStopSinger.singerUuid());

        SingerMusicS2CPacket stopAll = SingerMusicS2CPacket.stopAll();
        FriendlyByteBuf buf3 = new FriendlyByteBuf(Unpooled.buffer());
        stopAll.write(buf3);
        SingerMusicS2CPacket decodedStopAll = SingerMusicS2CPacket.read(buf3);
        assertEquals(SingerMusicS2CPacket.ACTION_STOP_ALL, decodedStopAll.action());
    }

    @Test
    void distanceAttenuationIsFullInsideAuraAndSilentBeyondBuffMargin() {
        assertEquals(1.0F, SingerMusicSoundInstance.computeDistanceVolume(0.0), 1e-6F);
        assertEquals(1.0F, SingerMusicSoundInstance.computeDistanceVolume(SingerMusicSoundInstance.FULL_VOLUME_RANGE), 1e-6F);

        double midDist = SingerMusicSoundInstance.FULL_VOLUME_RANGE + SingerMusicSoundInstance.AUDIO_FADE_MARGIN * 0.5;
        float mid = SingerMusicSoundInstance.computeDistanceVolume(midDist);
        assertTrue(mid > 0.0F && mid < 1.0F, "Expected smooth attenuation at " + midDist + " blocks, got " + mid);
        float nearer = SingerMusicSoundInstance.computeDistanceVolume(SingerMusicSoundInstance.FULL_VOLUME_RANGE + 1.0);
        assertTrue(nearer > mid, "Attenuation must decrease monotonically with distance");

        assertEquals(0.0F, SingerMusicSoundInstance.computeDistanceVolume(SingerMusicSoundInstance.MAX_AUDIBLE_RANGE), 1e-6F);
        assertEquals(0.0F, SingerMusicSoundInstance.computeDistanceVolume(200.0), 1e-6F);
        assertEquals(0.0F, SingerMusicSoundInstance.computeDistanceVolume(Double.NaN), 1e-6F);
        assertEquals(0.0F, SingerMusicSoundInstance.computeDistanceVolume(-5.0), 1e-6F);

        // Per-disc buff ranges align audio cutoff tightly with actual buff radius
        assertEquals(24.0, SingerMusicSoundInstance.buffRangeForDisc(1), 1e-6);
        assertEquals(16.0, SingerMusicSoundInstance.buffRangeForDisc(2), 1e-6);
        assertEquals(4.0, SingerMusicSoundInstance.buffRangeForDisc(5), 1e-6);
        assertEquals(1.0F, SingerMusicSoundInstance.computeDistanceVolume(4.0, 4.0, 10.0), 1e-6F);
        assertEquals(0.0F, SingerMusicSoundInstance.computeDistanceVolume(10.0, 4.0, 10.0), 1e-6F);
    }

    @Test
    void singerAbilityCooldownLeaves60SecondsAfter60SecondSong() {
        assertEquals(1200, SingerPlayerComponent.MUSIC_DURATION);
        assertEquals(2400, SingerPlayerComponent.ABILITY_COOLDOWN);
        assertEquals(1200, SingerPlayerComponent.ABILITY_COOLDOWN - SingerPlayerComponent.MUSIC_DURATION);
        assertEquals(120 * 20, SingerPlayerComponent.SHARED_SHOP_COOLDOWN_TICKS);
    }
}
