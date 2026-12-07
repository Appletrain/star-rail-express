// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.mixins.client.cca;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.bawnorton.mixinsquared.TargetHandler;
import io.wifi.utils.cca.CCAManagerClient;
@Mixin(value = net.minecraft.client.multiplayer.ClientLevel.class, priority = 1500)
public class MixinClientWorldMixin {
    @TargetHandler(mixin = "org.ladysnake.cca.mixin.entity.client.MixinClientWorld",
            name = "tick", prefix = "handler")
    @Inject(method = "@MixinSquared:Handler", at = @At("HEAD"), cancellable = true)
    private void tickConditional(Entity entity, CallbackInfo originalCi, CallbackInfo ci) {
        if (CCAManagerClient.shouldBlockEntityCCAClientTick(entity)) { ci.cancel(); }
    }
    @TargetHandler(mixin = "org.ladysnake.cca.mixin.entity.client.MixinClientWorld",
            name = "tickRiding", prefix = "handler"
    )
    @Inject(method = "@MixinSquared:Handler",
            at = @At("HEAD"), cancellable = true)
    private void tickRidingConditional(Entity vehicle, Entity passenger,  CallbackInfo originalCi, CallbackInfo ci) {
        if (CCAManagerClient.shouldBlockEntityCCAClientTick(passenger)) { ci.cancel(); }
    }
}
