// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.entity.projectile;

import io.wifi.starrailexpress.api.registry.RoleWorldRules;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Projectile.class)
public abstract class ProjectileBarrierMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void sre$checkBarrier(CallbackInfo ci) {
        RoleWorldRules.get().checkBarriers((Projectile) (Object) this);
    }
}
