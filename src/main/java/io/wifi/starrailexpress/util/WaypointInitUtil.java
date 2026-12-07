// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;
import io.wifi.starrailexpress.game.data.WaypointManager;
import io.wifi.starrailexpress.game.data.WaypointVisibilityManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;
public class WaypointInitUtil {
    public static void initialize() { ServerLifecycleEvents.SERVER_STARTED.register(WaypointInitUtil::onServerStarted); }
    private static void onServerStarted(MinecraftServer server) {
        WaypointManager manager = WaypointManager.get(server);
        manager.loadFromFile();
        WaypointVisibilityManager.get(server);
    }
}
