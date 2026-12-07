// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.mod_whitelist.server;
import net.exmo.sre.mod_whitelist.server.command.ModWhitelistCommand;
import net.exmo.sre.mod_whitelist.server.config.MWServerConfig;
import net.exmo.sre.mod_whitelist.server.network.ModWhitelistServerNetworkHandler;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
public class ModWhitelistServer implements DedicatedServerModInitializer {
	@Override public void onInitializeServer() {
		MWServerConfig.hello();
		ModWhitelistServerNetworkHandler.initializeServer();
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			ModWhitelistCommand.registerServerOnly(dispatcher);
		});
	}
}
