// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.voice;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import org.agmas.noellesroles.init.ModEffects;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
public final class VoiceEffectSync {
    private VoiceEffectSync() {
    }
    private static final int REFRESH_INTERVAL = 10;
    private static final int SYNC_DURATION = 40;
    private static final Holder<MobEffect>[] SYNCED_EFFECTS = effects();
    @SuppressWarnings("unchecked")
    private static Holder<MobEffect>[] effects() {
        return new Holder[] { ModEffects.HEAVY_METAL_VOICE, ModEffects.VOICE_ECHO, ModEffects.VOICE_BEEP, ModEffects.VOICE_ROBOT,
                ModEffects.VOICE_HELMET, ModEffects.VOICE_UNDERWATER, ModEffects.VOICE_REVERB, ModEffects.VOICE_SYNTH,
                ModEffects.VOICE_DISTORTION, ModEffects.VOICE_CHORUS, ModEffects.VOICE_TREMOLO, ModEffects.VOICE_STUTTER,
                ModEffects.VOICE_REVERSE, ModEffects.VOICE_HELIUM };
    }
    private static final Map<UUID, Integer> LAST_STATE = new HashMap<>();
    public static void init() { ServerTickEvents.END_SERVER_TICK.register(VoiceEffectSync::onServerTick); }
    private static void onServerTick(MinecraftServer server) {
        if (server.overworld().getGameTime() % REFRESH_INTERVAL != 0) { return; }
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) {
            if (!LAST_STATE.isEmpty()) LAST_STATE.clear();
            return;
        }
        for (ServerPlayer speaker : players) {
            int prevMask = LAST_STATE.getOrDefault(speaker.getUUID(), 0);
            int mask = 0;
            for (int i = 0; i < SYNCED_EFFECTS.length; i++) {
                Holder<MobEffect> effect = SYNCED_EFFECTS[i];
                MobEffectInstance instance = speaker.getEffect(effect);
                boolean had = (prevMask & (1 << i)) != 0;
                if (instance != null) {
                    mask |= (1 << i);
                    MobEffectInstance hidden = new MobEffectInstance(
                            effect, SYNC_DURATION, instance.getAmplifier(), false, false, false);
                    ClientboundUpdateMobEffectPacket update =
                            new ClientboundUpdateMobEffectPacket(speaker.getId(), hidden, false);
                    broadcastExcept(players, speaker, update);
                } else if (had) {
                    ClientboundRemoveMobEffectPacket remove =
                            new ClientboundRemoveMobEffectPacket(speaker.getId(), effect);
                    broadcastExcept(players, speaker, remove);
                }
            }
            if (mask == 0) {
                LAST_STATE.remove(speaker.getUUID());
            } else { LAST_STATE.put(speaker.getUUID(), mask); }
        }
    }
    private static void broadcastExcept(List<ServerPlayer> players, ServerPlayer except,
                                        net.minecraft.network.protocol.Packet<?> packet) {
        for (ServerPlayer receiver : players) {
            if (receiver == except) continue;
            receiver.connection.send(packet);
        }
    }
}
