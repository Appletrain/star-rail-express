// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.entity.projectile;

import io.wifi.starrailexpress.api.registry.RoleWorldRules;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Snowball.class)
public class SnowballImpactMixin {
    @Inject(method = "onHitEntity", at = @At("HEAD"))
    private void sre$reduceWarmth(EntityHitResult result, CallbackInfo ci) {
        if (result.getEntity() instanceof ServerPlayer player) { RoleWorldRules.get().snowballHit(player); }
    }
}
