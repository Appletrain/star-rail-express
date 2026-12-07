// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.whitelist;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
@Mixin(net.minecraft.server.network.ServerHandshakePacketListenerImpl.class)
public class ServerHandshakePacketListenerImplMixin {
	@Shadow @Final
	private Connection connection;
}
