// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.general;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import org.agmas.noellesroles.client.PointerClientHandle;
import org.agmas.noellesroles.content.item.StalkerKnifeItem;
import org.agmas.noellesroles.game.roles.neutral.monokuma.YinYangSwordItem;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.TryThrowItemPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
public abstract class RoleLocalPlayerMixin {
    @Unique
    private static final float NOE$SPRINT_START_IMPULSE = 0.8F;
    @Unique
    private static final float NOE$MOVE_EPSILON = 1.0E-5F;
    @Shadow
    public Input input;
    @Inject(method = "hasEnoughImpulseToStartSprinting", at = @At("HEAD"), cancellable = true)
    private void noe$sprintStartFromAnyDirection(CallbackInfoReturnable<Boolean> cir) {
        LocalPlayer self = (LocalPlayer) (Object) this;
        if (!PointerClientHandle.isMovementYawLocked(self)) { return; }
        float impulse = noe$maxMoveImpulse();
        cir.setReturnValue(self.isUnderWater()
                ? impulse > NOE$MOVE_EPSILON
                : impulse >= NOE$SPRINT_START_IMPULSE);
    }
    @WrapOperation(
            method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/Input;hasForwardImpulse()Z"))
    private boolean noe$sprintKeepFromAnyDirection(Input instance, Operation<Boolean> original) {
        if (PointerClientHandle.isMovementYawLocked((LocalPlayer) (Object) this)) {
            return noe$maxMoveImpulse() > NOE$MOVE_EPSILON;
        }
        return original.call(instance);
    }
    @Unique
    private float noe$maxMoveImpulse() {
        return Math.max(Math.abs(this.input.forwardImpulse), Math.abs(this.input.leftImpulse));
    }

    @Inject(method = "drop", at = @At("HEAD"), cancellable = true)
    public void drop(boolean bl, CallbackInfoReturnable<Boolean> cir)
    {
        LocalPlayer player = (LocalPlayer) (Object) this;
        if (player.getMainHandItem().getItem() == ModItems.THROWING_KNIFE || player.getMainHandItem().getItem() instanceof StalkerKnifeItem || player.getMainHandItem().getItem() instanceof YinYangSwordItem){
            ClientPlayNetworking.send(new TryThrowItemPacket());
            cir.setReturnValue( false);
            cir.cancel();
        }
    }
}
