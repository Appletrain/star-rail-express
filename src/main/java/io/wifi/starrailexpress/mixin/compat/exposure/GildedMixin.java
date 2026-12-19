// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.compat.exposure;

import io.github.mortuusars.exposure.util.supporter.Gilded;
import java.net.URI;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Gilded.class)
public abstract class GildedMixin {
    @Inject(method = "getUuidsUri", at = @At("TAIL"), order = 10000, cancellable = true)
    private void sre$disableRemoteLookup(CallbackInfoReturnable<URI> cir){
        cir.setReturnValue(null);
    }
}
