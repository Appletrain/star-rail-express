// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.contract.client.PlayerDimensionsAndRenderApi;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.component.GhostStateComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class RoleEntityMixin {
    @Inject(method = "isInvisibleTo", at = @At("HEAD"), cancellable = true)
    private void preventSpectatorSeeInvisible(Player viewer, CallbackInfoReturnable<Boolean> cir) {
        Entity self = (Entity) (Object) this;
        if (self instanceof Player player && self.level().isClientSide()
                && PlayerDimensionsAndRenderApi.HIDE_PLAYER.invoker().test(player)) {
            cir.setReturnValue(true);
            return;
        }
        if (SRE.isLobby)
            return;
        if (!(self instanceof Player viewee))
            return;
        if (!viewee.isInvisible())
            return;
        if (viewer.isCreative() && viewer.hasPermissions(2)) {
            cir.setReturnValue(false);
            return;
        }
        var gamecca = SREGameWorldComponent.getInstance(viewer.level());
        if (!gamecca.isRunning())
            return;
        if (!viewer.isSpectator()) {
            if (gamecca.isKillerTeam(viewee) && gamecca.isKillerTeam(viewer) && gamecca.canSeeKillerTeammate(viewer)) {
                cir.setReturnValue(false);
            } else { cir.setReturnValue(true); }
            return;
        }
        var deathPenaltyComponent = ModComponents.DEATH_PENALTY.getNullable(viewer);
        if (deathPenaltyComponent != null && deathPenaltyComponent.hasPenalty()) {
            cir.setReturnValue(true);
            return;
        }
    }

    @ModifyReturnValue(method = "isInvisible", at = @At("RETURN"))
    private boolean sre$hidePlayer(boolean original) {
        return original || (Object) this instanceof Player player && player.level().isClientSide()
                && PlayerDimensionsAndRenderApi.HIDE_PLAYER.invoker().test(player);
    }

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

    @Inject(method = "isInvisible", at = @At("RETURN"), cancellable = true)
    public void render$1(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() && ((Entity) (Object) this) instanceof Player player) {
            GhostStateComponent c = GhostStateComponent.KEY.getNullable(player);
            if (c != null && c.isGhost) cir.setReturnValue(true);
        }
    }
    @Inject(method = "isInvisibleTo", at = @At("RETURN"), cancellable = true)
    public void render(Player player, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue()) {
            GhostStateComponent c = GhostStateComponent.KEY.getNullable(player);
            if (c != null && c.isGhost) cir.setReturnValue(false);
        }
    }
}
