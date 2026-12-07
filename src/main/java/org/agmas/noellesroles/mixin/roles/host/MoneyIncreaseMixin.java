// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.roles.host;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(GameUtils.class)
public class MoneyIncreaseMixin {
    @Inject(method = "killPlayer(Lnet/minecraft/world/entity/player/Player;ZLnet/minecraft/world/entity/player/Player;Lnet/minecraft/resources/ResourceLocation;)V", at = @At("HEAD"), cancellable = true)
    private static void jesterJest(Player victim, boolean spawnBody, Player killer, ResourceLocation identifier,
            CallbackInfo ci) {
        if (victim == null || killer == null || victim.level() == null || victim.level().isClientSide())
            return;
        if (!GameUtils.isPlayerAliveAndSurvival(victim))
            return;
        if (victim.hasEffect(ModEffects.SAFE_TIME) || victim.hasEffect(ModEffects.INVINCIBLE))
            return;
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.getNullable(victim.level());
        if (gameWorldComponent == null || !gameWorldComponent.isRunning())
            return;
        if (gameWorldComponent.isRole(victim, ModRoles.JESTER)
                && !gameWorldComponent.isRole(killer, ModRoles.JESTER) && gameWorldComponent.isInnocent(killer)) {
            SREPlayerPsychoComponent component = SREPlayerPsychoComponent.KEY.getNullable(victim);
            if (component != null && component.getPsychoTicks() <= 0) {
                component.startPsycho();
                component.psychoTicks = GameConstants.getInTicks(0, 45);
                component.armour = 0;
                component.sync();
                ci.cancel();
            }
        }
    }
}
