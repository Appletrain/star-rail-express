// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.voice;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.OpenALSoundEvent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.ClientEmbalmerState;
import org.agmas.noellesroles.init.ModEffects;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.lwjgl.openal.EXTEfx;
import java.util.UUID;
public class VoiceEffectsOpenALPlugin implements VoicechatPlugin {
    @Override public String getPluginId() { return "noellesroles_voice_effects_openal"; }
    @Override public void registerEvents(EventRegistration registration) {
        if (FabricLoader.getInstance().getEnvironmentType() != EnvType.CLIENT) return;
        ClientAudio.register(registration);
    }
    @Override public void initialize(VoicechatApi api) { VoicechatPlugin.super.initialize(api); }
    public static void cleanupAll() {
        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT) ClientAudio.cleanupAll();
    }
    @Environment(EnvType.CLIENT)
    private static final class ClientAudio {
        private static final int AL_EFFECT_ECHO = 0x0003, AL_EFFECT_TYPE = 0x8001, AL_EFFECTSLOT_EFFECT = 0x0001;
        private static final int AL_ECHO_DELAY = 0x0001, AL_ECHO_LRDELAY = 0x0002, AL_ECHO_DAMPING = 0x0003;
        private static final int AL_ECHO_FEEDBACK = 0x0004, AL_ECHO_SPREAD = 0x0005, AL_AUXILIARY_SEND_FILTER = 0x20006;
        private static final int[][] SHARED_ECHO_SLOTS = new int[4][];
        private static volatile boolean efxAvailable = true;
        static void register(EventRegistration r) { r.registerEvent(OpenALSoundEvent.Post.class, ClientAudio::onOpenALSound); }
        private static void onOpenALSound(OpenALSoundEvent.Post event) {
            UUID speakerId = event.getChannelId();
            if (speakerId == null) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            float embalmerPitch = ClientEmbalmerState.pitch(speakerId), heavyMetalRatio = 1.0F;
            int echoCount = 0;
            Player player = mc.level.getPlayerByUUID(speakerId);
            if (player != null) {
                if (player.hasEffect(ModEffects.HEAVY_METAL_VOICE)) heavyMetalRatio = ModEffects.getHeavyMetalPitchRatio(player);
                echoCount = ModEffects.getVoiceEchoCount(player);
            }
            try { AL10.alSourcef(event.getSource(), AL10.AL_PITCH, Mth.clamp(embalmerPitch * heavyMetalRatio, 0.4F, 2.0F)); } catch (Throwable ignored) {}
            applyEchoEFX(event.getSource(), echoCount);
        }
        private static synchronized void applyEchoEFX(int source, int echoCount) {
            if (echoCount <= 0) {
                try { AL11.alSource3i(source, AL_AUXILIARY_SEND_FILTER, 0, 0, 0); } catch (Throwable ignored) {}
                return;
            }
            if (!efxAvailable) return;
            int tier = Math.min(echoCount, 3);
            try {
                int[] res = SHARED_ECHO_SLOTS[tier];
                if (res == null) SHARED_ECHO_SLOTS[tier] = res = createEchoEffect(tier);
                AL11.alSource3i(source, AL_AUXILIARY_SEND_FILTER, res[0], 0, 0);
            } catch (Throwable e) { efxAvailable = false; }
        }
        private static int[] createEchoEffect(int echoCount) {
            int slot = EXTEfx.alGenAuxiliaryEffectSlots(), effect = EXTEfx.alGenEffects();
            EXTEfx.alEffecti(effect, AL_EFFECT_TYPE, AL_EFFECT_ECHO);
            EXTEfx.alEffectf(effect, AL_ECHO_DELAY, 0.04f);
            EXTEfx.alEffectf(effect, AL_ECHO_LRDELAY, 0.1f);
            EXTEfx.alEffectf(effect, AL_ECHO_DAMPING, 0.5f);
            EXTEfx.alEffectf(effect, AL_ECHO_FEEDBACK, Math.min(0.25f * echoCount, 0.75f));
            EXTEfx.alEffectf(effect, AL_ECHO_SPREAD, -1.0f);
            EXTEfx.alAuxiliaryEffectSloti(slot, AL_EFFECTSLOT_EFFECT, effect);
            return new int[] { slot, effect };
        }
        static synchronized void cleanupAll() {
            for (int i = 0; i < SHARED_ECHO_SLOTS.length; i++) {
                int[] res = SHARED_ECHO_SLOTS[i];
                SHARED_ECHO_SLOTS[i] = null;
                if (res != null) {
                    try { EXTEfx.alDeleteAuxiliaryEffectSlots(res[0]); EXTEfx.alDeleteEffects(res[1]); } catch (Throwable ignored) {}
                }
            }
            efxAvailable = true;
        }
    }
}
