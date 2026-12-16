// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
import dev.doctor4t.ratatouille.client.util.ambience.AmbienceUtil;
import dev.doctor4t.ratatouille.client.util.ambience.BackgroundAmbience;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.util.MyBackgroundAmbience;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.NRSounds;
public class NoellesrolesClientAmbientSounds {
  public static void register() {
    AmbienceUtil.registerBackgroundAmbience(new BackgroundAmbience(NRSounds.A_MENG,
            player -> SREClient.gameComponent != null && org.agmas.noellesroles.client.ClientAmonState.finaleActive, 1));
    AmbienceUtil.registerBackgroundAmbience(new BackgroundAmbience(NRSounds.JESTER_AMBIENT, player ->
            SREClient.gameComponent != null
                    && SREClient.gameComponent.isRunning()
                    && SREClient.gameComponent.hasAudioFlag(SREGameWorldComponent.AUDIO_FLAG_JESTER_PSYCHO), 1));
    AmbienceUtil.registerBackgroundAmbience(new BackgroundAmbience(NRSounds.NYAN_CAT, player ->
            SREClient.gameComponent != null
                    && SREClient.gameComponent.isRunning()
                    && SREClient.gameComponent.hasAudioFlag(SREGameWorldComponent.AUDIO_FLAG_CAT_KILLER_PSYCHO), 1));
    AmbienceUtil.registerBackgroundAmbience(new MyBackgroundAmbience(NRSounds.MUSIC_CLOCK, SoundSource.MASTER, player -> {
              var client = Minecraft.getInstance();
              if (client == null || client.player == null)
                return false;
              if (client.player.hasEffect(ModEffects.OTHERWORLD_AURA))
                return true;
              return false;
            }, 0.8f, 10, 10));
    AmbienceUtil.registerBackgroundAmbience(new MyBackgroundAmbience(NRSounds.MANHUNT_CHASE, SoundSource.MASTER, player -> {
              if (SREClient.gameComponent == null || !SREClient.gameComponent.isRunning())
                return false;
              return org.agmas.noellesroles.game.roles.killer.dream.client.DreamClientHandler.isAnyDreamBerserk();
            }, 0.9f, 10, 20));
  }
}
