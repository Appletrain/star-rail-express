// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.server;

import io.wifi.starrailexpress.util.WorldAdmissionTask;
import net.fabricmc.fabric.api.networking.v1.FabricServerConfigurationNetworkHandler;
import net.minecraft.network.Connection;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerConfigurationPacketListenerImpl.class)
abstract class WorldAdmissionMixin extends ServerCommonPacketListenerImpl {
    protected WorldAdmissionMixin(MinecraftServer server, Connection connection, CommonListenerCookie cookie) {
        super(server, connection, cookie);
    }

    // The next vanilla task sends FinishConfiguration. Leave the ACK and all login checks untouched.
    @Inject(method = "startConfiguration", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/server/network/ServerConfigurationPacketListenerImpl;addOptionalTasks()V"))
    private void sre$beforeJoinWorld(CallbackInfo ci) {
        if (connection.isMemoryConnection() || isSingleplayerOwner()) return;
        var listener = (ServerConfigurationPacketListenerImpl) (Object) this;
        ((FabricServerConfigurationNetworkHandler) listener).addTask(new WorldAdmissionTask(server, connection, listener));
    }
}
