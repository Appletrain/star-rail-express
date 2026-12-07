// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.modifier.hoarse;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import org.agmas.noellesroles.init.ModEffects;
public final class HoarseModifier {
    private HoarseModifier() {
    }
    private static final int VOICE_AMPLIFIER = 0;
    private static final int EFFECT_DURATION = 200;
    private static final int REFRESH_THRESHOLD = 40;
    public static void serverTick(ServerPlayer player) {
        MobEffectInstance current = player.getEffect(ModEffects.HEAVY_METAL_VOICE);
        if (current != null && current.getAmplifier() >= VOICE_AMPLIFIER && current.getDuration() > REFRESH_THRESHOLD) {
            return;
        }
        player.addEffect(new MobEffectInstance(
                ModEffects.HEAVY_METAL_VOICE, EFFECT_DURATION, VOICE_AMPLIFIER, false, false, false));
    }
}
