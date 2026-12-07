// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.ModComponents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(Entity.class)
public class EntityMixinForInvisible {
    @Inject(method = "isInvisibleTo", at = @At("HEAD"), cancellable = true)
    private void preventSpectatorSeeInvisible(Player viewer, CallbackInfoReturnable<Boolean> cir) {
        Entity self = (Entity) (Object) this;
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
}
