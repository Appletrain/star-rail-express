// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.mixins.cca;
import com.google.gson.JsonElement;
import dev.upcraft.datasync.web.HttpUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.net.URI;
import java.util.function.UnaryOperator;
@Mixin(value = HttpUtil.class, remap = false)
public class CCAHttpBlocker {
    @Inject(method = "postJsonRequest", at = @At("HEAD"), cancellable = true)
    private static void blockPostJsonRequest(URI uri, JsonElement json,
            UnaryOperator<java.net.http.HttpRequest.Builder> extraProperties, CallbackInfo ci) { ci.cancel(); }
    @Inject(method = "postJson", at = @At("HEAD"), cancellable = true)
    private static void blockPostJson(URI uri, JsonElement json, CallbackInfoReturnable<JsonElement> cir) {
        cir.setReturnValue(new com.google.gson.JsonObject());
    }
    @Inject(method = "makeJsonRequest", at = @At("HEAD"), cancellable = true)
    private static void blockMakeJsonRequest(java.net.http.HttpRequest.Builder requestBuilder,
            CallbackInfoReturnable<JsonElement> cir) { cir.setReturnValue(null); }
}
