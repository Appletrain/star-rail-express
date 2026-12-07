// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.general;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.PointerClientHandle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
@Mixin(Entity.class)
public class PointerMovementYawMixin {
    @Unique
    private static final double NOE$OCTANT = Math.PI / 4.0D;
    @Redirect(
            method = "moveRelative", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getYRot()F"))
    private float noe$pointerMovementYaw(Entity self) {
        if (PointerClientHandle.isMovementYawLocked(self)) { return PointerClientHandle.lockedMovementYaw(); }
        return self.getYRot();
    }
    @ModifyArg(
            method = "moveRelative", at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;getInputVector(Lnet/minecraft/world/phys/Vec3;FF)Lnet/minecraft/world/phys/Vec3;"),
            index = 0)
    private Vec3 noe$snapToEightDirections(Vec3 relative) {
        if (!PointerClientHandle.isMovementYawLocked((Entity) (Object) this)) { return relative; }
        double lengthSqr = relative.x * relative.x + relative.z * relative.z;
        if (lengthSqr <= 1.0E-8D) { return relative; }
        double length = Math.sqrt(lengthSqr);
        double snapped = Math.round(Math.atan2(relative.z, relative.x) / NOE$OCTANT) * NOE$OCTANT;
        return new Vec3(Math.cos(snapped) * length, relative.y, Math.sin(snapped) * length);
    }
}
