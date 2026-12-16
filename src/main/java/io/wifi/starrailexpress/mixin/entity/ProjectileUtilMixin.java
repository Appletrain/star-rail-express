// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.entity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.util.WeaponRaycastUtils;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.entity.WheelchairEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.Optional;
import java.util.function.Predicate;
@Mixin(ProjectileUtil.class)
public class ProjectileUtilMixin {
    @WrapOperation(
            method = "getHitResultOnViewVector(Lnet/minecraft/world/entity/Entity;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/HitResult;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewVector(F)Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 sre$useCurrentViewVector(Entity instance, float partialTick, Operation<Vec3> original) {
        return original.call(instance, 1.0F);
    }

    @Inject(method = "getEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;F)Lnet/minecraft/world/phys/EntityHitResult;", at = @At("HEAD"), cancellable = true)
    private static void onGetEntityHitResult(Level level, Entity entity, Vec3 vec3, Vec3 vec32, AABB aABB,
            Predicate<Entity> predicate, float f, CallbackInfoReturnable<EntityHitResult> cir) {
        Vec3 effectiveEnd = vec32;
        Vec3 wallHit = WeaponRaycastUtils.findBuilderWallHit(level, vec3, vec32);
        if (wallHit != null && vec3.distanceToSqr(wallHit) < vec3.distanceToSqr(effectiveEnd)) {
            effectiveEnd = wallHit;
        }
        double closestDistance = Double.MAX_VALUE;
        Entity closestEntity = null;
        Vec3 closestHitPos = null;
        for (Entity candidate : level.getEntities(entity, aABB, predicate)) {
            if (candidate instanceof WheelchairEntity) { continue; }
            AABB expandedBox = candidate.getBoundingBox().inflate(f);
            Optional<Vec3> hitOptional = expandedBox.contains(vec3)
                    ? Optional.of(vec3)
                    : expandedBox.clip(vec3, effectiveEnd);
            if (hitOptional.isPresent()) {
                Vec3 hitPos = hitOptional.get();
                double distanceSq = vec3.distanceToSqr(hitPos);
                if (distanceSq < closestDistance) {
                    closestEntity = candidate;
                    closestHitPos = hitPos;
                    closestDistance = distanceSq;
                }
            }
        }
        if (closestEntity == null) {
            cir.setReturnValue(null);
        } else {
            cir.setReturnValue(new EntityHitResult(closestEntity, closestHitPos));
        }
        cir.cancel();
    }
}
