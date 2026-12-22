// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.voice.client;
import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.init.ModEffects;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
@Environment(EnvType.CLIENT)
public class BeepRobotVoiceClientReceiver {
    private static final int SAMPLE_RATE = 48000;
    private static final Map<UUID, Double> BEEP_PHASES = new ConcurrentHashMap<>();
    private static final Map<UUID, Double> ROBOT_PHASES = new ConcurrentHashMap<>();
    private static final Map<UUID, Double> ROBOT_LP = new ConcurrentHashMap<>();
    public static void register(EventRegistration r) {
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            BEEP_PHASES.clear();
            ROBOT_PHASES.clear();
            ROBOT_LP.clear();
        });
        r.registerEvent(ClientReceiveSoundEvent.EntitySound.class, BeepRobotVoiceClientReceiver::onSound);
        r.registerEvent(ClientReceiveSoundEvent.LocationalSound.class, BeepRobotVoiceClientReceiver::onSound);
        r.registerEvent(ClientReceiveSoundEvent.StaticSound.class, BeepRobotVoiceClientReceiver::onSound);
    }
    private static void onSound(ClientReceiveSoundEvent event) { process(event, event.getId()); }
    private static void process(ClientReceiveSoundEvent event, UUID speaker) {
        if (event.isCancelled()) { return; }
        short[] pcm = event.getRawAudio();
        if (pcm == null || pcm.length == 0 || speaker == null) { return; }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) { return; }
        Player player = mc.level.getPlayerByUUID(speaker);
        if (player == null) {
            BEEP_PHASES.remove(speaker);
            ROBOT_PHASES.remove(speaker);
            ROBOT_LP.remove(speaker);
            return;
        }
        int beepLevel = effectLevel(player, ModEffects.VOICE_BEEP);
        int robotLevel = effectLevel(player, ModEffects.VOICE_ROBOT);
        if (beepLevel > 0) {
            event.setRawAudio(beepTransform(pcm, speaker, beepLevel));
        } else if (robotLevel > 0) { event.setRawAudio(robotTransform(pcm, speaker, robotLevel)); }
    }
    private static int effectLevel(Player player, net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect) {
        net.minecraft.world.effect.MobEffectInstance inst = player.getEffect(effect);
        return inst == null ? 0 : inst.getAmplifier() + 1;
    }
    private static short[] beepTransform(short[] pcm, UUID speaker, int level) {
        double phase = BEEP_PHASES.getOrDefault(speaker, 0.0);
        double sum = 0.0;
        int zeroCrossings = 0;
        for (int i = 0; i < pcm.length; i++) {
            sum += (long) pcm[i] * pcm[i];
            if (i > 0 && ((pcm[i] >= 0 && pcm[i - 1] < 0) || (pcm[i] < 0 && pcm[i - 1] >= 0))) { zeroCrossings++; }
        }
        double rms = Math.sqrt(sum / pcm.length);
        double volumeFactor = Math.min(1.0, rms / 3000.0);
        double frameDuration = (double) pcm.length / SAMPLE_RATE;
        double targetFrequency = (zeroCrossings / frameDuration) / 2.0;
        double detune = 150.0 + (level - 1) * 40.0;
        double minFreq = 100.0;
        double maxFreq = 1000.0 + (level - 1) * 120.0;
        double amp = 0.15 * (1.0 + (level - 1) * 0.05);
        targetFrequency -= detune;
        if (targetFrequency < minFreq) targetFrequency = minFreq;
        if (targetFrequency > maxFreq) targetFrequency = maxFreq;
        double phaseStep = (2.0 * Math.PI * targetFrequency) / SAMPLE_RATE;
        for (int i = 0; i < pcm.length; i++) {
            double sine = Math.sin(phase);
            phase += phaseStep;
            if (phase > 2.0 * Math.PI) { phase -= 2.0 * Math.PI; }
            int sample = (int) (sine * Short.MAX_VALUE * Math.sqrt(volumeFactor) * amp);
            if (sample > Short.MAX_VALUE) sample = Short.MAX_VALUE;
            if (sample < Short.MIN_VALUE) sample = Short.MIN_VALUE;
            pcm[i] = (short) sample;
        }
        BEEP_PHASES.put(speaker, phase);
        return pcm;
    }
    private static short[] robotTransform(short[] pcm, UUID speaker, int level) {
        double phase = ROBOT_PHASES.getOrDefault(speaker, 0.0);
        double lp = ROBOT_LP.getOrDefault(speaker, 0.0);
        double carrierHz = 90.0 + (level - 1) * 25.0;
        double lpCoeff = 0.25 - (level - 1) * 0.03;
        if (lpCoeff < 0.08) lpCoeff = 0.08;
        double origFrac = 0.25 - (level - 1) * 0.03;
        if (origFrac < 0.05) origFrac = 0.05;
        double ringFrac = 1.0 - origFrac;
        final double RING_GAIN = 1.4;
        final double phaseStep = (2.0 * Math.PI * carrierHz) / SAMPLE_RATE;
        for (int i = 0; i < pcm.length; i++) {
            double carrier = Math.sin(phase);
            phase += phaseStep;
            if (phase > 2.0 * Math.PI) { phase -= 2.0 * Math.PI; }
            double ring = (double) pcm[i] * carrier;
            double blended = ringFrac * ring + origFrac * pcm[i];
            lp += lpCoeff * (blended - lp);
            int sample = (int) (lp * RING_GAIN);
            if (sample > Short.MAX_VALUE) sample = Short.MAX_VALUE;
            if (sample < Short.MIN_VALUE) sample = Short.MIN_VALUE;
            pcm[i] = (short) sample;
        }
        ROBOT_PHASES.put(speaker, phase);
        ROBOT_LP.put(speaker, lp);
        return pcm;
    }
}
