// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.voice.client;
import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.voice.HeliumBuzzPlayerComponent;
import org.agmas.noellesroles.voice.HeliumPitchShifter;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
@Environment(EnvType.CLIENT)
public class HeliumBuzzClientReceiver {
    private static final float RAMP_OUT_TICKS = 10.0F;
    private static final Map<UUID, HeliumPitchShifter> SHIFTERS = new ConcurrentHashMap<>();
    private static final float BASE_HELIUM_RATIO = 1.75F;
    public static void register(EventRegistration r) {
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, client) -> SHIFTERS.clear());
        r.registerEvent(ClientReceiveSoundEvent.EntitySound.class, HeliumBuzzClientReceiver::onReceiveEntity);
    }
    private static void onReceiveEntity(ClientReceiveSoundEvent.EntitySound event) {
        if (event.isCancelled()) { return; }
        short[] pcm = event.getRawAudio();
        if (pcm == null || pcm.length == 0) { return; }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) { return; }
        UUID speaker = event.getEntityId();
        if (speaker == null) { return; }
        Player player = mc.level.getPlayerByUUID(speaker);
        if (player == null) {
            SHIFTERS.remove(speaker);
            return;
        }
        HeliumBuzzPlayerComponent comp = ModComponents.HELIUM_BUZZ.getNullable(player);
        boolean hasHelium = comp != null && comp.isActive();
        if (!hasHelium) {
            SHIFTERS.remove(speaker);
            return;
        }
        float ratio = pitchRatioFor(comp);
        HeliumPitchShifter shifter = SHIFTERS.computeIfAbsent(speaker, k -> new HeliumPitchShifter());
        event.setRawAudio(shifter.process(pcm, ratio));
    }
    private static float pitchRatioFor(HeliumBuzzPlayerComponent comp) {
        int remaining = comp.getTicksRemaining();
        if (remaining >= (int) RAMP_OUT_TICKS) { return BASE_HELIUM_RATIO; }
        float ramp = Math.max(0.0F, remaining / RAMP_OUT_TICKS);
        return 1.0F + (BASE_HELIUM_RATIO - 1.0F) * ramp;
    }
}
