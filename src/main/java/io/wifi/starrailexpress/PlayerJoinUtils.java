// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress;
import io.wifi.starrailexpress.contract.combat.PlayerEliminationEvents;
import io.wifi.starrailexpress.contract.match.GameLifecycleEvents;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import org.ladysnake.cca.api.v3.component.ComponentProvider;
import io.wifi.starrailexpress.api.replay.GameReplayManager;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.event.OnGameInitialized;
import io.wifi.starrailexpress.game.ServerDisconnect;
import io.wifi.starrailexpress.network.SyncMapConfigPayload;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
public class PlayerJoinUtils {
    private static final long WAITING_TIME = 100;
    public static record NewPlayerInfo(UUID player, long joinTime) {
    }
    private record PendingJoin(ServerPlayer player, ServerLevel world, long joinedAt) {}
    private static final ConcurrentHashMap<UUID, PendingJoin> pendingJoins = new ConcurrentHashMap<>();
    private static final List<Predicate<ServerPlayer>> SKIP_PREDICATES = new CopyOnWriteArrayList<>();
    public static void registerSkipPredicate(Predicate<ServerPlayer> predicate) {
        if (predicate != null) {
            SKIP_PREDICATES.add(predicate);
        }
    }
    public static boolean shouldSkip(ServerPlayer player) {
        if (player == null) {
            return true;
        }
        for (int i = 0, n = SKIP_PREDICATES.size(); i < n; i++) {
            if (SKIP_PREDICATES.get(i).test(player)) {
                return true;
            }
        }
        return false;
    }
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(PlayerJoinUtils::tick);
        ServerDisconnect.connection((handler, server) -> SRE.REPLAY_MANAGER.onPlayerDisconnect(handler.player.getUUID()));
        // A successful revival supersedes the delayed spectator placement from login.
        PlayerEliminationEvents.AFTER_REVIVE.register(player -> pendingJoins.remove(player.getUUID()));
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(server -> pendingJoins.clear());
        OnGameInitialized.EVENT.register((t) -> {
            pendingJoins.clear();
        });
    }
    public static void onPlayerJoin(ServerPlayer serverPlayer) {
        if (shouldSkip(serverPlayer)) {
            return;
        }
        GameReplayManager.playerNames.put(serverPlayer.getUUID(), serverPlayer.getScoreboardName());
        PlayerJoinUtils.adjustPlayerPosition(serverPlayer);
        SyncMapConfigPayload.sendToPlayer(serverPlayer);
        SREGameWorldComponent.KEY.syncWith(serverPlayer, (ComponentProvider) serverPlayer.level());
        pendingJoins.put(serverPlayer.getUUID(),
                new PendingJoin(serverPlayer, serverPlayer.serverLevel(), System.currentTimeMillis()));
    }
    public static void tick(MinecraftServer server) {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, PendingJoin>> it = pendingJoins.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, PendingJoin> entry = it.next();
            UUID uuid = entry.getKey();
            PendingJoin join = entry.getValue();
            if (now - join.joinedAt() >= WAITING_TIME && pendingJoins.remove(uuid, join)) {
                ServerPlayer player = server.getPlayerList().getPlayer(uuid);
                // Rest and direct game-mode revivals also take precedence over the login snapshot.
                if (player == join.player() && player.serverLevel() == join.world()
                        && server.getLevel(join.world().dimension()) == join.world()
                        && !PlayerEliminationEvents.IS_RESTING.invoker().matches(player)
                        && (player.isSpectator() || SREGameWorldComponent.KEY.get(player.level()).getGameStatus() != GameStatus.ACTIVE)) {
                    adjustPlayerPosition(player);
                    if (player.isSpectator() && SREGameWorldComponent.KEY.get(player.level()).isRunning()) {
                        SRERoleWorldComponent.KEY.get(player.serverLevel()).syncWith(player);
                    }
                }
            }
        }
    }
    public static void adjustPlayerPosition(ServerPlayer serverPlayer) {
        if (shouldSkip(serverPlayer)) {
            return;
        }
        final var gameWorldComponent = SREGameWorldComponent.KEY.get(serverPlayer.level());
        var status = gameWorldComponent.getGameStatus();
        boolean starting = SREConfig.instance().enforceMatchGuards
                && (status == GameStatus.STARTING || status == GameStatus.INITIATING);
        if (starting && GameLifecycleEvents.ON_CONFIRMED_ROSTER.invoker().test(serverPlayer)) return;
        if (starting || status == GameStatus.ACTIVE) {
            if (serverPlayer.level() instanceof ServerLevel serverWorld) {
                AreasWorldComponent areas = AreasWorldComponent.KEY.get(serverWorld);
                AreasWorldComponent.PosWithOrientation spectatorSpawnPos = areas.getSpectatorSpawnPos();
                if (spectatorSpawnPos != null && spectatorSpawnPos.pos != null)
                    serverPlayer.teleportTo(serverWorld, spectatorSpawnPos.pos.x(), spectatorSpawnPos.pos.y(),
                        spectatorSpawnPos.pos.z(), spectatorSpawnPos.yaw, spectatorSpawnPos.pitch);
                serverPlayer.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            }
        } else {
            if (serverPlayer.level() instanceof ServerLevel serverWorld) {
                BlockPos spawn = serverWorld.getSharedSpawnPos();
                float angle = serverWorld.getSharedSpawnAngle();
                serverPlayer.teleportTo(serverWorld, spawn.getX(), spawn.getY(), spawn.getZ(), angle, 0);
                // PlayerConnectionHooks clears once on login. Position retries must preserve restored items.
                if (!serverPlayer.isCreative())
                    serverPlayer.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
            }
        }
    }
}
