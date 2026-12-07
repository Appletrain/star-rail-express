// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.mixins.cca;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.bawnorton.mixinsquared.TargetHandler;
import io.wifi.utils.cca.CCAManager;
@Mixin(value = net.minecraft.server.level.ServerLevel.class, priority = 1500)
public class MixinServerWorldMixin {
    @TargetHandler(mixin = "org.ladysnake.cca.mixin.entity.common.MixinServerWorld",
            name = "tick", prefix = "handler")
    @Inject(method = "@MixinSquared:Handler", at = @At("HEAD"), cancellable = true)
    private void tickConditional(Entity entity, CallbackInfo originalCi, CallbackInfo ci) {
        if (CCAManager.shouldBlockEntityCCAServerTick(entity)) { ci.cancel(); }
    }
    @TargetHandler(mixin = "org.ladysnake.cca.mixin.entity.common.MixinServerWorld",
            name = "tickRiding", prefix = "handler"
    )
    @Inject(method = "@MixinSquared:Handler",
            at = @At("HEAD"), cancellable = true)
    private void tickRidingConditional(Entity vehicle, Entity passenger,  CallbackInfo originalCi, CallbackInfo ci) {
        if (CCAManager.shouldBlockEntityCCAServerTick(passenger)) { ci.cancel(); }
    }
}
