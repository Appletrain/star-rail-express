// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;

import io.wifi.starrailexpress.client.RoleClientAssets;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.wifi.starrailexpress.client.roles.RoleViewRules;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityViewMixin {
    @ModifyReturnValue(method = "isInvisibleTo", at = @At("RETURN"))
    private boolean sre$visibility(boolean original, Player viewer) {
        return (Object) this instanceof Player target ? RoleViewRules.get().hidden(target, viewer, original) : original;
    }

    @Inject(method = "isCurrentlyGlowing", at = @At("HEAD"), cancellable = true)
    private void sre$outline(CallbackInfoReturnable<Boolean> cir) {
        if (RoleViewRules.get().outlineColor((Entity) (Object) this) != null) cir.setReturnValue(true);
    }

    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void sre$outlineColor(CallbackInfoReturnable<Integer> cir) {
        for (var controller : RoleClientAssets.controllers()) {
            var custom = controller.outline((Entity) (Object) this);
            if (custom != null) {
                cir.setReturnValue(custom);
                return;
            }
        }
        Integer color = RoleViewRules.get().outlineColor((Entity) (Object) this);
        if (color != null) cir.setReturnValue(color);
    }

    @ModifyExpressionValue(method = "moveRelative",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getYRot()F"))
    private float sre$movementYaw(float original) {
        return RoleViewRules.get().movementYaw((Entity) (Object) this, original);
    }

    @ModifyArg(method = "moveRelative", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;getInputVector(Lnet/minecraft/world/phys/Vec3;FF)Lnet/minecraft/world/phys/Vec3;"),
            index = 0)
    private Vec3 sre$movement(Vec3 relative) {
        return RoleViewRules.get().movement((Entity) (Object) this, relative);
    }

    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void sre$turn(double yaw, double pitch, CallbackInfo ci) {
        if ((Object) this != Minecraft.getInstance().player) return;
        for (var controller : RoleClientAssets.controllers()) {
            if (controller.turn(yaw, pitch)) {
                ci.cancel();
                return;
            }
        }
    }
}
