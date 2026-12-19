// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.compat.voicechat;

import de.maxhenkel.voicechat.voice.client.SoundManager;
import de.maxhenkel.voicechat.voice.client.speaker.ALSpeakerBase;
import io.wifi.starrailexpress.client.roles.RoleViewRules;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.openal.AL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ALSpeakerBase.class, remap = false)
public class OpenALListenerMixin {
    @Inject(
            method = "setPositionSync", at = @At(value = "INVOKE", target = "Lorg/lwjgl/openal/AL11;alListener3f(IFFF)V",
                    shift = At.Shift.AFTER), remap = false)
    private void sre$usePlayerAsOpenALListener(Vec3 soundPosition, float distance, CallbackInfo ci) {
        Vec3 listener = RoleViewRules.get().listener();
        if (listener == null) { return; }
        AL11.alListener3f(AL11.AL_POSITION, (float) listener.x, (float) listener.y, (float) listener.z);
        SoundManager.checkAlError();
    }
}
