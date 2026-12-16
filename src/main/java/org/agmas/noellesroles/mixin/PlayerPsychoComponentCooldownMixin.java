// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.killer.executioner.ShootingFrenzyPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(SREPlayerShopComponent.class)
public class PlayerPsychoComponentCooldownMixin {
    @Inject(method = "usePsychoMode(Lnet/minecraft/world/entity/player/Player;DI)Z", at = @At("TAIL"))
    private static void noellesroles$modifyBloodFeudistPsychoCooldown(@NotNull Player player,
            double multtiplier, int armour, CallbackInfoReturnable<Boolean> cir) {
        if (!Boolean.TRUE.equals(cir.getReturnValue()) || player.level().isClientSide()) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld != null && gameWorld.isRole(player, ModRoles.BLOOD_FEUDIST)) {
            player.getCooldowns().addCooldown(TMMItems.PSYCHO_MODE, Math.clamp(SREConfig.instance().bloodFeudistPsychoCooldown, 1, 3600) * 20);
            SREPlayerPsychoComponent psychoComponent = SREPlayerPsychoComponent.KEY.get(player);
            psychoComponent.setPsychoTicks(20 * 22);
        }
        if (gameWorld != null && gameWorld.isRole(player, ModRoles.EXECUTIONER)) {
            SREPlayerPsychoComponent psychoComponent = SREPlayerPsychoComponent.KEY.get(player);
            ShootingFrenzyPlayerComponent frenzyComponent = ShootingFrenzyPlayerComponent.KEY.getNullable(player);
            if (frenzyComponent != null && frenzyComponent.inFrenzy) {
                psychoComponent.setArmour(1);
                psychoComponent.type = 1;
                psychoComponent.sync();
            }
        }
    }
}
