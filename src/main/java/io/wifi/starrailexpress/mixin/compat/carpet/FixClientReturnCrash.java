// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.compat.carpet;

import carpet.CarpetServer;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = CarpetServer.class, remap = false)
public class FixClientReturnCrash {
    @Shadow public static MinecraftServer minecraft_server;

    @WrapMethod(method = "onServerClosed")
    private static void sre$closeActiveServer(MinecraftServer server, Operation<Void> original) {
        // Carpet 1.4.147 dereferences the argument even on client disconnect.
        if (minecraft_server != null) original.call(minecraft_server);
    }
}
