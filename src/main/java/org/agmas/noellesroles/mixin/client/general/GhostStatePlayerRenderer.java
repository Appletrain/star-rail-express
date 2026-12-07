// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.general;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.GhostStateComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(Entity.class)
public class GhostStatePlayerRenderer {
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
