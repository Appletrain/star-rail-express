// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.general;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.PointerClientHandle;
import org.agmas.noellesroles.game.roles.killer.wraith_assassin.WraithAssassinPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.amon.AmonPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class RoleEntityViewMixin {
    @Inject(method = "isInvisibleTo", at = @At("RETURN"), cancellable = true)
    private void amon$hideFromPossessor(Player viewer, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue()) { return; }
        Entity self = (Entity) (Object) this;
        if (!(self instanceof Player target)) { return; }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || viewer != mc.player) { return; }
        if (SREClient.gameComponent == null || !SREClient.gameComponent.isRole(mc.player, ModRoles.AMON)) { return; }
        AmonPlayerComponent amon = AmonPlayerComponent.KEY.getNullable(mc.player);
        if (amon != null && amon.clientPossessTarget != null && amon.clientPossessTarget.equals(target.getUUID())) { cir.setReturnValue(true); }
    }

    private static final int NR$BACKWORLD_OUTLINE_COLOR = 0x7FE7E0;
    @Inject(method = "isCurrentlyGlowing", at = @At("HEAD"), cancellable = true)
    private void nr$backworldOutlineGlow(CallbackInfoReturnable<Boolean> cir) {
        if (nr$shouldOutline((Entity) (Object) this)) { cir.setReturnValue(true); }
    }
    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void nr$backworldOutlineColor(CallbackInfoReturnable<Integer> cir) {
        if (nr$shouldOutline((Entity) (Object) this)) { cir.setReturnValue(NR$BACKWORLD_OUTLINE_COLOR); }
    }
    private static boolean nr$shouldOutline(Entity self) {
        if (!(self instanceof Player target)) { return false; }
        if (!self.level().isClientSide()) { return false; }
        Minecraft client = Minecraft.getInstance();
        Player viewer = client.player;
        if (viewer == null || viewer == target) { return false; }
        return viewer.hasEffect(ModEffects.BACKWORLD_OUTLINE) && target.hasEffect(ModEffects.BACKWORLD_OUTLINE);
    }

    @Unique
    private static final double NOE$OCTANT = Math.PI / 4.0D;
    @WrapOperation(
            method = "moveRelative", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getYRot()F"))
    private float noe$pointerMovementYaw(Entity self, Operation<Float> original) {
        if (PointerClientHandle.isMovementYawLocked(self)) { return PointerClientHandle.lockedMovementYaw(); }
        return original.call(self);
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

    @Inject(method = "isInvisibleTo", at = @At("RETURN"), cancellable = true)
    private void noellesroles$wraithVisibility(Player viewer, CallbackInfoReturnable<Boolean> cir) {
        Entity self = (Entity) (Object) this;
        if (!(self instanceof Player target) || !target.hasEffect(ModEffects.WRAITH_DIMENSION)) { return; }
        if (target.hasEffect(ModEffects.WRAITH_MANIFEST)) {
            cir.setReturnValue(false);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || viewer != mc.player || SREClient.gameComponent == null) { return; }
        if (!SREClient.gameComponent.isRole(target, ModRoles.WRAITH_ASSASSIN)) { return; }
        cir.setReturnValue(!WraithAssassinPlayerComponent.canPerceiveWraith(viewer));
    }
}
