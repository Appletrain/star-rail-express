// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.voice;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.OpenALSoundEvent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.init.ModEffects;
import org.lwjgl.openal.AL11;
import org.lwjgl.openal.EXTEfx;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public class VoiceExtraEffectsPlugin implements VoicechatPlugin {
    private static final int SAMPLE_RATE = 48000;
    private static final int AL_FILTER_TYPE = 0x8001;
    private static final int AL_FILTER_LOWPASS = 0x0003;
    private static final int AL_FILTER_LOWPASS_GAINHF = 0x0002;
    private static final int AL_DIRECT_FILTER = 0x20005;
    private static final int AL_FILTER_NULL = 0;
    private static final int AL_EFFECT_TYPE = 0x8001;
    private static final int AL_EFFECT_REVERB = 0x0004;
    private static final int AL_EFFECTSLOT_EFFECT = 0x0001;
    private static final int AL_AUXILIARY_SEND_FILTER = 0x20006;
    private static final int AL_REVERB_DENSITY = 0x0001;
    private static final int AL_REVERB_DIFFUSION = 0x0002;
    private static final int AL_REVERB_GAIN = 0x0003;
    private static final int AL_REVERB_GAINHF = 0x0004;
    private static final int AL_REVERB_DECAY_TIME = 0x0005;
    private static final int AL_REVERB_DECAY_HFRATIO = 0x0006;
    private static final int AL_REVERB_REFLECTIONS_GAIN = 0x0007;
    private static final int AL_REVERB_REFLECTIONS_DELAY = 0x0008;
    private static final int AL_REVERB_LATE_REVERB_GAIN = 0x0009;
    private static final int AL_REVERB_LATE_REVERB_DELAY = 0x000A;
    private static final int AL_REVERB_AIR_ABSORPTION_GAINHF = 0x000B;
    private static final int AL_REVERB_ROOM_ROLLOFF_FACTOR = 0x000C;
    private static volatile boolean efxAvailable = true;
    private static final Map<UUID, Integer> LOWPASS_FILTERS = new ConcurrentHashMap<>();
    private static final int[][] SHARED_REVERB_SLOTS = new int[4][];
    private static final Map<UUID, HeliumPitchShifter> HELIUM_SHIFTERS = new ConcurrentHashMap<>();
    private static final Map<UUID, HeliumPitchShifter> SYNTH_SHIFTERS = new ConcurrentHashMap<>();
    private static final Map<UUID, Double> SYNTH_RATIO = new ConcurrentHashMap<>();
    private static final Map<UUID, ChorusState> CHORUS = new ConcurrentHashMap<>();
    private static final Map<UUID, Double> TREMOLO_PHASE = new ConcurrentHashMap<>();
    private static final Map<UUID, StutterState> STUTTER = new ConcurrentHashMap<>();
    private static final Map<UUID, ReverseState> REVERSE = new ConcurrentHashMap<>();
    @Override public String getPluginId() { return "noellesroles_voice_extra_effects"; }
    @Override public void initialize(VoicechatApi api) { VoicechatPlugin.super.initialize(api); }
    @Override public void registerEvents(EventRegistration registration) {
        if (FabricLoader.getInstance().getEnvironmentType() != EnvType.CLIENT) return;
        registerClientEvents(registration);
    }
    @Environment(EnvType.CLIENT)
    private void registerClientEvents(EventRegistration registration) {
        registration.registerEvent(OpenALSoundEvent.Post.class, this::onOpenALSound);
        registration.registerEvent(ClientReceiveSoundEvent.EntitySound.class, this::onClientSound);
        registration.registerEvent(ClientReceiveSoundEvent.LocationalSound.class, this::onClientSound);
        registration.registerEvent(ClientReceiveSoundEvent.StaticSound.class, this::onClientSound);
    }
    @Environment(EnvType.CLIENT)
    private void onOpenALSound(OpenALSoundEvent.Post event) {
        UUID speaker = event.getChannelId();
        if (speaker == null) return;
        int source = event.getSource();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Player player = mc.level.getPlayerByUUID(speaker);
        if (player == null) {
            cleanupSpeaker(speaker);
            return;
        }
        int helmet = ModEffects.getVoiceHelmetLevel(player);
        int underwater = ModEffects.getVoiceUnderwaterLevel(player);
        int reverb = ModEffects.getVoiceReverbLevel(player);
        applyLowPassGain(source, speaker, helmet, underwater);
        applyReverb(source, reverb);
    }
    @Environment(EnvType.CLIENT)
    private static void applyLowPassGain(int source, UUID speaker, int helmet, int underwater) {
        if (helmet <= 0 && underwater <= 0) {
            try {
                AL11.alSourcei(source, AL_DIRECT_FILTER, AL_FILTER_NULL);
            } catch (Throwable ignored) {}
            return;
        }
        if (!efxAvailable) { return; }
        try {
            int filter = LOWPASS_FILTERS.computeIfAbsent(speaker, k -> EXTEfx.alGenFilters());
            float hf = 1.0f;
            if (helmet > 0) hf = Math.min(hf, 0.5f - (helmet - 1) * 0.05f);
            if (underwater > 0) hf = Math.min(hf, 0.6f - (underwater - 1) * 0.075f);
            EXTEfx.alFilteri(filter, AL_FILTER_TYPE, AL_FILTER_LOWPASS);
            EXTEfx.alFilterf(filter, AL_FILTER_LOWPASS_GAINHF, hf);
            AL11.alSourcei(source, AL_DIRECT_FILTER, filter);
        } catch (Throwable t) { efxAvailable = false; }
    }
    @Environment(EnvType.CLIENT)
    private static synchronized void applyReverb(int source, int reverb) {
        if (reverb <= 0) {
            try { AL11.alSource3i(source, AL_AUXILIARY_SEND_FILTER, AL_FILTER_NULL, 1, 0); } catch (Throwable ignored) {}
            return;
        }
        if (!efxAvailable) return;
        int tier = Math.min(reverb, 3);
        try {
            int[] res = SHARED_REVERB_SLOTS[tier];
            if (res == null) SHARED_REVERB_SLOTS[tier] = res = createReverbEffect(tier);
            AL11.alSource3i(source, AL_AUXILIARY_SEND_FILTER, res[0], 1, 0);
        } catch (Throwable t) { efxAvailable = false; }
    }
    @Environment(EnvType.CLIENT)
    private static int[] createReverbEffect(int reverb) {
        int slot = EXTEfx.alGenAuxiliaryEffectSlots(), effect = EXTEfx.alGenEffects();
        EXTEfx.alEffecti(effect, AL_EFFECT_TYPE, AL_EFFECT_REVERB);
        EXTEfx.alEffectf(effect, AL_REVERB_DENSITY, Math.min(1.0f, 0.4f + reverb * 0.12f));
        EXTEfx.alEffectf(effect, AL_REVERB_DIFFUSION, Math.min(1.0f, 0.5f + reverb * 0.1f));
        EXTEfx.alEffectf(effect, AL_REVERB_GAIN, Math.min(1.0f, 0.25f + reverb * 0.05f));
        EXTEfx.alEffectf(effect, AL_REVERB_GAINHF, 0.6f);
        EXTEfx.alEffectf(effect, AL_REVERB_DECAY_TIME, 0.4f + reverb * 0.25f);
        EXTEfx.alEffectf(effect, AL_REVERB_DECAY_HFRATIO, 0.6f);
        EXTEfx.alEffectf(effect, AL_REVERB_REFLECTIONS_GAIN, 0.1f + reverb * 0.03f);
        EXTEfx.alEffectf(effect, AL_REVERB_REFLECTIONS_DELAY, 0.02f);
        EXTEfx.alEffectf(effect, AL_REVERB_LATE_REVERB_GAIN, 0.2f + reverb * 0.05f);
        EXTEfx.alEffectf(effect, AL_REVERB_LATE_REVERB_DELAY, 0.03f + reverb * 0.01f);
        EXTEfx.alEffectf(effect, AL_REVERB_AIR_ABSORPTION_GAINHF, 0.99f);
        EXTEfx.alEffectf(effect, AL_REVERB_ROOM_ROLLOFF_FACTOR, 0.0f);
        EXTEfx.alAuxiliaryEffectSloti(slot, AL_EFFECTSLOT_EFFECT, effect);
        return new int[] { slot, effect };
    }
    @Environment(EnvType.CLIENT)
    private void onClientSound(ClientReceiveSoundEvent event) {
        if (event.isCancelled()) return;
        short[] pcm = event.getRawAudio();
        if (pcm == null || pcm.length == 0) return;
        UUID speaker = event.getId();
        if (speaker == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Player player = mc.level.getPlayerByUUID(speaker);
        if (player == null) {
            cleanupSpeaker(speaker);
            return;
        }
        int synth = ModEffects.getVoiceSynthLevel(player);
        int dist = ModEffects.getVoiceDistortionLevel(player);
        int chorus = ModEffects.getVoiceChorusLevel(player);
        int trem = ModEffects.getVoiceTremoloLevel(player);
        int stut = ModEffects.getVoiceStutterLevel(player);
        int rev = ModEffects.getVoiceReverseLevel(player);
        int helium = ModEffects.getVoiceHeliumLevel(player);
        int underwater = ModEffects.getVoiceUnderwaterLevel(player);
        if (underwater > 0) pcm = underwaterTransform(pcm, underwater);
        if (helium > 0) pcm = heliumTransform(pcm, speaker, helium);
        if (rev > 0) pcm = reverseTransform(pcm, speaker, rev);
        if (synth > 0) pcm = synthTransform(pcm, speaker, synth);
        if (chorus > 0) pcm = chorusTransform(pcm, speaker, chorus);
        if (dist > 0) pcm = distortionTransform(pcm, speaker, dist);
        if (trem > 0) pcm = tremoloTransform(pcm, speaker, trem);
        if (stut > 0) pcm = stutterTransform(pcm, speaker, stut);
        event.setRawAudio(pcm);
    }
    private static short[] synthTransform(short[] pcm, UUID speaker, int level) {
        double f0 = detectPitch(pcm);
        double ratio = 1.0;
        if (f0 >= 70.0 && f0 <= 1200.0) {
            double note = Math.round(12.0 * Math.log(f0 / 440.0) / Math.log(2.0));
            double snapped = 440.0 * Math.pow(2.0, note / 12.0);
            ratio = snapped / f0;
        }
        ratio = Math.max(0.5, Math.min(2.0, ratio));
        double transpose = Math.pow(2.0, (level - 1) * 2.0 / 12.0);
        ratio = Math.max(0.5, Math.min(2.0, ratio * transpose));
        double prev = SYNTH_RATIO.getOrDefault(speaker, 1.0);
        double smoothed = prev + 0.3 * (ratio - prev);
        SYNTH_RATIO.put(speaker, smoothed);
        HeliumPitchShifter shifter = SYNTH_SHIFTERS.computeIfAbsent(speaker, k -> new HeliumPitchShifter());
        return shifter.process(pcm, (float) smoothed);
    }
    private static short[] underwaterTransform(short[] pcm, int level) {
        float gain = Math.max(0.4f, 0.7f - (level - 1) * 0.06f);
        for (int i = 0; i < pcm.length; i++) { pcm[i] = clamp(pcm[i] * gain); }
        return pcm;
    }
    private static short[] heliumTransform(short[] pcm, UUID speaker, int level) {
        float ratio = (float) Math.min(2.5, 1.3 + (level - 1) * 0.25);
        HeliumPitchShifter shifter = HELIUM_SHIFTERS.computeIfAbsent(speaker, k -> new HeliumPitchShifter());
        return shifter.process(pcm, ratio);
    }
    private static short[] distortionTransform(short[] pcm, UUID speaker, int level) {
        double drive = 2.5 + (level - 1) * 0.9;
        for (int i = 0; i < pcm.length; i++) {
            double s = ((double) pcm[i]) * drive / 32767.0;
            s = Math.tanh(s);
            pcm[i] = clamp(s * 32767.0);
        }
        return pcm;
    }
    private static short[] chorusTransform(short[] pcm, UUID speaker, int level) {
        ChorusState st = CHORUS.computeIfAbsent(speaker, k -> new ChorusState());
        int baseDelay = (int) (0.018 * SAMPLE_RATE);
        int depth = (int) ((2.0 + level) * 0.001 * SAMPLE_RATE);
        double lfoRate = 0.5 + level * 0.1;
        double wet = Math.min(0.8, 0.4 + level * 0.05);
        for (int i = 0; i < pcm.length; i++) {
            double lfo = Math.sin(st.phase);
            st.phase += 2.0 * Math.PI * lfoRate / SAMPLE_RATE;
            int d = baseDelay + (int) (depth * lfo);
            if (d < 1) d = 1;
            if (d >= st.buf.length) d = st.buf.length - 1;
            int readPos = (st.bufPos - d + st.buf.length) % st.buf.length;
            float delayed = st.buf[readPos];
            float s = pcm[i];
            float out = (float) ((1.0 - wet) * s + wet * delayed);
            st.buf[st.bufPos] = s;
            st.bufPos = (st.bufPos + 1) % st.buf.length;
            pcm[i] = clamp(out);
        }
        return pcm;
    }
    private static short[] tremoloTransform(short[] pcm, UUID speaker, int level) {
        double phase = TREMOLO_PHASE.getOrDefault(speaker, 0.0);
        double rate = 4.0 + level * 1.5;
        double depth = Math.min(0.9, 0.3 + level * 0.12);
        for (int i = 0; i < pcm.length; i++) {
            double factor = 1.0 - depth * (0.5 - 0.5 * Math.sin(phase));
            phase += 2.0 * Math.PI * rate / SAMPLE_RATE;
            pcm[i] = clamp(pcm[i] * factor);
        }
        TREMOLO_PHASE.put(speaker, phase);
        return pcm;
    }
    private static short[] stutterTransform(short[] pcm, UUID speaker, int level) {
        StutterState st = STUTTER.computeIfAbsent(speaker, k -> new StutterState((int) (0.04 * SAMPLE_RATE)));
        short[] out = new short[pcm.length];
        for (int i = 0; i < pcm.length; i++) {
            if (st.repeatLeft > 0) {
                out[i] = st.chunk[st.rIdx++];
                if (st.rIdx >= st.size) {
                    st.rIdx = 0;
                    st.repeatLeft--;
                }
            } else {
                st.chunk[st.wIdx++] = pcm[i];
                out[i] = pcm[i];
                if (st.wIdx >= st.size) {
                st.wIdx = 0;
                st.rIdx = 0;
                st.repeatLeft = level;
                }
            }
        }
        return out;
    }
    private static short[] reverseTransform(short[] pcm, UUID speaker, int level) {
        ReverseState st = getReverseState(speaker, level);
        short[] out = new short[pcm.length];
        int outPos = 0;
        if (st.ready) {
            while (st.outPos < st.outBuf.length && outPos < pcm.length) { out[outPos++] = st.outBuf[st.outPos++]; }
            if (st.outPos >= st.outBuf.length) st.ready = false;
        }
        for (int i = outPos; i < pcm.length; i++) {
            st.inBuf[st.inLen++] = pcm[i];
            if (st.inLen >= st.inBuf.length) {
                for (int k = 0; k < st.inBuf.length; k++) { st.outBuf[k] = st.inBuf[st.inBuf.length - 1 - k]; }
                st.outPos = 0;
                st.inLen = 0;
                st.ready = true;
                while (st.outPos < st.outBuf.length && outPos < pcm.length) { out[outPos++] = st.outBuf[st.outPos++]; }
                if (st.outPos >= st.outBuf.length) st.ready = false;
            }
        }
        return out;
    }
    private static double detectPitch(short[] pcm) {
        int n = Math.min(pcm.length, 1600);
        double sum = 0.0;
        for (int i = 0; i < n; i++) sum += (long) pcm[i] * pcm[i];
        double rms = Math.sqrt(sum / n);
        if (rms < 500.0) return 0.0;
        int minLag = 50;
        int maxLag = Math.min(700, n - 1);
        double best = -1.0;
        int bestLag = 0;
        for (int lag = minLag; lag <= maxLag; lag++) {
            long s = 0;
            for (int i = 0; i + lag < n; i++) s += (long) pcm[i] * pcm[i + lag];
            if (s > best) {
                best = s;
                bestLag = lag;
            }
        }
        if (bestLag <= 0) return 0.0;
        return SAMPLE_RATE / (double) bestLag;
    }
    private static short clamp(double v) {
        if (v > 32767.0) return Short.MAX_VALUE;
        if (v < -32768.0) return Short.MIN_VALUE;
        return (short) Math.round(v);
    }
    @Environment(EnvType.CLIENT)
    private static void cleanupSpeaker(UUID speaker) {
        HELIUM_SHIFTERS.remove(speaker); SYNTH_SHIFTERS.remove(speaker); SYNTH_RATIO.remove(speaker);
        CHORUS.remove(speaker); TREMOLO_PHASE.remove(speaker); STUTTER.remove(speaker); REVERSE.remove(speaker);
        Integer f = LOWPASS_FILTERS.remove(speaker);
        if (f != null) { try { EXTEfx.alDeleteFilters(f); } catch (Throwable ignored) {} }
    }
    public static synchronized void cleanupAll() {
        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT) cleanupOpenAL();
        LOWPASS_FILTERS.clear(); HELIUM_SHIFTERS.clear(); SYNTH_SHIFTERS.clear(); SYNTH_RATIO.clear();
        CHORUS.clear(); TREMOLO_PHASE.clear(); STUTTER.clear(); REVERSE.clear();
        efxAvailable = true;
    }
    @Environment(EnvType.CLIENT)
    private static void cleanupOpenAL() {
        for (Integer f : LOWPASS_FILTERS.values()) { try { EXTEfx.alDeleteFilters(f); } catch (Throwable ignored) {} }
        for (int i = 0; i < SHARED_REVERB_SLOTS.length; i++) {
            int[] r = SHARED_REVERB_SLOTS[i]; SHARED_REVERB_SLOTS[i] = null;
            if (r != null) { try { EXTEfx.alDeleteAuxiliaryEffectSlots(r[0]); EXTEfx.alDeleteEffects(r[1]); } catch (Throwable ignored) {} }
        }
    }
    private static final class ChorusState {
        final float[] buf = new float[2048];
        int bufPos = 0;
        double phase = 0.0;
    }
    private static final class StutterState {
        final short[] chunk;
        final int size;
        int wIdx = 0;
        int rIdx = 0;
        int repeatLeft = 0;
        StutterState(int size) {
            this.size = size;
            this.chunk = new short[size];
        }
    }
    private static final class ReverseState {
        final int blockSize;
        final short[] inBuf;
        final short[] outBuf;
        int inLen = 0;
        int outPos = 0;
        boolean ready = false;
        ReverseState(int blockSize) {
            this.blockSize = blockSize;
            this.inBuf = new short[blockSize];
            this.outBuf = new short[blockSize];
        }
    }
    private static ReverseState getReverseState(UUID speaker, int level) {
        int blockSize = 2400 * level;
        ReverseState st = REVERSE.get(speaker);
        if (st == null || st.blockSize != blockSize) {
            st = new ReverseState(blockSize);
            REVERSE.put(speaker, st);
        }
        return st;
    }
}
