// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.roles.builder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.innocence.builder.BuilderWallPositions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Projectile.class)
public abstract class ProjectileWallBlockMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void noellesroles$checkBuilderWallCollision(CallbackInfo ci) {
        Projectile self = (Projectile) (Object) this;
        Level level = self.level();
        if (level.isClientSide) return;
        if (self.isRemoved() || !BuilderWallPositions.hasWallsInLevel(level)) return;
        Vec3 currentPos = self.position();
        Vec3 delta = self.getDeltaMovement();
        Vec3 nextPos = currentPos.add(delta);
        double steps = Math.max(1, Math.ceil(currentPos.distanceTo(nextPos) * 2));
        double invSteps = 1.0 / steps;
        for (int i = 0; i <= steps; i++) {
            double t = i * invSteps;
            double x = currentPos.x + (nextPos.x - currentPos.x) * t;
            double y = currentPos.y + (nextPos.y - currentPos.y) * t;
            double z = currentPos.z + (nextPos.z - currentPos.z) * t;
            BlockPos checkPos = BlockPos.containing(x, y, z);
            if (BuilderWallPositions.isWallAt(level, checkPos)) {
                self.discard();
                return;
            }
        }
    }
}
