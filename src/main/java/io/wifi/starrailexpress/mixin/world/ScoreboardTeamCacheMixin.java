// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.world;

import io.wifi.starrailexpress.util.CollisionRuntimeCache;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Scoreboard.class)
public class ScoreboardTeamCacheMixin {
    @Inject(method = "addPlayerToTeam", at = @At("RETURN"))
    private void sre$onAddPlayerToTeam(String playerName, PlayerTeam team, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            CollisionRuntimeCache.bumpEpoch();
        }
    }

    @Inject(method = "removePlayerFromTeam(Ljava/lang/String;Lnet/minecraft/world/scores/PlayerTeam;)V", at = @At("RETURN"))
    private void sre$onRemovePlayerFromTeam(String playerName, PlayerTeam team, CallbackInfo ci) {
        CollisionRuntimeCache.bumpEpoch();
    }

    @Inject(method = "onTeamChanged", at = @At("RETURN"))
    private void sre$onTeamChanged(PlayerTeam team, CallbackInfo ci) {
        CollisionRuntimeCache.bumpEpoch();
    }

    @Inject(method = "onTeamRemoved", at = @At("RETURN"))
    private void sre$onTeamRemoved(PlayerTeam team, CallbackInfo ci) {
        CollisionRuntimeCache.bumpEpoch();
    }
}
