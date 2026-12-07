// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.game.data.WaypointManager;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.network.packet.SyncWaypointsPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
public final class WaypointSync {
    private WaypointSync() {
    }
    public static void syncToAll(MinecraftServer server) {
        if (server == null) { return; }
        WaypointManager manager = WaypointManager.get(server);
        SRE.NETWORKING.sendToAllPlayers(new SyncWaypointsPacket(manager.getAllWaypointsMap()));
    }
    public static void syncTo(ServerPlayer player) {
        if (player == null || player.getServer() == null) { return; }
        WaypointManager manager = WaypointManager.get(player.getServer());
        PacketTracker.sendToClient(player, new SyncWaypointsPacket(manager.getAllWaypointsMap()));
    }
}
