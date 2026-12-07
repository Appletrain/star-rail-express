// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.mixins.client;
import dev.doctor4t.wathe.client.WatheClient;
import io.wifi.starrailexpress.SRE;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(WatheClient.class)
public class BlockWatheClient {
    @Inject(method = "<clinit>", at = @At("HEAD"), cancellable = true)
    private static void cancelInit(CallbackInfo ci) { ci.cancel(); }
    @Overwrite(remap = false)
    public void onInitializeClient() { SRE.LOGGER.info("Block WATHE CLIENT!!!"); }
}
