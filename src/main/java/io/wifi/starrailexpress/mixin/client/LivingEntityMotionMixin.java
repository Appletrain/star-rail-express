// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.wifi.starrailexpress.client.roles.RoleViewRules;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMotionMixin {
    @ModifyExpressionValue(method = "jumpFromGround", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getYRot()F"))
    private float sre$jumpYaw(float original) {
        return RoleViewRules.get().movementYaw((LivingEntity) (Object) this, original);
    }

    @Inject(method = "getUseItemRemainingTicks", at = @At("HEAD"), cancellable = true)
    private void sre$pauseUse(CallbackInfoReturnable<Integer> cir) {
        if ((Object) this instanceof Player player && player.level().isClientSide()
                && RoleViewRules.get().frozen()) cir.setReturnValue(0);
    }

    @Inject(method = "lerpTo", at = @At("HEAD"), cancellable = true)
    private void sre$pauseMotion(CallbackInfo ci) {
        if (((LivingEntity) (Object) this).level().isClientSide() && RoleViewRules.get().frozen()) ci.cancel();
    }
}
