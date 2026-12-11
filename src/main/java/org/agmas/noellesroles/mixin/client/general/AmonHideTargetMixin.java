// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.general;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.neutral.amon.AmonPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(Entity.class)
public class AmonHideTargetMixin {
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
}
