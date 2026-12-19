// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.world;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SignBlockEntity.class)
public class SignProtectionMixin {
    @Inject(method = "isWaxed", cancellable = true, at = @At("HEAD"))
    private void sre$protectDuringRound(CallbackInfoReturnable<Boolean> cir) {
        var sb = (SignBlockEntity) (Object) this;
        if (sb.getLevel() != null && SREGameWorldComponent.getInstance(sb.getLevel()).isRunning()) { cir.setReturnValue(true); }
    }
}
