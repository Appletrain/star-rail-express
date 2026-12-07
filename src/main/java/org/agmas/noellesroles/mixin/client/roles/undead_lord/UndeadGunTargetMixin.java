// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.roles.undead_lord;
import io.wifi.starrailexpress.content.item.RevolverItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.content.entity.TripwireTrapEntity;
import org.agmas.noellesroles.content.entity.UndeadEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(RevolverItem.class)
public class UndeadGunTargetMixin {
    @Inject(method = "getGunTarget", at = @At("RETURN"), cancellable = true)
    private static void allowUndeadTarget(Player user, CallbackInfoReturnable<HitResult> cir) {
        if (cir.getReturnValue() instanceof EntityHitResult) {
            return;
        }
        HitResult undeadResult = ProjectileUtil.getHitResultOnViewVector(user,
                entity -> entity instanceof UndeadEntity && !entity.isRemoved(), 20f);
        if (undeadResult instanceof EntityHitResult) {
            cir.setReturnValue(undeadResult);
            return;
        }
        HitResult wireResult = ProjectileUtil.getHitResultOnViewVector(user,
                entity -> entity instanceof TripwireTrapEntity && !entity.isRemoved(), 20f);
        if (wireResult instanceof EntityHitResult) {
            cir.setReturnValue(wireResult);
        }
    }
}
