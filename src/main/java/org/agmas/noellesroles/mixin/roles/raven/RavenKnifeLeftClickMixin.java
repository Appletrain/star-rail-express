// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.roles.raven;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.game.roles.neutral.raven.RavenPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(ServerPlayer.class)
public abstract class RavenKnifeLeftClickMixin {
    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void noellesroles$cancelRavenKnifeAttack(Entity target, CallbackInfo ci) {
        if (SRE.isLobby) { return; }
        ServerPlayer attacker = (ServerPlayer) (Object) this;
        if (attacker.isSpectator() || attacker.isCreative()) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(attacker.level());
        if (gameWorld == null || !gameWorld.isRunning()) { return; }
        if (!GameUtils.isPlayerAliveAndSurvival(attacker)) { return; }
        if (!gameWorld.isRole(attacker, ModRoles.RAVEN)) { return; }
        RavenPlayerComponent raven = ModComponents.RAVEN.getNullable(attacker);
        if (raven == null || !raven.isHunting()) { return; }
        if (attacker.hasEffect(ModEffects.SAFE_TIME) || attacker.hasEffect(ModEffects.USED_BANED)
                || PelicanManager.isStashed(attacker)) {
            ci.cancel();
            return;
        }
        if (attacker.getMainHandItem().is(TMMItems.KNIFE)) {
            ci.cancel();
            return;
        }
        if (target instanceof PlayerBodyEntity || target instanceof PuppeteerBodyEntity) {
            ci.cancel();
            return;
        }
        if (target instanceof Player victim) {
            if (victim == attacker || !GameUtils.isPlayerAliveAndSurvival(victim)
                    || PelicanManager.isStashed(victim) || !raven.canKill(victim)) {
                ci.cancel();
            }
        }
    }
}
