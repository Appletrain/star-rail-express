// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;
import io.wifi.starrailexpress.client.roles.RoleViewRules;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.wifi.starrailexpress.client.audio.PositionalStereoSoundSupport;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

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

    @Inject(method = "play", at = @At("HEAD"), cancellable = true)
    private void sre$filterSound(SoundInstance sound, CallbackInfo ci) {
        if (RoleViewRules.get().blockSound(sound)) ci.cancel();
    }

    @ModifyExpressionValue(method = "updateSource", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Camera;getPosition()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 sre$listener(Vec3 original) {
        Vec3 listener = RoleViewRules.get().listener();
        return listener != null ? listener : original;
    }

    @Inject(method = "play", slice = @Slice(to = @At(value = "INVOKE:FIRST",
            target = "Ljava/util/concurrent/CompletableFuture;thenAccept(Ljava/util/function/Consumer;)Ljava/util/concurrent/CompletableFuture;",
            shift = At.Shift.AFTER)), at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;thenAccept(Ljava/util/function/Consumer;)Ljava/util/concurrent/CompletableFuture;",
            shift = At.Shift.AFTER))
    private void sre$onPlaySound(SoundInstance sound, CallbackInfo ci) {
        RoleViewRules.get().played(sound);
    }
}
