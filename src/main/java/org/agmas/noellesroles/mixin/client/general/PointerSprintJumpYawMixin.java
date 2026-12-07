// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.general;
import net.minecraft.world.entity.LivingEntity;
import org.agmas.noellesroles.client.PointerClientHandle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
@Mixin(LivingEntity.class)
public class PointerSprintJumpYawMixin {
    @Redirect(
            method = "jumpFromGround", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getYRot()F"))
    private float noe$pointerSprintJumpYaw(LivingEntity self) {
        if (PointerClientHandle.isMovementYawLocked(self)) { return PointerClientHandle.lockedMovementYaw(); }
        return self.getYRot();
    }
}
