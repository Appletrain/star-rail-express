// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.roles.puppeteer;
import io.wifi.starrailexpress.content.item.KnifeItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(KnifeItem.class)
public class PuppeteerBodyKnifeTargetMixin {
    @Inject(method = "getKnifeTarget", at = @At("RETURN"), cancellable = true)
    private static void allowPuppeteerBodyTarget(Player user, CallbackInfoReturnable<HitResult> cir) {
        if (cir.getReturnValue() instanceof EntityHitResult) {
            return;
        }
        HitResult result = ProjectileUtil.getHitResultOnViewVector(user,
                entity -> entity instanceof PuppeteerBodyEntity && !entity.isRemoved(), 4f);
        if (result instanceof EntityHitResult) {
            cir.setReturnValue(result);
        }
    }
}
