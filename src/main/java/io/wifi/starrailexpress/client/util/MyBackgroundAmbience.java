// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.util;

import io.wifi.starrailexpress.contract.client.HudVisibilityGate;
import dev.doctor4t.ratatouille.client.util.ambience.BackgroundAmbience;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
public class MyBackgroundAmbience extends BackgroundAmbience {
   private final PlayPredicate predicate;
   private final SoundFactory factory;
   private SoundInstance soundInstance;
   private static final java.util.Set<MyBackgroundAmbience> ACTIVE =
         java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

   public static void clearAll(SoundManager soundManager) {
      for (MyBackgroundAmbience ambience : ACTIVE) {
         if (ambience.soundInstance != null) soundManager.stop(ambience.soundInstance);
         ambience.soundInstance = null;
      }
      ACTIVE.clear();
   }
   public MyBackgroundAmbience(SoundEvent soundEvent, SoundSource soundCategory, PlayPredicate predicate, float volume,
         int fadeIn, int fadeOut) {
      super(soundEvent, predicate, fadeIn);
      this.factory = (player) -> new MyBackgroundAmbientLoop(player, soundEvent, soundCategory, volume, predicate, fadeIn,
            fadeOut);
      this.predicate = predicate;
   }
   public boolean tryStarting(LocalPlayer player, SoundManager soundManager) {
      if (HudVisibilityGate.suppressed(HudVisibilityGate.Layer.AMBIENCE)) {
         if (soundInstance != null) soundManager.stop(soundInstance);
         soundInstance = null;
         return false;
      }
      if (player == null || player.isRemoved() || !predicate.shouldPlay(player)) return false;
      if (soundInstance != null && soundManager.isActive(soundInstance)) {
         return false;
      } else {
         soundInstance = this.factory.create(player);
         ACTIVE.add(this);
         soundManager.play(soundInstance);
         return true;
      }
   }
}
