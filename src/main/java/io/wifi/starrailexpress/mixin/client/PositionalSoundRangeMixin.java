// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.wifi.starrailexpress.client.audio.PositionalStereoSoundSupport;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SoundEngine.class)
public abstract class PositionalSoundRangeMixin {

    @ModifyExpressionValue(
            method = "play",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/resources/sounds/SoundInstance;getVolume()F"
            )
    )
    private float sre$clampPositionalGunAndPartyVolume(float originalVolume, SoundInstance soundInstance) {
        if (soundInstance == null) {
            return originalVolume;
        }
        return PositionalStereoSoundSupport.clampPositionalVolume(
                soundInstance.getLocation(),
                originalVolume,
                soundInstance.getAttenuation(),
                soundInstance.isRelative()
        );
    }
}
