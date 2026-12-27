// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.record;
import io.wifi.starrailexpress.contract.record.MatchRecordStorageSpi;
import io.wifi.starrailexpress.game.GameLifecycleManager;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.replay.GameReplayData;
import io.wifi.starrailexpress.api.replay.GameReplayManager;
import io.wifi.starrailexpress.api.replay.ReplayTimelineEvent;
import net.exmo.sre.record.network.RecordListS2CPayload;
import net.exmo.sre.record.network.RecordReplayS2CPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
public final class MatchRecordService {
    private static final Logger logger = LoggerFactory.getLogger(MatchRecordService.class);
    private static final int DEFAULT_LIST_LIMIT = 50;
    private MatchRecordService() {
    }
    public static void recordFinishedMatch(ServerLevel level) {
        if (level == null) return;
        var request = GameLifecycleManager.currentRequest(level);
        var world = level.dimension().location();
        try {
            MatchRecordStore.provider().beforeBuild(level);
        } catch (RuntimeException | Error failure) {
            logger.warn("全局战绩准备失败，待对账。world={} request={}", world, request, failure);
            throw failure;
        }
        if (!MatchRecordStore.isAvailable()) return;
        GameReplayManager manager = SRE.REPLAY_MANAGER;
        if (manager == null || manager.currentReplayData == null) { return; }
        String attempt = "before-id";
        try {
            MatchRecord record = build(manager, manager.currentReplayData, level.registryAccess());
            record.matchId = MatchRecordStorageSpi.allocateMatchId(level).toString();
            attempt = record.matchId;
            record.matchId = MatchRecordStorageSpi.BEFORE_STORE.invoker().resolveMatchId(level, record.matchId);
            String id = record.matchId;
            attempt = id;
            MatchRecordStore.saveAsync(record).whenComplete((ok, err) -> {
                if (err != null) {
                    logger.warn("全局战绩 {} 异步保存异常，待对账。", id, err);
                } else if (Boolean.TRUE.equals(ok)) {
                    logger.info("全局战绩 {} 已保存（{} 条事件）。", id, record.events.size());
                } else {
                    logger.warn("全局战绩 {} 未确认保存，待对账。", id);
                }
            });
        } catch (Exception exception) {
            logger.warn("全局战绩 {} 构造或提交失败，待对账。world={} request={}", attempt, world, request, exception);
        }
    }
    private static MatchRecord build(GameReplayManager manager, GameReplayData data, RegistryAccess registryAccess) {
        MatchRecord record = new MatchRecord();
        record.matchId = MatchRecordStorageSpi.allocateMatchId(null).toString();
        record.createdAt = System.currentTimeMillis();
        record.winningTeam = data.getWinningTeam();
        MutableComponent title = data.getWinningTitle();
        record.winningTitleJson = title == null ? null : Component.Serializer.toJson(title, registryAccess);
        record.playerCount = data.getPlayerCount();
        Map<UUID, String> firstOldRole = new HashMap<>();
        Map<UUID, String> lastNewRole = new HashMap<>();
        for (GameReplayData.ReplayEvent event : data.getTimeline()) {
            if (event.getType() != GameReplayData.EventType.CHANGE_ROLE) { continue; }
            UUID player = event.getSourcePlayer();
            String message = event.getMessage();
            if (player == null || message == null) { continue; }
            int separator = message.indexOf("===");
            if (separator < 0) { continue; }
            firstOldRole.putIfAbsent(player, message.substring(0, separator));
            lastNewRole.put(player, message.substring(separator + 3));
        }
        Map<UUID, String> roles = data.getPlayerRoles();
        Map<UUID, Boolean> results = data.getPlayerResults();
        if (roles != null) {
            for (Map.Entry<UUID, String> entry : roles.entrySet()) {
                UUID uuid = entry.getKey();
                if (uuid == null) { continue; }
                String currentRole = lastNewRole.getOrDefault(uuid, entry.getValue());
                String oldRole = firstOldRole.get(uuid);
                if (oldRole != null && oldRole.equals(currentRole)) { oldRole = null; }
                MatchRecord.MatchPlayer player = new MatchRecord.MatchPlayer();
                player.uuid = uuid.toString();
                player.name = GameReplayManager.playerNames.getOrDefault(uuid, uuid.toString());
                player.roleId = currentRole;
                player.oldRoleId = oldRole;
                player.faction = factionOf(currentRole);
                player.won = results.get(uuid);
                record.players.add(player);
            }
        }
        for (ReplayTimelineEvent event : manager.getTimelineEvents(true)) {
            MatchRecord.MatchEvent matchEvent = new MatchRecord.MatchEvent();
            matchEvent.type = event.type() == null ? "CUSTOM_EVENT" : event.type().name();
            matchEvent.relativeTimestamp = event.relativeTimestamp();
            matchEvent.actorName = event.actor() == null ? null : event.actor().name();
            matchEvent.textJson = event.text() == null
                    ? null
                    : Component.Serializer.toJson(event.text(), registryAccess);
            matchEvent.hidden = event.hidden();
            record.events.add(matchEvent);
        }
        MatchRecordStore.provider().enrich(data, record, registryAccess);
        return record;
    }
    private static int factionOf(String roleId) {
        if (roleId == null) { return -1; }
        ResourceLocation id = ResourceLocation.tryParse(roleId);
        if (id == null) { return -1; }
        SRERole role = TMMRoles.ROLES.get(id);
        return role == null ? -1 : PlayerRoleWeightManager.getRoleType(role);
    }
    public static void openListWindow(ServerPlayer player, int offset, int limit) {
        if (player == null) { return; }
        MinecraftServer server = player.getServer();
        int requested = limit <= 0 ? DEFAULT_LIST_LIMIT : limit;
        int safeOffset = Math.max(0, offset);
        MatchRecordStore.listWindowAsync(safeOffset, requested).whenComplete((page, err) -> {
            if (server == null) { return; }
            server.execute(() -> {
                if (!isOnline(server, player)) { return; }
                if (err != null || page == null) {
                    ServerPlayNetworking.send(player, new RecordListS2CPayload(safeOffset, 0, "[]"));
                    return;
                }
                ServerPlayNetworking.send(player, new RecordListS2CPayload(page.offset(), page.total(),
                        MatchRecord.summaryListToJson(page.items())));
            });
        });
    }
    public static void openReplayFor(ServerPlayer player, String matchId) {
        if (player == null || matchId == null) { return; }
        MinecraftServer server = player.getServer();
        MatchRecordStore.loadAsync(matchId).whenComplete((record, err) -> {
            if (server == null) { return; }
            server.execute(() -> {
                if (!isOnline(server, player)) { return; }
                String json = (err != null || record == null || record.isEmpty())
                        ? ""
                        : record.get().toJson();
                var payload = new RecordReplayS2CPayload(matchId, json);
                if (!MatchRecordStore.provider().send(player, payload)) ServerPlayNetworking.send(player, payload);
            });
        });
    }
    private static boolean isOnline(MinecraftServer server, ServerPlayer player) {
        return server.getPlayerList().getPlayer(player.getUUID()) != null;
    }
}
