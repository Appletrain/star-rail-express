// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.server;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.util.AutosaveBatch;
import net.minecraft.network.Connection;
import net.minecraft.server.network.ServerConnectionListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerConnectionListener.class)
abstract class DisconnectFlushMixin {
    @WrapMethod(method = "tick")
    private void sre$networkPass(Operation<Void> original) {
        var listener = (ServerConnectionListener) (Object) this;
        if (listener.getConnections().size() < 8) {
            original.call();
            return;
        }
        AutosaveBatch.networkPass(() -> original.call());
    }

    // Do not let a live connection (including a reconnect) overtake previous removals.
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/Connection;tick()V"))
    private void sre$beforeLiveConnection(Connection connection, Operation<Void> original) {
        AutosaveBatch.flushDisconnects();
        original.call(connection);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/Connection;handleDisconnection()V"))
    private void sre$closed(Connection connection, Operation<Void> original) {
        AutosaveBatch.closedConnection(() -> original.call(connection));
    }
}
