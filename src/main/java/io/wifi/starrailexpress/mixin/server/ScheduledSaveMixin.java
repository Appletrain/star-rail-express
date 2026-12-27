// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.server;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.util.AutosaveBatch;
import io.wifi.starrailexpress.util.AdvancementCandidates;
import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MinecraftServer.class)
public abstract class ScheduledSaveMixin {
    @Unique private boolean sre$scheduled;
    @Unique private int sre$nextPlayer;

    // Spread the advancement walk across ticks. No player or world data is serialized early.
    @Inject(method = "tickServer", at = @At("RETURN"))
    private void sre$prepareOne(BooleanSupplier timeLeft, CallbackInfo ci) {
        var players = ((MinecraftServer) (Object) this).getPlayerList().getPlayers();
        if (players.size() < 8) return;
        if (sre$nextPlayer >= players.size()) sre$nextPlayer = 0;
        var tracker = players.get(sre$nextPlayer++).getAdvancements();
        ((AdvancementCandidates.Owner) tracker).sre$prepareProgress();
    }


    @WrapOperation(method = "tickServer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/MinecraftServer;saveEverything(ZZZ)Z"))
    private boolean sre$scheduledOnly(MinecraftServer server, boolean quiet, boolean flush, boolean force,
                                     Operation<Boolean> original) {
        sre$scheduled = !flush && !force && server.getPlayerList().getPlayerCount() >= 8;
        try {
            return original.call(server, quiet, flush, force);
        } finally {
            sre$scheduled = false;
        }
    }

    @WrapOperation(method = "saveEverything", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;saveAll()V"))
    private void sre$savePlayers(PlayerList players, Operation<Void> original) {
        if (!sre$scheduled) {
            original.call(players);
            return;
        }
        sre$scheduled = false;
        AutosaveBatch.run(() -> original.call(players));
    }
}
