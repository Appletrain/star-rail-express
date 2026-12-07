// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.network.cy.client;
import io.wifi.starrailexpress.network.cy.model.PlayerData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
public class MergeDataManager {
    private static final Logger logger = LoggerFactory.getLogger(MergeDataManager.class);
    private Map<String, Long> versionCache;
    private AtomicLong localVersionCounter;
    private List<DataAccessClient> connectedServers;
    private boolean enableMergeSync;
    public MergeDataManager() {
        this.versionCache = new ConcurrentHashMap<>();
        this.localVersionCounter = new AtomicLong(System.currentTimeMillis());
        this.connectedServers = new ArrayList<>();
        this.enableMergeSync = false;
    }
    public void enableMergeSynchronization() {
        this.enableMergeSync = true;
        logger.info("已启用Merge同步功能");
    }
    public void disableMergeSynchronization() {
        this.enableMergeSync = false;
        logger.info("已禁用Merge同步功能");
    }
    public void addConnectedServer(DataAccessClient serverClient) {
        if (!connectedServers.contains(serverClient)) {
            connectedServers.add(serverClient);
            logger.info("已添加连接服务器: {}:{}", serverClient.getHost(), serverClient.getPort());
        }
    }
    public void removeConnectedServer(DataAccessClient serverClient) {
        connectedServers.remove(serverClient);
        logger.info("已移除连接服务器: {}:{}", serverClient.getHost(), serverClient.getPort());
    }
    public long getDataVersion(String dataId) { return versionCache.getOrDefault(dataId, 0L); }
    public void updateDataVersion(String dataId, long version) {
        versionCache.put(dataId, version);
        logger.debug("更新数据版本: {} -> {}", dataId, version);
    }
    public long generateLocalVersion() { return localVersionCounter.incrementAndGet(); }
    public boolean savePlayerDataWithMerge(DataAccessClient client, PlayerData player) {
        try {
            PlayerData serverPlayer = client.getPlayerData(player.getUuid());
            long serverVersion = getDataVersion(player.getUuid());
            if (serverPlayer == null) {
                long newVersion = generateLocalVersion();
                player.setCustomData(addVersionInfo(player.getCustomData(), newVersion));
                boolean result = client.savePlayerData(player);
                if (result) {
                    updateDataVersion(player.getUuid(), newVersion);
                    syncToOtherServers(client, player, newVersion);
                }
                return result;
            }
            long localVersion = extractVersionFromData(player.getCustomData());
            long currentServerVersion = extractVersionFromData(serverPlayer.getCustomData());
            if (localVersion < currentServerVersion) {
                logger.warn("检测到版本冲突，本地版本{} < 服务器版本{}，执行合并操作", localVersion, currentServerVersion);
                PlayerData mergedPlayer = mergePlayerData(serverPlayer, player);
                long mergedVersion = generateLocalVersion();
                mergedPlayer.setCustomData(addVersionInfo(mergedPlayer.getCustomData(), mergedVersion));
                boolean result = client.savePlayerData(mergedPlayer);
                if (result) {
                    updateDataVersion(player.getUuid(), mergedVersion);
                    syncToOtherServers(client, mergedPlayer, mergedVersion);
                }
                return result;
            } else {
                long newVersion = generateLocalVersion();
                player.setCustomData(addVersionInfo(player.getCustomData(), newVersion));
                boolean result = client.savePlayerData(player);
                if (result) {
                    updateDataVersion(player.getUuid(), newVersion);
                    syncToOtherServers(client, player, newVersion);
                }
                return result;
            }
        } catch (Exception e) {
            logger.error("合并保存玩家数据失败", e);
            return false;
        }
    }
    private PlayerData mergePlayerData(PlayerData serverData, PlayerData localData) {
        PlayerData merged = new PlayerData();
        merged.setUuid(localData.getUuid());
        merged.setUsername(localData.getUsername());
        if (serverData.getLastLogin() != null && localData.getLastLogin() != null) {
            long serverTime = Long.parseLong(serverData.getLastLogin());
            long localTime = Long.parseLong(localData.getLastLogin());
            merged.setLastLogin(serverTime > localTime ? serverData.getLastLogin() : localData.getLastLogin());
        } else {
            merged.setLastLogin(serverData.getLastLogin() != null ? serverData.getLastLogin() : localData.getLastLogin());
        }
        merged.setPlaytimeMinutes(Math.max(serverData.getPlaytimeMinutes(), localData.getPlaytimeMinutes()));
        merged.setLastIp(serverData.getLastIp() != null ? serverData.getLastIp() : localData.getLastIp());
        merged.setCustomData(serverData.getCustomData() != null ? serverData.getCustomData() : localData.getCustomData());
        return merged;
    }
    private String addVersionInfo(String customData, long version) {
        try {
            if (customData == null || customData.isEmpty()) {
                return "{\"__version__\":" + version + "}";
            }
            return "{\"data\":\"" + customData + "\",\"__version__\":" + version + "}";
        } catch (Exception e) { return customData; }
    }
    private long extractVersionFromData(String customData) {
        try {
            if (customData == null || customData.isEmpty() || !customData.contains("__version__"))
                return 0L;
            int startIndex = customData.indexOf("__version__\":") + 12;
            int endIndex = customData.indexOf(",", startIndex);
            if (endIndex == -1) endIndex = customData.indexOf("}", startIndex);
            if (endIndex != -1) { return Long.parseLong(customData.substring(startIndex, endIndex).trim()); }
            return 0L;
        } catch (Exception e) { return 0L; }
    }
    private void syncToOtherServers(DataAccessClient sourceClient, PlayerData player, long version) {
        if (!enableMergeSync || connectedServers.isEmpty()) return;
        logger.debug("开始同步数据到{}个连接的服务器", connectedServers.size());
        for (DataAccessClient server : connectedServers) {
            try {
                if (server != sourceClient && server.isConnected()) {
                    PlayerData syncPlayer = new PlayerData(player.getUuid(), player.getUsername());
                    syncPlayer.setPlaytimeMinutes(player.getPlaytimeMinutes());
                    syncPlayer.setLastLogin(player.getLastLogin());
                    syncPlayer.setLastIp(player.getLastIp());
                    syncPlayer.setCustomData(addVersionInfo(player.getCustomData(), version));
                    boolean result = server.savePlayerData(syncPlayer);
                    if (result) {
                        logger.debug("成功同步到服务器: {}:{}", server.getHost(), server.getPort());
                    } else {
                        logger.warn("同步到服务器失败: {}:{}", server.getHost(), server.getPort());
                    }
                }
            } catch (Exception e) {
                logger.error("同步到服务器时发生错误: {}:{}", server.getHost(), server.getPort(), e);
            }
        }
    }
    public int getConnectedServerCount() { return connectedServers.size(); }
}
