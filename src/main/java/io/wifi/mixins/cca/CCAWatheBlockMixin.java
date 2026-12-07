// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.mixins.cca;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.Collection;
import java.util.function.Consumer;
@Mixin(targets = "org.ladysnake.cca.internal.base.asm.StaticComponentPluginBase", remap = false)
public class CCAWatheBlockMixin {
    @Inject(method = "processInitializers", at = @At("HEAD"), cancellable = true, remap = false)
    private static void skipWathe(Collection<?> entrypoints, Consumer<?> consumer, CallbackInfo ci) {
        for (Object ep : entrypoints) {
            if (ep.getClass().getName().startsWith("dev.doctor4t.wathe.")) {
                ci.cancel();
                return;
            }
        }
    }
}
