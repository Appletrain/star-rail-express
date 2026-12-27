// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.network;
import io.wifi.starrailexpress.cca.NetworkStatsComponent;
import io.wifi.starrailexpress.game.ServerDisconnect;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.internal.base.ComponentUpdatePayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.Comparator;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
public class NetworkStatistics {
    private static final Logger LOGGER = LoggerFactory.getLogger("TMM-NetworkStats");
    private static final NetworkStatistics INSTANCE = new NetworkStatistics();
    private final AtomicLong totalPacketsSent = new AtomicLong(0);
    private final AtomicLong totalPacketsReceived = new AtomicLong(0);
    private final AtomicLong totalBytesSent = new AtomicLong(0);
    private final AtomicLong totalBytesReceived = new AtomicLong(0);
    private final ConcurrentHashMap<String, NetworkStatsComponent.PacketStats> serverPacketStats = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, NetworkStatsComponent.PacketStats> clientPacketStats = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, NetworkStatsComponent.PlayerPacketStats> playerPacketStats = new ConcurrentHashMap<>();
    // Only offline detail is bounded. Totals and online players are independent of this queue.
    static final int OFFLINE_LIMIT = 64;
    private final LinkedHashSet<String> offlineNames = new LinkedHashSet<>();
    public static NetworkStatistics getInstance() { return INSTANCE; }
    public void initialize() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            playerJoined(handler.player.getScoreboardName());
            playerJoined(handler.player.getName().getString());
        });
        ServerDisconnect.connection((handler, server) -> {
            playerDisconnected(handler.player.getScoreboardName());
            playerDisconnected(handler.player.getName().getString());
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> resetStats());
        registerPacketListeners();
        LOGGER.info("Network Statistics initialized");
    }
    synchronized void playerJoined(String name) { offlineNames.remove(name); }
    synchronized void playerDisconnected(String name) {
        if (!playerPacketStats.containsKey(name)) { return; }
        offlineNames.addLast(name);
        if (offlineNames.size() > OFFLINE_LIMIT) { playerPacketStats.remove(offlineNames.removeFirst()); }
    }
    private void registerPacketListeners() {
    }
    public static boolean isComponentUpdate(CustomPacketPayload payload) {
        return payload instanceof ComponentUpdatePayload<?>;
    }
    public void recordComponentSend(CustomPacketPayload payload, ServerPlayer recipient) {
        if (!(payload instanceof ComponentUpdatePayload<?> update)) return;
        var key = ComponentRegistry.get(update.componentKeyId());
        String id = "CCA_" + update.type().id() + (key != null ? key : update.componentKeyId());
        recordPacketSend(id, update.buf().readableBytes(), PacketFlow.CLIENTBOUND, recipient.getScoreboardName());
    }
    public void recordPacketSend(ResourceLocation packetId, long size, PacketFlow flow) {
        recordPacketSend(packetId.toString(), size, flow, null);
    }
    public void recordPacketSend(String packetId, long size, PacketFlow flow) { recordPacketSend(packetId, size, flow, null); }
    public void recordPacketSend(ResourceLocation packetId, long size, PacketFlow flow, String targetPlayer) {
        recordPacketSend(packetId.toString(), size, flow, targetPlayer);
    }
    public void recordPacketSend(String packetId, long size, PacketFlow flow, String targetPlayer) {
        totalPacketsSent.incrementAndGet();
        totalBytesSent.addAndGet(size);
        if (flow == PacketFlow.SERVERBOUND) {
            serverPacketStats.computeIfAbsent(packetId, k -> new NetworkStatsComponent.PacketStats()).update(size);
        } else { clientPacketStats.computeIfAbsent(packetId, k -> new NetworkStatsComponent.PacketStats()).update(size); }
        if (targetPlayer != null) {
            NetworkStatsComponent.PlayerPacketStats playerStats =
                playerPacketStats.computeIfAbsent(targetPlayer, k -> new NetworkStatsComponent.PlayerPacketStats());
            playerStats.incrementPacketsSent(packetId, size);
        }
    }
    public void recordPacketReceive(ResourceLocation packetId, long size, PacketFlow flow) {
        recordPacketReceive(packetId.toString(), size, flow, null);
    }
    public void recordPacketReceive(String packetId, long size, PacketFlow flow) {
        recordPacketReceive(packetId, size, flow, null);
    }
    public void recordPacketReceive(ResourceLocation packetId, long size, PacketFlow flow, String sourcePlayer) {
        recordPacketReceive(packetId.toString(), size, flow, sourcePlayer);
    }
    public void recordPacketReceive(String packetId, long size, PacketFlow flow, String sourcePlayer) {
        totalPacketsReceived.incrementAndGet();
        totalBytesReceived.addAndGet(size);
        if (flow == PacketFlow.SERVERBOUND) {
            serverPacketStats.computeIfAbsent(packetId, k -> new NetworkStatsComponent.PacketStats()).update(size);
        } else { clientPacketStats.computeIfAbsent(packetId, k -> new NetworkStatsComponent.PacketStats()).update(size); }
        if (sourcePlayer != null) {
            NetworkStatsComponent.PlayerPacketStats playerStats =
                playerPacketStats.computeIfAbsent(sourcePlayer, k -> new NetworkStatsComponent.PlayerPacketStats());
            playerStats.incrementPacketsReceived(packetId, size);
        }
    }
    public long getTotalPacketsSent() { return totalPacketsSent.get(); }
    public long getTotalPacketsReceived() { return totalPacketsReceived.get(); }
    public long getTotalBytesSent() { return totalBytesSent.get(); }
    public long getTotalBytesReceived() { return totalBytesReceived.get(); }
    public double getAveragePacketSize() {
        long totalPackets = getTotalPacketsSent() + getTotalPacketsReceived();
        long totalBytes = getTotalBytesSent() + getTotalBytesReceived();
        return totalPackets > 0 ? (double) totalBytes / totalPackets : 0.0;
    }
    public NetworkStatsComponent.PacketStats getServerPacketStats(String packetId) {
        return serverPacketStats.getOrDefault(packetId, new NetworkStatsComponent.PacketStats());
    }
    public NetworkStatsComponent.PacketStats getClientPacketStats(String packetId) {
        return clientPacketStats.getOrDefault(packetId, new NetworkStatsComponent.PacketStats());
    }
    public NetworkStatsComponent.PlayerPacketStats getPlayerPacketStats(String playerName) {
        return playerPacketStats.getOrDefault(playerName, new NetworkStatsComponent.PlayerPacketStats());
    }
    public ConcurrentHashMap<String, NetworkStatsComponent.PlayerPacketStats> getAllPlayerPacketStats() {
        return playerPacketStats;
    }
    public ConcurrentHashMap<String, NetworkStatsComponent.PacketStats> getAllServerPacketStats() { return serverPacketStats; }
    public ConcurrentHashMap<String, NetworkStatsComponent.PacketStats> getAllClientPacketStats() { return clientPacketStats; }
    public List<String> getTopPacketsByCount(int limit, boolean isServerBound) {
        ConcurrentHashMap<String, NetworkStatsComponent.PacketStats> statsMap =
            isServerBound ? serverPacketStats : clientPacketStats;
        return statsMap.entrySet().stream().sorted(Map.Entry.<String, NetworkStatsComponent.PacketStats>comparingByValue(
                Comparator.comparingLong(packetStats -> packetStats.count)).reversed()).limit(limit).map(Map.Entry::getKey)
            .collect(Collectors.toList());
    }
    public List<String> getTopPacketsByBytes(int limit, boolean isServerBound) {
        ConcurrentHashMap<String, NetworkStatsComponent.PacketStats> statsMap =
            isServerBound ? serverPacketStats : clientPacketStats;
        return statsMap.entrySet().stream().sorted(Map.Entry.<String, NetworkStatsComponent.PacketStats>comparingByValue(
                Comparator.comparingLong(packetStats -> packetStats.totalSize)).reversed()).limit(limit).map(Map.Entry::getKey)
            .collect(Collectors.toList());
    }
    public List<String> getTopPacketsByAvgSize(int limit, boolean isServerBound) {
        ConcurrentHashMap<String, NetworkStatsComponent.PacketStats> statsMap =
            isServerBound ? serverPacketStats : clientPacketStats;
        return statsMap.entrySet().stream().filter(entry -> entry.getValue().count > 0)
            .sorted(Map.Entry.<String, NetworkStatsComponent.PacketStats>comparingByValue(
                Comparator.comparingDouble(packetStats -> packetStats.getAverageSize())).reversed()).limit(limit)
            .map(Map.Entry::getKey).collect(Collectors.toList());
    }
    public synchronized void resetStats() {
        offlineNames.clear();
        totalPacketsSent.set(0);
        totalPacketsReceived.set(0);
        totalBytesSent.set(0);
        totalBytesReceived.set(0);
        serverPacketStats.clear();
        clientPacketStats.clear();
        playerPacketStats.clear();
    }
    public void logStats() {
        LOGGER.info("=== Network Statistics ===");
        LOGGER.info("Total packets sent: {}", getTotalPacketsSent());
        LOGGER.info("Total packets received: {}", getTotalPacketsReceived());
        LOGGER.info("Total bytes sent: {}", getTotalBytesSent());
        LOGGER.info("Total bytes received: {}", getTotalBytesReceived());
        LOGGER.info("Average packet size: {:.2f}", getAveragePacketSize());
        LOGGER.info("========================");
    }
}
