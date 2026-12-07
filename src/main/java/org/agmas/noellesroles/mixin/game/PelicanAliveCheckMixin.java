// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.game;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(GameUtils.class)
public class PelicanAliveCheckMixin {
    @Inject(method = "isPlayerAliveAndSurvivalIgnoreShitSplit", at = @At("HEAD"), cancellable = true)
    private static void pelicanStashedIsAlive(Player player, CallbackInfoReturnable<Boolean> cir) {
        if (PelicanManager.isStashed(player)) { cir.setReturnValue(true); }
    }
    @Inject(method = "killPlayer(Lnet/minecraft/world/entity/player/Player;ZLnet/minecraft/world/entity/player/Player;Lnet/minecraft/resources/ResourceLocation;Z)V", at = @At("HEAD"), cancellable = true)
    private static void pelicanProtectStashedFromKill(Player victim, boolean spawnBody, @Nullable Player killer,
            ResourceLocation deathReason, boolean forceDeath, CallbackInfo ci) {
        if (victim != null && !victim.level().isClientSide() && PelicanManager.isStashed(victim)
                && !PelicanManager.canDieWhileStashed(deathReason)) {
            ci.cancel();
        }
    }
}
