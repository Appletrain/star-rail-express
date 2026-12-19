// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.entity.projectile;

import io.wifi.starrailexpress.api.registry.RoleWorldRules;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractArrow.class)
public class ArrowImpactMixin {
    @Inject(method = "onHitEntity", at = @At("HEAD"), cancellable = true)
    private void sre$onHitEntity(EntityHitResult entityHitResult, CallbackInfo ci) {
        if (RoleWorldRules.get().arrowHit((AbstractArrow) (Object) this, entityHitResult)) ci.cancel();
    }
    @Inject(method = "onHitBlock", at = @At("TAIL"))
    private void sre$onHitBlock(BlockHitResult blockHitResult, CallbackInfo ci) {
        RoleWorldRules.get().arrowLanded((AbstractArrow) (Object) this, blockHitResult);
    }
}
