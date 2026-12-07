// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.roles.executioner;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.killer.executioner.ExecutionerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.executioner.ShootingFrenzyPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(GameUtils.class)
public class ExecutionerConfirmMixin {
    @Inject(method = "killPlayer(Lnet/minecraft/world/entity/player/Player;ZLnet/minecraft/world/entity/player/Player;Lnet/minecraft/resources/ResourceLocation;Z)V", at = @At("HEAD"), cancellable = true)
    private static void executionerConfirm(Player victim, boolean spawnBody, Player killer, ResourceLocation identifier,
            boolean force, CallbackInfo ci) {
        if (victim == null || killer == null)
            return;
        final var world = victim.level();
        if (world == null || world.isClientSide())
            return;
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.getNullable(world);
        if (gameWorldComponent == null || !gameWorldComponent.isRunning())
            return;
        if (force)
            return;
        final var role = gameWorldComponent.getRole(killer);
        if (role == null)
            return;
        if (role.getIdentifier().equals(ModRoles.EXECUTIONER_ID)) {
            if (ShootingFrenzyPlayerComponent.isInFrenzy(killer)) {
                return;
            }
            ExecutionerPlayerComponent executionerComp = ExecutionerPlayerComponent.KEY.getNullable(killer);
            if (executionerComp == null || executionerComp.target == null
                    || !executionerComp.target.equals(victim.getUUID())) {
                ci.cancel();
            }
        }
    }
}
