// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin;
import io.wifi.starrailexpress.SRE;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(Entity.class)
public class FootstepVanishMixin {
    @Inject(method = "playStepSound", at = @At("HEAD"), cancellable = true)
    private void noe$silenceStepSound(BlockPos pos, BlockState state, CallbackInfo ci) {
        if (SRE.isLobby)
            return;
        if ((Entity) (Object) this instanceof Player player && player.hasEffect(ModEffects.FOOTSTEP_VANISH)) { ci.cancel(); }
    }
    @Inject(method = "canSpawnSprintParticle", at = @At("HEAD"), cancellable = true)
    private void noe$hideSprintParticle(CallbackInfoReturnable<Boolean> cir) {
        if (SRE.isLobby)
            return;
        if ((Entity) (Object) this instanceof Player player && player.hasEffect(ModEffects.FOOTSTEP_VANISH)) {
            cir.setReturnValue(false);
        }
    }
}
