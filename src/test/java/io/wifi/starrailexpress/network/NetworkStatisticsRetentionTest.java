// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.network;

import net.minecraft.network.protocol.PacketFlow;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NetworkStatisticsRetentionTest {
    @Test
    void reconnectKeepsCountersButRotatingPlayersDoNotAccumulate() {
        var stats = new NetworkStatistics();
        stats.recordPacketSend("join", 64, PacketFlow.CLIENTBOUND, "returning");
        stats.playerDisconnected("returning");
        stats.playerJoined("returning");
        stats.recordPacketReceive("ack", 8, PacketFlow.SERVERBOUND, "returning");
        for (int i = 0; i < 4000; i++) {
            String name = "guest" + i;
            stats.recordPacketSend("join", 64, PacketFlow.CLIENTBOUND, name);
            stats.playerDisconnected(name);
        }
        assertEquals(NetworkStatistics.OFFLINE_LIMIT + 1, stats.getAllPlayerPacketStats().size());
        assertFalse(stats.getAllPlayerPacketStats().containsKey("guest0"));
        assertEquals(1, stats.getPlayerPacketStats("guest3999").packetsSent);
        assertEquals(1, stats.getPlayerPacketStats("returning").packetsSent);
        assertEquals(1, stats.getPlayerPacketStats("returning").packetsReceived);
        assertEquals(4001, stats.getTotalPacketsSent());
        assertEquals(4001, stats.getClientPacketStats("join").count);
        stats.resetStats();
        assertTrue(stats.getAllPlayerPacketStats().isEmpty());
        assertEquals(0, stats.getTotalBytesSent());
    }
}
