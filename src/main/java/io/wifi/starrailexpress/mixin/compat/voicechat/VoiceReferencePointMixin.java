// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.compat.voicechat;

import de.maxhenkel.voicechat.integration.freecam.FreecamUtil;
import io.wifi.starrailexpress.client.roles.RoleViewRules;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = FreecamUtil.class, remap = false)
public class VoiceReferencePointMixin {
    @Inject(method = "getReferencePoint", at = @At("HEAD"), cancellable = true, remap = false)
    private static void sre$usePlayerAsVoiceReference(CallbackInfoReturnable<Vec3> cir) {
        Vec3 listener = RoleViewRules.get().listener();
        if (listener != null) { cir.setReturnValue(listener); }
    }
}
