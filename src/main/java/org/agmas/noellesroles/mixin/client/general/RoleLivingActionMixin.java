// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.general;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.PointerClientHandle;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class RoleLivingActionMixin {
    @WrapOperation(
            method = "jumpFromGround", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getYRot()F"))
    private float noe$pointerSprintJumpYaw(LivingEntity self, Operation<Float> original) {
        if (PointerClientHandle.isMovementYawLocked(self)) { return PointerClientHandle.lockedMovementYaw(); }
        return original.call(self);
    }

    @Inject(method = "getUseItemRemainingTicks", at = @At("HEAD"), cancellable = true)
    public void getUseItemRemainingTicks(CallbackInfoReturnable<Integer> cir) {
        if (!(((LivingEntity) (Object) this) instanceof Player))
            return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player!=null){
            if (player.hasEffect(ModEffects.TIME_STOP)){
                if (!TimeStopEffect.canMovePlayers.contains(player.getUUID())){ cir.setReturnValue(0); }
            }
        }
    }
}
