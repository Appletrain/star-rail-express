// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.mixins.cca;
import org.ladysnake.cca.api.v3.entity.EntityComponentFactoryRegistry;
import org.ladysnake.cca.api.v3.scoreboard.ScoreboardComponentFactoryRegistry;
import org.ladysnake.cca.api.v3.world.WorldComponentFactoryRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(targets = "dev.doctor4t.wathe.cca.WatheComponents", remap = false)
public class ModComponentBlocker {
    @Inject(method = "registerWorldComponentFactories", at = @At("HEAD"), cancellable = true, remap = false)
    private void sre$blockregisterWorldComponentFactories(WorldComponentFactoryRegistry registry, CallbackInfo ci) {
        ci.cancel();
    }
    @Inject(method = "registerEntityComponentFactories", at = @At("HEAD"), cancellable = true, remap = false)
    private void sre$blockregisterEntityComponentFactories(EntityComponentFactoryRegistry registry, CallbackInfo ci) {
        ci.cancel();
    }
    @Inject(method = "registerScoreboardComponentFactories", at = @At("HEAD"), cancellable = true, remap = false)
    private void sre$blockregisterScoreboardComponentFactories(ScoreboardComponentFactoryRegistry registry, CallbackInfo ci) {
        ci.cancel();
    }
}
