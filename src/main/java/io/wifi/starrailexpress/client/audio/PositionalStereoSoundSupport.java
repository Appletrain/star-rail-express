// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.audio;

import com.mojang.blaze3d.audio.SoundBuffer;
import io.wifi.starrailexpress.mixin.client.SoundBufferAccessor;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;

import javax.sound.sampled.AudioFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Set;

/**
 * Ensures stereo positional gameplay sound assets (gunshots and party skill audio) are downmixed
 * to 1-channel mono so OpenAL applies real 3D directional panning and linear distance attenuation,
 * and caps overly large legacy broadcast volumes from upstream/downstream callers.
 */
@Environment(EnvType.CLIENT)
public final class PositionalStereoSoundSupport {
    public static final float MAX_REVOLVER_VOLUME = 2.2F;
    public static final float MAX_SNIPER_VOLUME = 3.5F;
    public static final float MAX_PARTY_SKILL_VOLUME = 1.2F;

    private static final Set<String> POSITIONAL_STEREO_SOUND_PATHS = Set.of(
            "wathe:sounds/item/revolver_shoot.ogg",
            "starrailexpress:sounds/item/sniper_rifle_shoot.ogg",
            "noellesroles:sounds/shotgun_fire.ogg",
            "noellesroles:sounds/party_skill.ogg",
            "cheeserolepack:sounds/rpg7_shoot.ogg"
    );

    private static final Set<String> REVOLVER_EVENT_IDS = Set.of(
            "starrailexpress:item.revolver.shoot",
            "wathe:item.revolver.shoot",
            "trainmurdermystery:item.revolver.shoot"
    );

    private static final Set<String> SNIPER_EVENT_IDS = Set.of(
            "starrailexpress:item.sniper_rifle.shoot",
            "wathe:item.sniper_rifle.shoot",
            "trainmurdermystery:item.sniper_rifle.shoot"
    );

    private static final Set<String> PARTY_SKILL_EVENT_IDS = Set.of(
            "noellesroles:noellesroles.party_skill"
    );

    private PositionalStereoSoundSupport() {}

    public static boolean shouldDownmixToMono(ResourceLocation soundFileLocation) {
        return soundFileLocation != null && POSITIONAL_STEREO_SOUND_PATHS.contains(soundFileLocation.toString());
    }

    public static float clampPositionalVolume(
            ResourceLocation soundEventId,
            float rawVolume,
            SoundInstance.Attenuation attenuation,
            boolean relative
    ) {
        if (soundEventId == null || relative || attenuation != SoundInstance.Attenuation.LINEAR) {
            return rawVolume;
        }
        String id = soundEventId.toString();
        if (REVOLVER_EVENT_IDS.contains(id)) {
            return Math.min(rawVolume, MAX_REVOLVER_VOLUME);
        }
        if (SNIPER_EVENT_IDS.contains(id)) {
            return Math.min(rawVolume, MAX_SNIPER_VOLUME);
        }
        if (PARTY_SKILL_EVENT_IDS.contains(id)) {
            return Math.min(rawVolume, MAX_PARTY_SKILL_VOLUME);
        }
        return rawVolume;
    }

    public static SoundBuffer downmixToMonoIfStereo(SoundBuffer buffer) {
        if (buffer == null) {
            return null;
        }
        SoundBufferAccessor accessor = (SoundBufferAccessor) buffer;
        AudioFormat format = accessor.sre$getFormat();
        ByteBuffer data = accessor.sre$getData();
        if (format == null || data == null || format.getChannels() != 2 || format.getSampleSizeInBits() != 16) {
            return buffer;
        }
        ByteBuffer monoData = downmixStereo16BitPcmToMono(data, format.isBigEndian());
        AudioFormat monoFormat = new AudioFormat(
                format.getEncoding(),
                format.getSampleRate(),
                16,
                1,
                2,
                format.getFrameRate(),
                format.isBigEndian()
        );
        return new SoundBuffer(monoData, monoFormat);
    }

    /**
     * Converts interleaved 2-channel signed 16-bit PCM into a direct 1-channel mono buffer
     * suitable for {@code AL10.alBufferData}.
     */
    public static ByteBuffer downmixStereo16BitPcmToMono(ByteBuffer stereo, boolean bigEndian) {
        ByteBuffer src = stereo.duplicate().order(bigEndian ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN);
        int frameCount = src.remaining() / 4;
        ByteBuffer mono = ByteBuffer.allocateDirect(frameCount * 2)
                .order(bigEndian ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < frameCount; i++) {
            int left = src.getShort();
            int right = src.getShort();
            short mixed = (short) ((left + right) >> 1);
            mono.putShort(mixed);
        }
        mono.flip();
        return mono;
    }
}
