// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.general;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import org.agmas.noellesroles.client.PointerClientHandle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(LocalPlayer.class)
public abstract class PointerSprintDirectionMixin {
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
    @Redirect(
            method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/Input;hasForwardImpulse()Z"))
    private boolean noe$sprintKeepFromAnyDirection(Input instance) {
        if (PointerClientHandle.isMovementYawLocked((LocalPlayer) (Object) this)) {
            return noe$maxMoveImpulse() > NOE$MOVE_EPSILON;
        }
        return instance.hasForwardImpulse();
    }
    @Unique
    private float noe$maxMoveImpulse() {
        return Math.max(Math.abs(this.input.forwardImpulse), Math.abs(this.input.leftImpulse));
    }
}
