// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(net.minecraft.world.entity.player.Player.class)
public class SpawnMixin {
    @Inject(at = @At("HEAD"), method = "die", cancellable = true)
    public void onDeath(DamageSource damageSource, CallbackInfo ci) {
        final var player = (Player) (Object) this;
        if (GameUtils.isPlayerAliveAndSurvival(player)) {
            final var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
            if (gameWorldComponent != null) {
                if (gameWorldComponent.isRunning()) {
                    ci.cancel();
                    player.setHealth(20.0F);
                    Player killerPlayer = player.getLastAttacker() instanceof Player kp ? kp : null;
                    if (killerPlayer != null && killerPlayer != player
                            && player.level() instanceof net.minecraft.server.level.ServerLevel sl) {
                        if (killerPlayer.hasEffect(org.agmas.noellesroles.init.ModEffects.SAFE_TIME)
                                || gameWorldComponent.getModeRuntime().isInOpeningSafeTime(sl)) {
                            return;
                        }
                    }
                    GameUtils.killPlayer(player, false, killerPlayer, GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
                }
            }
        }
    }
}
