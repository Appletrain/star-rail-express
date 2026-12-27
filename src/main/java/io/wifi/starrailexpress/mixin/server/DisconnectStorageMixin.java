// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.server;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.util.AutosaveBatch;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlayerList.class)
abstract class DisconnectStorageMixin {
    @WrapOperation(method = "remove", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;save(Lnet/minecraft/server/level/ServerPlayer;)V"))
    private void sre$saveDepartingPlayer(PlayerList list, ServerPlayer player, Operation<Void> original) {
        AutosaveBatch.departingPlayer(() -> original.call(list, player));
    }
}
