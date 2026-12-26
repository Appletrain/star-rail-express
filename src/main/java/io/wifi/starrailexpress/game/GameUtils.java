// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;
import io.wifi.starrailexpress.api.SwallowEvents;
import io.wifi.starrailexpress.contract.match.PlayerRuleEvents;
import io.wifi.starrailexpress.contract.match.GameLifecycleEvents;
import io.wifi.starrailexpress.contract.combat.PlayerEliminationEvents;
import io.wifi.starrailexpress.contract.role.RoleCatalogBridgeSpi;
import io.wifi.StarRailExpressID;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.*;
import io.wifi.starrailexpress.api.registry.RoleChanges;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.compat.TrainVoicePlugin;
import io.wifi.starrailexpress.content.command.AutoShutdownWhenNotRunningCommand;
import io.wifi.starrailexpress.content.command.ListRoleInRoundCommand;
import io.wifi.starrailexpress.content.command.StaminaCommand;
import io.wifi.starrailexpress.content.entity.FirecrackerEntity;
import io.wifi.starrailexpress.content.entity.NoteEntity;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameInitialized;
import io.wifi.starrailexpress.event.OnGameStarted;
import io.wifi.starrailexpress.event.OnTrainAreaHaveReseted;
import io.wifi.starrailexpress.event.ShouldDropOnDeath;
import io.wifi.starrailexpress.game.ServerTaskInfoClasses.ServerTaskInfo;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.index.TMMBlocks;
import io.wifi.starrailexpress.index.TMMEntities;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.network.CloseUiPayload;
import io.wifi.starrailexpress.network.original.AnnounceEndingPayload;
import io.wifi.starrailexpress.progression.ProgressionDataManager;
import io.wifi.starrailexpress.stats.PlayerStats;
import io.wifi.starrailexpress.stats.PlayerStatsManager;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.SRENetworkMessageUtils;
import net.exmo.sre.subtitle.SubtitleS2CPayload;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.impl.util.log.Log;
import net.fabricmc.loader.impl.util.log.LogCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.commands.ListRolesCommand;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.harpymodloader.events.ResetPlayerEvent;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.component.DefibrillatorComponent;
import org.agmas.noellesroles.content.item.LetterItem;
import org.agmas.noellesroles.content.item.RadioItem;
import org.agmas.noellesroles.game.roles.innocence.hoan_meirin.HoanMeirinFistPunchHandler;
import org.agmas.noellesroles.game.roles.neutral.mercenary.MercenaryPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.EntityClearUtils;
import org.agmas.noellesroles.utils.LocalDateData;
import org.agmas.noellesroles.utils.MCItemsUtils;
import org.agmas.noellesroles.utils.RoleUtils;
import org.agmas.noellesroles.voice.HeliumBuzzPlayerComponent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
import java.util.*;
import java.util.Map.Entry;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import static io.wifi.starrailexpress.game.GameLifecycleManager.current;
public class GameUtils {
    private static final org.slf4j.Logger LIFECYCLE = org.slf4j.LoggerFactory.getLogger("starrailexpress/lifecycle");
    public static HashMap<BlockPos, Integer> taskBlocks = new HashMap<>();
    public static ArrayList<BlockPos> resetPoints = new ArrayList<>();
    public static ArrayList<ServerTaskInfoClasses.ServerTaskInfo> serverTaskQueue = new ArrayList<>();
    public static ArrayList<ServerTaskInfoClasses.ServerTaskInfo> serverAsynTaskLists = new ArrayList<>();
    public static HashMap<UUID, PlayerKillInfo> serverCacheKillState = new HashMap<>();
    private static Set<UUID> nextForcedReadyPlayers;
    public static boolean isStartingGame = false;
    public static boolean isGameStarted = false;
    public static void recordPlayerKill(Player killer, Player victim, ResourceLocation deathReason, boolean haveDead) {
        if (victim instanceof ServerPlayer svictim) {
            if (killer == null) {
                GameUtils.recordPlayerKillServer(null, svictim, deathReason, haveDead);
            } else if (killer instanceof ServerPlayer skiller) {
                GameUtils.recordPlayerKillServer(skiller, svictim, deathReason, haveDead);
            }
        }
    }
    public static void recordPlayerKillServer(ServerPlayer killer, ServerPlayer victim, ResourceLocation deathReason,
            boolean haveDead) {
        if (victim == null)
            return;
        if (killer != null)
            serverCacheKillState.putIfAbsent(killer.getUUID(), new PlayerKillInfo());
        serverCacheKillState.putIfAbsent(victim.getUUID(), new PlayerKillInfo());
        PlayerKillInfo killerInfo = null;
        if (killer != null)
            killerInfo = serverCacheKillState.get(killer.getUUID());
        final PlayerKillInfo victimInfo = serverCacheKillState.get(victim.getUUID());
        var info = new PlayerKillResultInfo(victim.level().getGameTime(), haveDead,
                killer == null ? null : killer.getUUID(), victim.getUUID(), deathReason);
        if (killerInfo != null && killerInfo != victimInfo)
            killerInfo.recordKill(info);
        victimInfo.recordDeath(info);
    }
    public static PlayerKillInfo getPlayerKillsInfo(UUID player) {
        if (player == null)
            return null;
        return serverCacheKillState.getOrDefault(player, null);
    }
    public static PlayerKillInfo getPlayerKillsInfo(Player player) {
        if (player == null)
            return null;
        return serverCacheKillState.getOrDefault(player.getUUID(), null);
    }
    public static PlayerKillResultInfo getPlayerLastDeathInfo(UUID player) {
        if (player == null)
            return null;
        var t = serverCacheKillState.getOrDefault(player, null);
        if (t == null)
            return null;
        return t.getLastDeathInfo();
    }
    public static PlayerKillResultInfo getPlayerLastDeathInfo(Player player) {
        if (player == null)
            return null;
        return getPlayerLastDeathInfo(player.getUUID());
    }
    public static PlayerKillResultInfo getPlayerLastKillInfo(UUID player) {
        if (player == null)
            return null;
        var t = serverCacheKillState.getOrDefault(player, null);
        if (t == null)
            return null;
        return t.getLastKillInfo();
    }
    public static PlayerKillResultInfo getPlayerLastKillInfo(Player player) {
        if (player == null)
            return null;
        return getPlayerLastKillInfo(player.getUUID());
    }
    public static void teleportBackToRoom(Player player) {
        if (player == null)
            return;
        if (GameUtils.roomToPlayer.isEmpty())
            return;
        player.stopRiding();
        player.stopSleeping();
        var areas = AreasWorldComponent.KEY.get(player.level());
        Vec3 pos = GameUtils.getSpawnPos(areas, GameUtils.roomToPlayer.getOrDefault(player.getUUID(), 0));
        if (pos != null) {
            player.teleportTo(pos.x(), pos.y() + 1, pos.z());
        } else {
            if (player instanceof ServerPlayer sp) { sp.setGameMode(GameType.SPECTATOR); }
        }
    }
    public static PlayerBodyEntity spawnBodyEntity(Player victim, @Nullable Player killer, @Nullable SRERole victimRole,
            ResourceLocation deathReason, boolean saveItems) {
        return spawnBodyEntity(victim, killer, victimRole, deathReason, saveItems,
                victim.position().add(victim.getLookAngle().normalize().scale(1)), victim.getYHeadRot(), 0f);
    }
    public static PlayerBodyEntity spawnBodyEntity(Player victim, @Nullable Player killer, @Nullable SRERole victimRole,
            ResourceLocation deathReason) {
        return spawnBodyEntity(victim, killer, victimRole, deathReason, SREConfig.instance().savePlayerBodyItems,
                victim.position().add(victim.getLookAngle().normalize().scale(1)), victim.getYHeadRot(), 0f);
    }
    public static PlayerBodyEntity spawnBodyEntity(Player victim, @Nullable Player killer, @Nullable SRERole victimRole,
            ResourceLocation deathReason, boolean saveItems, Vec3 spawnPos, float yHeadRot, float xHeadRot) {
        if (victim == null)
            return null;
        PlayerBodyEntity body = TMMEntities.PLAYER_BODY.create(victim.level());
        if (body != null) {
            double scale = victim.getAttributeValue(Attributes.SCALE);
            victim.stopRiding();
            victim.stopSleeping();
            body.getAttribute(Attributes.SCALE).setBaseValue(scale);
            PlayerBodyEntityComponent bodycca = body.getComponent();
            if (killer != null) { bodycca.setKillerUuid(killer.getUUID(), false); }
            bodycca.setDeathReason(deathReason.toString(), false);
            body.setPlayerUuid(victim.getUUID());
            bodycca.setOwnerName(victim.getScoreboardName(), false);
            body.moveTo(spawnPos.x(), victim.getY(), spawnPos.z(), yHeadRot, xHeadRot);
            body.setYRot(victim.getYHeadRot());
            body.setYHeadRot(victim.getYHeadRot());
            victim.level().addFreshEntity(body);
            if (saveItems) { body.setCorpseInventoryFromPlayerInventory(victim.getInventory(), false); }
            var role = victimRole;
            if (role == null) { role = RoleUtils.getPlayerRole(victim); }
            if (role != null) { bodycca.playerRole = role.identifier(); }
            bodycca.sync();
        }
        return body;
    }
    public static void teleportToRandomRoom(Player player) {
        if (player == null)
            return;
        var areas = AreasWorldComponent.KEY.get(player.level());
        if (areas == null)
            return;
        List<Integer> rooms = new ArrayList<>();
        for (int room = 1; room <= areas.getRoomCount(); room++) {
            if (GameUtils.getSpawnPos(areas, room) != null) { rooms.add(room); }
        }
        if (rooms.isEmpty()) {
            if (player instanceof ServerPlayer sp) { sp.setGameMode(GameType.SPECTATOR); }
            return;
        }
        if (rooms.size() > 1) { rooms.remove((Integer) GameUtils.roomToPlayer.getOrDefault(player.getUUID(), 0)); }
        int picked = rooms.get(player.getRandom().nextInt(rooms.size()));
        Vec3 pos = GameUtils.getSpawnPos(areas, picked);
        if (pos != null) { player.teleportTo(pos.x(), pos.y() + 1, pos.z()); }
    }
    public static void recordPlayerStats(ServerLevel serverWorld, SREGameWorldComponent gameComponent,
            ArrayList<ServerPlayer> readyPlayerList) {
        for (ServerPlayer player : readyPlayerList) {
            PlayerStats stats = PlayerStatsManager.get(player);
            stats.incrementTotalGamesPlayed();
            SRERole playerRole = gameComponent.getRole(player);
            if (playerRole != null) {
                stats.getOrCreateRoleStats(playerRole.identifier()).incrementTimesPlayed();
                if (playerRole.isVigilanteTeam()) {
                    stats.incrementTotalSheriffGames();
                } else if (playerRole.canUseKiller()) {
                    stats.incrementTotalKillerGames();
                } else if (playerRole.isNeutrals()) {
                    stats.incrementTotalNeutralGames();
                } else if (playerRole.isInnocent() && !playerRole.isVigilanteTeam()) { stats.incrementTotalCivilianGames(); }
            }
        }
    }
    public static void limitPlayerToBox(ServerPlayer player, AABB box) {
        Vec3 playerPos = player.position();
        Vec3 teleportPos = playerPos;
        if (!box.contains(playerPos)) {
            double x = playerPos.x();
            double y = playerPos.y();
            double z = playerPos.z();
            double bounceFactor = 0.2;
            if (z < box.minZ - 50) {
                z = box.minZ - 50;
                player.setDeltaMovement(player.getDeltaMovement().add(0, 0, bounceFactor));
            }
            if (z > box.maxZ + 50) {
                z = box.maxZ + 50;
                player.setDeltaMovement(player.getDeltaMovement().add(0, 0, -bounceFactor));
            }
            if (y < box.minY - 20) {
                y = box.minY - 20;
                player.setDeltaMovement(player.getDeltaMovement().add(0, bounceFactor, 0));
            }
            if (y > box.maxY + 20) {
                y = box.maxY + 20;
                player.setDeltaMovement(player.getDeltaMovement().add(0, -bounceFactor, 0));
            }
            if (x < box.minX - 50) {
                x = box.minX - 50;
                player.setDeltaMovement(player.getDeltaMovement().add(bounceFactor, 0, 0));
            }
            if (x > box.maxX + 50) {
                x = box.maxX + 50;
                player.setDeltaMovement(player.getDeltaMovement().add(-bounceFactor, 0, 0));
            }
            teleportPos = new Vec3(x, y, z);
        }
        if (!teleportPos.equals(playerPos)) { player.teleportTo(teleportPos.x(), teleportPos.y(), teleportPos.z()); }
    }
    public static void executeCommand(CommandSourceStack source, String command) {
        try {
            source.getServer().getCommands().performPrefixedCommand(source, command);
        } catch (Exception e) { Log.warn(LogCategory.GENERAL, "Failed to execute: " + command + ", error: " + e.getMessage()); }
    }
    public static void startGame(ServerLevel world, GameMode gameMode, int time) {
        if (isStartingGame || current() != null) return;
        if (SRE.isLobby || SREGameWorldComponent.KEY.get(world).getGameStatus() != SREGameWorldComponent.GameStatus.INACTIVE) {
            clearForcedReadyPlayers();
            return;
        }
        beginStart(world, gameMode, time);
        GameSession start = current();
        try {
            if (!allowStart(start, false)) {
                cancelPendingStart(start, null);
                return;
            }
            AreasWorldComponent areas = AreasWorldComponent.KEY.get(world);
            boolean loaded = areas.mapName == null ? MapManager.loadRandomMap(world) : MapManager.loadMap(world, areas.mapName);
            if (current() != start) return;
            if (!loaded) {
                cancelPendingStart(start, null);
                return;
            }
            MapResetManager.loadArea(world);
            if (current() != start) return;
            if (areas.areasSettings.noReset) {
                resetEntities(world);
                if (current() == start) trueStartGame(world, gameMode, time);
            } else if (areas.areasSettings.mustCopy || resetPoints.isEmpty() || SREConfig.instance().enableAutoTrainReset) {
                queueResetTask(null, new ServerTaskInfoClasses.FullTrainResetTask(areas, world, gameMode, time));
            } else {
                queueResetTask(null, new ServerTaskInfoClasses.OnlySomeBlockResetTask(resetPoints, world, gameMode, time, areas));
            }
        } catch (RuntimeException | Error failure) {
            cancelPendingStart(start, failure);
            throw failure;
        }
    }
    static void beginStart(ServerLevel world, GameMode gameMode, int time) {
        GameLifecycleManager.prepare(world, gameMode, time, nextForcedReadyPlayers);
        nextForcedReadyPlayers = null;
    }
    static boolean ownsStartTask(ServerTaskInfo task) {
        GameSession session = current();
        return session != null && session.preparing() && session.task == task && (task == null || !task.cancelled);
    }
    static void queueResetTask(ServerTaskInfo previous, ServerTaskInfo next) {
        if (!ownsStartTask(previous)) return;
        current().task = next;
        serverTaskQueue.addLast(next);
    }
    static ServerTaskInfoClasses.SchedulerTask startConfirmationTask() {
        GameSession owner = current();
        return new ServerTaskInfoClasses.SchedulerTask(5, () -> {
            if (owner != null && current() == owner && owner.task != null
                    && ownsStartTask(owner.task) && owner.task.finished && serverTaskQueue.contains(owner.task)) {
                trueStartGame(owner.world, owner.mode, owner.time);
            }
        });
    }
    private static void releaseStart() {
        GameLifecycleManager.release();
        clearForcedReadyPlayers();
    }
    public static void resetServerState() {
        var cleanup = new GameLifecycleManager.Cleanup();
        GameLifecycleManager.invalidateServerTasks();
        cleanup.run(GameUtils::releaseStart);
        cleanup.run(GameLifecycleManager::clearPostRoundTasks);
        isGameStarted = false;
        for (ServerTaskInfo pending : List.copyOf(serverTaskQueue)) {
            pending.cancelled = true;
            cleanup.run(pending::dispose);
        }
        serverTaskQueue.clear();
        for (ServerTaskInfo asyncTask : List.copyOf(serverAsynTaskLists)) {
            asyncTask.cancelled = true;
            cleanup.run(asyncTask::dispose);
        }
        serverAsynTaskLists.clear();
        serverCacheKillState.clear();
        taskBlocks.clear();
        org.agmas.noellesroles.utils.MapScannerManager.clearMemoryCache();
        MapContentVersion.clearServerCaches();
        ChunkSectionPaletteResetEngine.invalidateAll();
        ChunkSectionPaletteResetEngine.resetStats();
        resetPoints.clear();
        roomToPlayer.clear();
        startTime = 0;
        chunksToClearEntities.clear();
        chunksToClearEntitiesDeadline = 0;
        MapManager.last_start_map = "";
        AutoShutdownWhenNotRunningCommand.autoShutdownWhenGameNotRunning = false;
        TeamKillViolationHandler.clearAllRecords();
        cleanup.rethrow();
    }
    private static boolean allowStart(GameSession start, boolean confirmation) {
        start.checkingStart = true;
        try {
            return GameLifecycleEvents.RESERVE_START.invoker().reserve(start.world, start.request, confirmation)
                    && current() == start && start.preparing()
                    && GameLifecycleEvents.ALLOW_START.invoker().allow(start.world, confirmation)
                    && current() == start && start.preparing();
        } finally {
            start.checkingStart = false;
        }
    }

    static void cancelPendingStart(GameSession owner, Throwable failure) {
        if (owner == null || current() != owner || !owner.preparing()) return;
        resolveStart(owner, false, failure);
    }

    private static void resolveStart(GameSession start, boolean started, Throwable failure) {
        if (start.startResolved || current() != start) return;
        start.startResolved = true;
        var cleanup = new GameLifecycleManager.Cleanup();
        if (failure != null) cleanup.record(failure);
        if (!started) {
            if (start.awaitingInitialization()) {
                cleanup.run(() -> rollbackInitialization(start.world, SREGameWorldComponent.KEY.get(start.world)));
            } else {
                cleanup.run(() -> GameLifecycleManager.cancel(start));
                if (current() == start) releaseStart();
            }
        }
        try {
            GameLifecycleEvents.START_RESOLVED.invoker().resolve(start.world, start.request, started);
        } catch (RuntimeException | Error listener) {
            if (started && listener instanceof RuntimeException) {
                LIFECYCLE.error("Listener failed after committing start {}", start.request, listener);
            } else cleanup.record(listener);
        }
        try {
            if (failure != null) GameLifecycleEvents.START_FAILED.invoker().failed(start.world, failure);
            else GameLifecycleEvents.START_CONFIRMED.invoker().confirmed(start.world, started);
        } catch (RuntimeException | Error listener) {
            if (started && listener instanceof RuntimeException) {
                LIFECYCLE.error("Legacy listener failed after committing start {}", start.request, listener);
            } else cleanup.record(listener);
        }
        cleanup.rethrow();
    }
    public static PlayerBodyEntity findPlayerBodyEntity(ServerPlayer player) {
        UUID targetId = player.getUUID();
        List<? extends PlayerBodyEntity> matched = player.serverLevel().getEntities(
                TMMEntities.PLAYER_BODY, body -> Objects.equals(body.getPlayerUuid(), targetId));
        return matched.isEmpty() ? null : matched.getFirst();
    }
    static boolean shouldClearLoadedEntityDuringReset(net.minecraft.world.entity.Entity entity, boolean gameRunning) {
        if (!EntityClearUtils.shouldClearOnReset(entity)) {
            return false;
        }
        return !gameRunning || !WorldInteractionRules.isProtectedRoleEntity(entity);
    }
    public static void registerEventForServerTickForDoingResetTasks() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (chunksToClearEntities.isEmpty())
                return;
            if (world.getGameTime() > chunksToClearEntitiesDeadline) {
                chunksToClearEntities.clear();
                return;
            }
            if (!chunksToClearEntities.contains(entity.chunkPosition()))
                return;
            SREGameWorldComponent game = SREGameWorldComponent.KEY.maybeGet(world).orElse(null);
            boolean gameRunning = game != null && game.isRunning();
            if (shouldClearLoadedEntityDuringReset(entity, gameRunning)) {
                world.getServer().execute(() -> {
                    if (!entity.isRemoved())
                        entity.discard();
                });
            }
        });
        ServerTickEvents.START_SERVER_TICK.register(GameUtils::tickServerTasks);
    }
    static void tickServerTasks(MinecraftServer server) {
        ResetTickBudget.beginTick();
        try {
            tickResetQueue(server);
            if (serverAsynTaskLists.isEmpty()) return;
            for (var task : List.copyOf(serverAsynTaskLists)) {
                if (!task.finished && task.canRun() && task.onTick(server)) {
                    task.finished = true;
                    if (task.canRun()) task.onFinished();
                }
            }
            discardFinished(serverAsynTaskLists);
        } finally {
            ResetTickBudget.endTick();
        }
    }
    static void tickResetQueue(MinecraftServer server) {
        ResetTickBudget.beginTick();
        try {
            GameSession session = current();
            if (session != null && session.task != null) {
                ServerTaskInfo task = session.task;
                if (task.cancelled || task.finished || !serverTaskQueue.contains(task)) cancelPendingStart(session, null);
                else if (++session.preparingTicks > MAX_PREPARING_TICKS) {
                    LIFECYCLE.warn("Start {} timed out after {} ticks", session.request, MAX_PREPARING_TICKS);
                    cancelPendingStart(session, null);
                }
            }
            if (serverTaskQueue.isEmpty()) return;
            ServerTaskInfo task = serverTaskQueue.getFirst();
            GameSession owner = current() != null && current().task == task ? current() : null;
            try {
                if (!task.finished && task.canRun() && task.onTick(server)) {
                    task.finished = true;
                    if (task.canRun()) task.onFinished();
                }
            } catch (RuntimeException | Error failure) {
                if (owner != null && current() == owner) {
                    cancelPendingStart(owner, failure);
                } else {
                    task.cancelled = true;
                    serverTaskQueue.remove(task);
                    try { task.dispose(); }
                    catch (RuntimeException | Error cleanup) {
                        if (cleanup != failure) failure.addSuppressed(cleanup);
                    }
                }
                throw failure;
            } finally {
                try {
                    discardFinished(serverTaskQueue);
                } finally {
                    if (owner != null && current() == owner && owner.task == task && !serverTaskQueue.contains(task)) {
                        cancelPendingStart(owner, null);
                    }
                }
            }
        } finally {
            ResetTickBudget.endTick();
        }
    }
    private static void discardFinished(List<ServerTaskInfo> queue) {
        var cleanup = new GameLifecycleManager.Cleanup();
        for (var task : List.copyOf(queue)) {
            if ((task.finished || !task.canRun()) && queue.remove(task)) {
                if (!task.finished) LIFECYCLE.debug("Discarding {} task {}", task.dropReason(), task.getClass().getName());
                cleanup.run(task::dispose);
            }
        }
        cleanup.rethrow();
    }
    // Bound the lifetime of a stalled preparation, including hand-offs between reset tasks.
    static final int MAX_PREPARING_TICKS = io.wifi.starrailexpress.contract.match.RoundTime.ticks(5, 0);

    public static void trueStartGame(ServerLevel world, GameMode gameMode, int time) {
        if (current() != null && !current().acceptsConfirmation(world, gameMode, time)) return;
        if (current() == null && (SRE.isLobby || SREGameWorldComponent.KEY.get(world).getGameStatus()
                != SREGameWorldComponent.GameStatus.INACTIVE)) return;
        if (current() == null) beginStart(world, gameMode, time);
        GameSession start = current();
        try {
            if (!allowStart(start, true) || SRE.isLobby) return;
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(world);
            if (game.getGameStatus() != SREGameWorldComponent.GameStatus.INACTIVE) return;
            if (!hasEnoughPlayers(world, gameMode, getStartingPlayers(world))) return;
            executeFunction(world.getServer().createCommandSourceStack(), "harpymodloader:early_start_game");
            executeFunction(world.getServer().createCommandSourceStack(),
                    "harpymodloader:early_start_game_" + MapManager.last_start_map);
            for (ServerPlayer player : world.getServer().getPlayerList().getPlayers()) {
                ServerPlayNetworking.send(player, new CloseUiPayload());
            }
            RefugeeComponent.KEY.get(world).reset();
            SREGameTimeComponent timer = SREGameTimeComponent.KEY.get(world);
            if (current() != start) return;
            GameLifecycleManager.confirm(start, game.gameMode, timer.getResetTime());
            game.gameMode = gameMode;
            timer.setResetTime(time);
            game.setGameStatus(SREGameWorldComponent.GameStatus.STARTING);
            resolveStart(start, true, null);
        } catch (RuntimeException | Error failure) {
            resolveStart(start, false, failure);
            throw failure;
        } finally {
            cancelPendingStart(start, null);
        }
    }
    private static boolean hasEnoughPlayers(ServerLevel world, GameMode mode, List<ServerPlayer> players) {
        if (players.size() >= mode.minPlayerCount) return true;
        for (ServerPlayer player : world.getServer().getPlayerList().getPlayers()) {
            player.displayClientMessage(Component.translatable("game.start_error.not_enough_players", mode.minPlayerCount), true);
        }
        return false;
    }
    public static void stopGame(ServerLevel world) {
        stopWithWinner(world, null, () -> {});
    }

    /** Compatibility callers may submit during AllowGameEnd. The mode owns the single stop attempt. */
    public static boolean requestEnd(ServerLevel world, RoundOutcome outcome) {
        if (EndEvaluation.collect(world, outcome)) return false;
        return requestEnd(world, outcome, List.of());
    }

    static boolean requestEnd(ServerLevel world, RoundOutcome outcome, List<Runnable> accepted) {
        var component = SREGameWorldComponent.KEY.get(world);
        if (component.getGameStatus() == SREGameWorldComponent.GameStatus.STOPPING) return false;
        stopWithWinner(world, outcome.key() == null ? null : WinnerIds.canonical(outcome.key()), () -> {
            outcome.publish(world);
            accepted.forEach(Runnable::run);
        });
        return component.getGameStatus() == SREGameWorldComponent.GameStatus.STOPPING;
    }

    /** Host bridge for explicit winner sets. No component mutation while evaluating or on denial. */
    public static void requestCustomEnd(ServerLevel world, String key, int color, List<UUID> winners,
                                        @Nullable Component reason) {
        if (SREGameWorldComponent.KEY.get(world).getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) return;
        requestEnd(world, new RoundOutcome(WinStatus.CUSTOM, key, color, winners, false, null, reason));
    }

    public static void afterEndApproval(ServerLevel world, Runnable action) {
        EndEvaluation.afterApproval(world, action);
    }

    public static String canonicalWinner(String key) { return WinnerIds.canonical(key); }
    public static boolean specialWinner(ResourceLocation role, WinStatus status) { return WinnerIds.matches(role, status); }

    public static boolean legacyCoWinner(Player player, String key) {
        if (CustomWinnersPredicates.isEmpty()) return false;
        var path = WinnerIds.legacyPath(key, TMMRoles.ROLES.keySet());
        if (path.isEmpty()) return false;
        var entry = Map.entry(player, path.get());
        return CustomWinnersPredicates.stream().anyMatch(predicate -> predicate != null && predicate.test(entry));
    }

    private static boolean stopping;
    private static boolean finalizing;

    public static void stopWithWinner(ServerLevel world, @Nullable String winnerId, Runnable publishWinner) {
        if (stopping || finalizing || EndEvaluation.deferLegacy(world, winnerId, publishWinner)
                || !GameLifecycleManager.canFinish(world)) return;
        SREGameWorldComponent component = SREGameWorldComponent.KEY.get(world);
        var status = component.getGameStatus();
        if (status == SREGameWorldComponent.GameStatus.STOPPING) return;
        var owner = current();
        if (status == SREGameWorldComponent.GameStatus.INACTIVE && (owner == null || !owner.preparing())) return;
        stopping = true;
        try {
            if (!GameLifecycleEvents.ALLOW_STOP.invoker().allow(world, winnerId)) return;
            if (owner != current() || component.getGameStatus() != status) return;
            // The v2 pre-stop hook runs before any result publication. If it throws, this round can retry.
            GameLifecycleEvents.BEFORE_STOP.invoker().run(world);
            if (owner != current() || component.getGameStatus() != status) return;
            if (status == SREGameWorldComponent.GameStatus.INACTIVE) {
                cancelPendingStart(owner, null);
                return;
            }
            if (status == SREGameWorldComponent.GameStatus.STARTING || (owner != null && owner.awaitingInitialization())) {
                stopping = false;
                finalizeGame(world);
                return;
            }
            if (!GameLifecycleManager.beginStop(world, component)) return;
            try {
                publishWinner.run();
                world.players().forEach(serverPlayer -> {
                    serverPlayer.addEffect(new MobEffectInstance(ModEffects.INVINCIBLE, 80, 0, false, false, false));
                    serverPlayer.addEffect(new MobEffectInstance(ModEffects.USED_BANED, 80, 0, false, false, false));
                });
                SREWorldBlackoutComponent.KEY.get(world).reset();
                RoundCleanup.onWorld(world, RoundCleanup.Stage.BEFORE_STOP);
                component.setGameStatus(SREGameWorldComponent.GameStatus.STOPPING);
                component.getModeRuntime().stopGame(world);
            } catch (RuntimeException | Error failure) {
                stopping = false;
                try { finalizeGame(world); }
                catch (RuntimeException | Error cleanup) {
                    if (cleanup != failure) failure.addSuppressed(cleanup);
                }
                throw failure;
            }
        } finally {
            stopping = false;
        }
    }
    public static void executeFunction(MinecraftServer server, int permission, String function) {
        try {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPermission(permission),
                    "function " + function);
        } catch (Exception e) {
            Log.warn(LogCategory.GENERAL, "Failed to execute function: " + function + ", error: " + e.getMessage());
        }
    }
    public static void executeFunction(CommandSourceStack source, String function) {
        try {
            source.getServer().getCommands().performPrefixedCommand(source, "function " + function);
        } catch (Exception e) {
            Log.warn(LogCategory.GENERAL, "Failed to execute function: " + function + ", error: " + e.getMessage());
        }
    }
    public static void initializeGame(ServerLevel serverWorld) {
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverWorld);
        GameSession start = GameLifecycleManager.beginInitialization(serverWorld, gameComponent);
        if (start == null) return;
        try {
            GameLifecycleEvents.BEFORE_INITIALIZE.invoker().run(serverWorld);
            if (current() != start) return;
            ArrayList<ServerPlayer> readyPlayerList = new ArrayList<>(getStartingPlayers(serverWorld));
            if (SRE.isLobby || !hasEnoughPlayers(serverWorld, gameComponent.getGameMode(), readyPlayerList)) {
                finalizeGame(serverWorld);
                return;
            }
            gameComponent.looseEndWinner = null;
            SREGameRoundEndComponent.KEY.get(serverWorld).resetForNewGame();
            OnGameInitialized.EVENT.invoker().onGameInitialized(serverWorld);
            if (current() != start) return;
            isGameStarted = false;
            SRERole.resetStatic();
            var packet = ListRolesCommand.getRoleAndModifierEnableInfoPacket(false);
            for (var player : serverWorld.players()) { ServerPlayNetworking.send(player, packet); }
            HoanMeirinFistPunchHandler.PUNCH_RECORDS.clear();
            RadioItem.RADIO_GROUP.clear();
            gameComponent.isSkillAvailable = true;
            RoleMethodDispatcher.onStartGame(serverWorld);
            if (current() != start) return;
            start.setParticipants(readyPlayerList);
            gameComponent.setStartingPlayerCount(start.participants.size());
            clearForcedReadyPlayers();
            List<ServerPlayer> players = new ArrayList<>(serverWorld.players());
            io.wifi.starrailexpress.network.ServerPacketPreconditions.clearAllRuntimeSessions();
            for (ServerPlayer player : players) {
                if (!PlayerParticipationFilter.isExcluded(player)) {
                    start.rememberPlayerMode(player);
                    player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                }
            }
            for (ServerPlayer player : readyPlayerList) { player.setGameMode(net.minecraft.world.level.GameType.ADVENTURE); }
            serverCacheKillState.clear();
            GameInitializeEvent.EVENT.invoker().initializeGame(serverWorld, gameComponent, readyPlayerList);
            if (current() != start) return;
            GameMode runtime = start.modeSession.runtime();
            runtime.beforeInitializeGame(serverWorld, gameComponent, readyPlayerList);
            if (current() != start) return;
            runtime.initializeGame(serverWorld, gameComponent, readyPlayerList);
            if (current() != start) return;
            runtime.afterInitializeGame(serverWorld, gameComponent, readyPlayerList);
            if (current() != start) return;
            gameComponent.setGameStatus(SREGameWorldComponent.GameStatus.ACTIVE);
            if (current() != start) return;
            isStartingGame = false;
            runtime.gameStarted(serverWorld, gameComponent, readyPlayerList);
            if (current() != start) return;
            distributeMapInitialItems(serverWorld, readyPlayerList);
            gameComponent.playerBannedBlockTime.clear();
            OnGameStarted.EVENT.invoker().onGameStarted(serverWorld);
            if (current() != start) return;
            OnTrainAreaHaveReseted.EVENT.invoker().onWorldHaveInited(serverWorld);
            GameLifecycleManager.activate(start);
            // Initialization callbacks can abort or replace the round. Draft modes count
            // their participants separately once they have assigned the selected roles.
            if (current() == start && start.phase == GameSession.Phase.ACTIVE) {
                runtime.recordPlayerStats(serverWorld, gameComponent, readyPlayerList);
            }
        } catch (RuntimeException | Error failure) {
            try {
                if (current() == start) finalizeGame(serverWorld);
            } catch (RuntimeException | Error cleanupFailure) {
                if (cleanupFailure != failure) failure.addSuppressed(cleanupFailure);
            }
            throw failure;
        }
    }
    private static void rollbackInitialization(ServerLevel world, SREGameWorldComponent game) {
        GameSession start = current();
        boolean confirmed = start != null && start.awaitingInitialization();
        var cleanup = new GameLifecycleManager.Cleanup();
        try {
            if (confirmed) cleanup.run(() -> GameLifecycleManager.cancel(start));
            isGameStarted = false;
            cleanup.run(() -> game.getModeRuntime().resetServerState());
            if (confirmed) {
                game.gameMode = start.previousMode;
                cleanup.run(() -> SREGameTimeComponent.KEY.get(world).setResetTime(start.previousTime));
            }
            cleanup.run(() -> game.setFade(0));
            game.isSkillAvailable = false;
            game.looseEndWinner = null;
            cleanup.run(() -> game.setPlayerCount(0));
            cleanup.run(() -> game.setStartingPlayerCount(0));
            cleanup.run(() -> game.setGameStatus(SREGameWorldComponent.GameStatus.INACTIVE));
            cleanup.run(game::clearRoleMap);
            cleanup.run(() -> SREGameRoundEndComponent.KEY.get(world).resetForNewGame());
            if (confirmed) start.restorePlayerModes(cleanup);
        } finally {
            if (current() == start) releaseStart();
        }
        cleanup.rethrow();
    }
    private static void distributeMapInitialItems(ServerLevel serverWorld, List<ServerPlayer> players) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(serverWorld);
        if (areas.areasSettings.initialItems.isEmpty()) { return; }
        for (String entry : areas.areasSettings.initialItems) {
            String[] parts = entry.split(";");
            if (parts.length < 2)
                continue;
            String itemId = parts[0];
            int count;
            try {
                count = Integer.parseInt(parts[1]);
            } catch (NumberFormatException e) { continue; }
            if (count <= 0)
                continue;
            ResourceLocation itemLocation = ResourceLocation.tryParse(itemId);
            if (itemLocation == null)
                continue;
            Item item = BuiltInRegistries.ITEM.get(itemLocation);
            if (item == Items.AIR)
                continue;
            for (ServerPlayer player : players) { player.addItem(new ItemStack(item, count)); }
            SRE.LOGGER.info("Distributed map initial item: " + itemId + " x" + count + " to " + players.size() + " players");
        }
    }
    public static List<Item> cooldownItems = new ArrayList<>();
    private static final java.util.Set<Item> extraCooldownItems = new java.util.LinkedHashSet<>();
    public static void registerSafeTimeItems(Item... items) { java.util.Collections.addAll(extraCooldownItems, items); }
    public static void addItemCooldowns(ServerLevel world, int time) {
        int previous = safeTimeDepth.get();
        safeTimeDepth.set(previous + 1);
        try {
            applyItemCooldowns(world, time);
        } finally {
            if (previous == 0) safeTimeDepth.remove();
            else safeTimeDepth.set(previous);
        }
    }
    private static final ThreadLocal<Integer> safeTimeDepth = ThreadLocal.withInitial(() -> 0);
    public static boolean applyingSafeTimeCooldowns() { return safeTimeDepth.get() > 0; }
    private static void applyItemCooldowns(ServerLevel world, int time) {
        if (cooldownItems.isEmpty()) {
            BuiltInRegistries.ITEM.forEach(item -> {
                if (!(item instanceof LetterItem)) {
                    String namespace = BuiltInRegistries.ITEM.getKey(item).getNamespace();
                    if (namespace.equals(StarRailExpressID.MOD_ID) || namespace.equals(StarRailExpressID.STUPIDEXPRESS)
                            || namespace.equals(StarRailExpressID.NOELLESROLES_ROLE)) { cooldownItems.add(item); }
                }
            });
        }
        for (Item item : extraCooldownItems) if (!cooldownItems.contains(item)) cooldownItems.add(item);
        for (ServerPlayer player : world.players()) {
            var cooldowns = player.getCooldowns();
            var items = new ArrayList<>(MCItemsUtils.getItemsByTag(player.serverLevel(), TMMItemTags.GUNS));
            items.addAll(MCItemsUtils.getItemsByTag(player.serverLevel(), TMMItemTags.KNIVES));
            items.forEach((item) -> {
                cooldowns.addCooldown(item, (Integer) time);
            });
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                ItemStack invStack = player.getInventory().getItem(slot);
                if (!invStack.isEmpty()) {
                    Item invItem = invStack.getItem();
                    if (!(invItem instanceof LetterItem) && (invItem instanceof io.wifi.starrailexpress.content.item.api.SREItemProperties.TrainWeapon
                            || invItem instanceof io.wifi.starrailexpress.content.item.api.SREItemProperties.LeftClickHurtable
                            || invStack.is(TMMItemTags.KNIVES))) {
                        cooldowns.addCooldown(invItem, time);
                    }
                }
            }
            cooldowns.addCooldown(Items.BOW, time);
            cooldowns.addCooldown(Items.CLOCK, time);
            cooldowns.addCooldown(Items.TRIDENT, time);
            cooldowns.addCooldown(TMMItems.MONITOR_BROKEN, time);
            cooldowns.addCooldown(ModItems.SHORT_SHOTGUN, time);
            cooldowns.addCooldown(TMMItems.GRENADE, time);
            cooldowns.addCooldown(TMMItems.PSYCHO_MODE, time);
            cooldowns.addCooldown(TMMItems.NUNCHUCK, time);
            cooldowns.addCooldown(TMMItems.BAT, time);
            cooldowns.addCooldown(TMMItems.KNIFE, time);
            cooldowns.addCooldown(TMMItems.SNIPER_RIFLE, time);
            cooldowns.addCooldown(TMMItems.BLACKOUT, time);
            cooldownItems.forEach(item -> cooldowns.addCooldown(item, time));
            if (!player.hasEffect(ModEffects.SAFE_TIME))
                player.addEffect(new MobEffectInstance(ModEffects.SAFE_TIME, (int) (time), 0, true, false, false
                ));
            if (!player.hasEffect(ModEffects.SKILL_BANED))
                player.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, (int) (time), 0, true, false, false
                ));
        }
    }
    public static Vec3 getSpawnPos(AreasWorldComponent areas, int room) {
        Vec3 configuredPos = areas.getRoomPosition(room);
        if (configuredPos != null) { return configuredPos; }
        return null;
    }
    public static long startTime = 0;
    public static Map<UUID, Integer> roomToPlayer = new HashMap<>();
    public static void baseInitialize(ServerLevel serverWorld, SREGameWorldComponent gameComponent, List<ServerPlayer> players) {
        if (SRE.isLobby)
            return;
        gameComponent.setPlayerCount(players.size());
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(serverWorld);
        startTime = System.currentTimeMillis();
        SRETrainWorldComponent.KEY.get(serverWorld).reset();
        SREWorldBlackoutComponent.KEY.get(serverWorld).reset();
        gameComponent.resetDrawnCategories();
        serverWorld.setDayTime(areas.areasSettings.time);
        setBooleanGameRuleIfChanged(serverWorld, GameRules.RULE_KEEPINVENTORY, true);
        SREGameWorldComponent.perPlayerDarknessTime.clear();
        setBooleanGameRuleIfChanged(serverWorld, GameRules.RULE_WEATHER_CYCLE, areas.areasSettings.weatherCycle);
        switch (areas.areasSettings.weather) {
            case rain:
                serverWorld.setWeatherParameters(0, 120000, true, false);
                break;
            case thunder:
                serverWorld.setWeatherParameters(0, 120000, true, true);
                break;
            default:
                serverWorld.setWeatherParameters(120000, 0, false, false);
                break;
        }
        setBooleanGameRuleIfChanged(serverWorld, GameRules.RULE_DAYLIGHT, areas.areasSettings.daylightCycle);
        setBooleanGameRuleIfChanged(serverWorld, GameRules.RULE_MOBGRIEFING, false);
        setBooleanGameRuleIfChanged(serverWorld, GameRules.RULE_DOMOBSPAWNING, false);
        setBooleanGameRuleIfChanged(serverWorld, GameRules.RULE_ANNOUNCE_ADVANCEMENTS, false);
        setBooleanGameRuleIfChanged(serverWorld, GameRules.RULE_DO_TRADER_SPAWNING, false);
        var sleepRule = serverWorld.getGameRules().getRule(GameRules.RULE_PLAYERS_SLEEPING_PERCENTAGE);
        if (sleepRule.get() != 9999) {
            sleepRule.set(9999, serverWorld.getServer());
        }
        if (serverWorld.getDifficulty() != Difficulty.PEACEFUL) {
            serverWorld.getServer().setDifficulty(Difficulty.PEACEFUL, true);
        }
        java.util.Set<ServerPlayer> alreadyReset = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (ServerPlayer player : serverWorld.players()) {
            if (PlayerParticipationFilter.isExcluded(player)) continue;
            player.removeVehicle();
            resetPlayer(player);
            alreadyReset.add(player);
        }
        java.util.Set<ServerPlayer> activeSet = new java.util.HashSet<>(players);
        for (ServerPlayer player : serverWorld.getServer().getPlayerList().getPlayers()) {
            if (activeSet.contains(player) || PlayerParticipationFilter.isExcluded(player))
                continue;
            player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            AreasWorldComponent.PosWithOrientation spectatorSpawnPos = areas.getSpectatorSpawnPos();
            if (!GameLifecycleEvents.KEEP_START_POSITION.invoker().test(player)) {
                player.teleportTo(serverWorld, spectatorSpawnPos.pos.x(), spectatorSpawnPos.pos.y(),
                        spectatorSpawnPos.pos.z(), spectatorSpawnPos.yaw, spectatorSpawnPos.pitch);
            }
        }
        for (ServerPlayer serverPlayerEntity : players) {
            serverPlayerEntity.getInventory().clearContent();
            if (!alreadyReset.contains(serverPlayerEntity)) {
                SREPlayerMoodComponent.KEY.get(serverPlayerEntity).init();
                SREPlayerShopComponent.KEY.get(serverPlayerEntity).init();
                SREPlayerPoisonComponent.KEY.get(serverPlayerEntity).init();
                SREPlayerPsychoComponent.KEY.get(serverPlayerEntity).init();
                SREPlayerNoteComponent.KEY.get(serverPlayerEntity).init();
                io.wifi.starrailexpress.cca.DynamicShopComponent.KEY.get(serverPlayerEntity).init();
                io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent.KEY.get(serverPlayerEntity).init();
                if (!TrainVoicePlugin.isVoiceChatMissing()) { TrainVoicePlugin.resetPlayer(serverPlayerEntity.getUUID()); }
            }
            if (!serverPlayerEntity.getCooldowns().cooldowns.isEmpty()) {
                HashSet<Item> copy = new HashSet<>(serverPlayerEntity.getCooldowns().cooldowns.keySet());
                for (Item item : copy)
                    serverPlayerEntity.getCooldowns().removeCooldown(item);
            }
        }
        gameComponent.clearRoleMap(true);
        SREGameTimeComponent.KEY.get(serverWorld).reset();
        Collections.shuffle(players);
        int roomNumber = 0;
        int i = 0;
        int roomCount = areas.getRoomCount();
        for (ServerPlayer serverPlayerEntity : players) {
            ItemStack itemStack = new ItemStack(TMMItems.KEY);
            roomNumber = i % roomCount + 1;
            int finalRoomNumber = roomNumber;
            itemStack.update(DataComponents.LORE, ItemLore.EMPTY, component -> new ItemLore(Component
                    .nullToEmpty("Room " + finalRoomNumber).toFlatList(Style.EMPTY.withItalic(false).withColor(0xFF8C00))));
            serverPlayerEntity.addItem(itemStack);
            roomToPlayer.put(serverPlayerEntity.getUUID(), finalRoomNumber);
            ItemStack letter = new ItemStack(ModItems.LETTER_ITEM);
            {
                Component displayName = serverPlayerEntity.getName();
                letter.set(DataComponents.ITEM_NAME, Component.translatable("tip.n.letter.item_name", displayName)
                                .withStyle(ChatFormatting.AQUA));
                int letterColor = 0xC5AE8B;
                String tipString = "tip.n.letter.";
                letter.update(DataComponents.LORE, ItemLore.EMPTY, component -> {
                    List<Component> text = new ArrayList<>();
                    UnaryOperator<Style> stylizer = style -> style.withItalic(false).withColor(letterColor);
                    String string = displayName != null ? displayName.getString()
                            : serverPlayerEntity.getName().getString();
                    if (string.charAt(string.length() - 1) == '\uE780') { string = string.substring(0, string.length() - 1); }
                    text.add(Component.translatable(tipString + "name", string, Component.translatable(tipString + "map_name"))
                            .withStyle(stylizer));
                    text.add(Component.translatable(tipString + "room").withStyle(stylizer));
                    var date = new LocalDateData();
                    text.add(Component.translatable(tipString + "tooltip1",
                            Component.translatable(tipString + "date", date.getYear(), date.getMonth(), date.getDay()))
                            .withStyle(stylizer));
                    text.add(Component.translatable(tipString + "tooltip2").withStyle(stylizer));
                    return new ItemLore(text);
                });
            }
            letter = io.wifi.starrailexpress.sponsor.SponsorManager.decorateIntroStack(letter, serverPlayerEntity);
            serverPlayerEntity.addItem(letter);
            i++;
        }
        for (ServerPlayer player : players) {
            player.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
            if (GameLifecycleEvents.KEEP_START_POSITION.invoker().test(player)) continue;
            Vec3 pos = getSpawnPos(areas, roomToPlayer.getOrDefault(player.getUUID(), 1));
            if (pos != null) {
                player.teleportTo(pos.x(), pos.y() + 1, pos.z());
            } else {
                Vec3 pos1 = player.position().add(areas.getPlayAreaOffset());
                player.teleportTo(player.serverLevel(), pos1.x(), pos1.y() + 1, pos1.z(), Set.of(), 0, 0);
            }
        }
        gameComponent.setJumpAvailable(areas.areasSettings.canJump);
        gameComponent.setOutsideSoundsAvailable(areas.areasSettings.haveOutsideSound);
        gameComponent.setSceneOutsideSoundType(areas.areasSettings.sceneOutsideSound.name());
        for (ServerPlayer player : players) {
            var gravityAttr = player.getAttribute(Attributes.GRAVITY);
            if (gravityAttr != null) {
                AttributeModifier gravityModifier = new AttributeModifier(SRE.id("map"),
                        areas.areasSettings.gravityModifier, AttributeModifier.Operation.ADD_VALUE);
                gravityAttr.addOrReplacePermanentModifier(gravityModifier);
            }
        }
        for (String effectStr : areas.areasSettings.mobEffects) {
            if (effectStr.isEmpty())
                continue;
            try {
                String[] parts = effectStr.split(",");
                if (parts.length >= 1) {
                    ResourceLocation effectId = ResourceLocation.parse(parts[0]);
                    int level = parts.length >= 2 ? Integer.parseInt(parts[1]) : 0;
                    var effectHolder = BuiltInRegistries.MOB_EFFECT.getHolder(effectId).orElse(null);
                    if (effectHolder != null) {
                        for (ServerPlayer player : players) {
                            player.addEffect(new MobEffectInstance(effectHolder, Integer.MAX_VALUE, level, true, false, false));
                        }
                        SRE.LOGGER.info("Applied global effect: " + effectStr);
                    } else { SRE.LOGGER.warn("Unknown effect: " + effectId); }
                }
            } catch (Exception e) { SRE.LOGGER.error("Failed to apply effect: " + effectStr, e); }
        }
    }
    public static void setForcedReadyPlayers(Collection<UUID> playerIds) {
        if (isStartingGame || current() != null) return;
        nextForcedReadyPlayers = playerIds == null || playerIds.isEmpty() ? null : new LinkedHashSet<>(playerIds);
    }
    public static void clearForcedReadyPlayers() {
        nextForcedReadyPlayers = null;
        if (current() != null) current().forcedReadyPlayers = null;
    }
    static Set<UUID> forcedReadyPlayers() {
        return current() == null ? nextForcedReadyPlayers : current().forcedReadyPlayers;
    }
    private static List<ServerPlayer> getStartingPlayers(ServerLevel serverWorld) {
        ParticipationComponent participation = ParticipationComponent.KEY.get(serverWorld);
        Set<UUID> forcedReadyPlayers = forcedReadyPlayers();
        if (forcedReadyPlayers != null && !forcedReadyPlayers.isEmpty()) {
            return forcedReadyPlayers.stream().map(serverWorld.getServer().getPlayerList()::getPlayer)
                    .filter(player -> player != null && player.level() == serverWorld)
                    .filter(player -> !PlayerParticipationFilter.isExcluded(player))
                    .filter(participation::isParticipating).toList();
        }
        return getReadyPlayerList(serverWorld);
    }
    private static List<ServerPlayer> getReadyPlayerList(ServerLevel serverWorld) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(serverWorld);
        ParticipationComponent participation = ParticipationComponent.KEY.get(serverWorld);
        return serverWorld.players().stream()
                .filter(p -> !PlayerParticipationFilter.isExcluded(p)).filter(participation::isParticipating)
                .filter(serverPlayerEntity -> areas.getReadyArea().contains(serverPlayerEntity.position())).toList();
    }
    public static ArrayList<Predicate<Entry<Player, String>>> CustomWinnersPredicates = new ArrayList<>();
    public static final Set<ChunkPos> chunksToClearEntities = new HashSet<>();
    public static long chunksToClearEntitiesDeadline = 0;
    public static void finalizeGame(ServerLevel world) {
        if (stopping || finalizing || EndEvaluation.evaluating() || !GameLifecycleManager.canFinish(world)) return;
        if (current() == null && SREGameWorldComponent.KEY.get(world).getGameStatus() == SREGameWorldComponent.GameStatus.INACTIVE) return;
        finalizing = true;
        // Keep role cleanup and match recording here: older addons inspect their call order.
        try (var scope = new GameLifecycleEvents.FinalizationScope()) {
            if (!GameLifecycleEvents.FINALIZE_ROUND.invoker().begin(world, scope)) return;
            if (!GameLifecycleManager.canFinish(world)) return;
            SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(world);
            if (gameComponent.getGameStatus() == SREGameWorldComponent.GameStatus.STARTING
                    || (current() != null && current().awaitingInitialization())) {
                rollbackInitialization(world, gameComponent);
                return;
            }
            if (gameComponent.getGameStatus() == SREGameWorldComponent.GameStatus.INACTIVE) {
                if (current() != null && current().preparing()) cancelPendingStart(current(), null);
                else releaseStart();
                return;
            }
            SREGameRoundEndComponent roundEnd = SREGameRoundEndComponent.KEY.get(world);
            var cleanup = new GameLifecycleManager.Cleanup();
            GameSession round = GameLifecycleManager.beginSettlement(world, gameComponent, cleanup);
            if (round == null) return;
            boolean roleCleanupStarted = false;
            boolean modeFinished = false;
            try {
                gameComponent.playerBannedBlockTime.clear();
                SRE.LOGGER.info("-".repeat(20));
                SRE.LOGGER.info("Game Stopped!");
                RoundCleanup.onWorld(world, RoundCleanup.Stage.BEFORE_SETTLEMENT);
                RefugeeComponent.KEY.get(world).reset();
                world.setWeatherParameters(6000, 0, false, false);
                OnGameEnd.EVENT.invoker().onGameEnd(world, gameComponent);
                GameMode runtime = round.modeSession.runtime();
                boolean pendingSelection = runtime.isRoleSelectionPending();
                round.settlement = new RoundSettlementService(roundEnd);
                runtime.recordWinStats(world, roundEnd, gameComponent);
                GameLifecycleEvents.AFTER_WIN_STATS.invoker().run(world);
                var playerResults = round.settlement.commit(pendingSelection,
                        round.participants == null ? gameComponent.getRoles().keySet() : round.participants);
                if (!pendingSelection) io.wifi.starrailexpress.api.RoleVisibilityService.get(world).publishFinalRoles();
                roleCleanupStarted = true;
                RoleMethodDispatcher.onEndGame(world);
                gameComponent.setPlayerCount(0);
                gameComponent.isSkillAvailable = false;
                world.setDayTime(Level.TICKS_PER_DAY / 2);
                world.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, world.getServer());
                world.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, world.getServer());
                runtime.finalizeGame(world, gameComponent);
                modeFinished = true;
                if (SRE.REPLAY_MANAGER.currentReplayData != null) {
                    SRE.REPLAY_MANAGER.currentReplayData.setPlayerResults(playerResults);
                }
                boolean publishReplay = !pendingSelection && runtime.revealFinalRoles();
                SRE.REPLAY_MANAGER.finalizeReplay(roundEnd.getWinStatus(), roundEnd, publishReplay);
                net.exmo.sre.record.MatchRecordService.recordFinishedMatch(world);
                isGameStarted = false;
                if (publishReplay && GameLifecycleEvents.ALLOW_REPLAY.invoker().allow(world)) runtime.showReplay(world, roundEnd, gameComponent);
                if (SREConfig.instance().logGameEvent) {
                    SRE.LOGGER.info("-".repeat(20));
                    SRE.LOGGER.info(ListRoleInRoundCommand.generateRoleInRoundText(world).getString().replaceAll("\n", "; "));
                    SRE.LOGGER.info("-".repeat(20));
                }
            } catch (RuntimeException | Error failure) {
                cleanup.record(failure);
            }
            GameLifecycleManager.beginCleanup(round);
            try {
                if (!roleCleanupStarted) cleanup.run(() -> RoleMethodDispatcher.onEndGame(world));
                if (!modeFinished) {
                    gameComponent.isSkillAvailable = false;
                    gameComponent.setPlayerCount(0);
                    cleanup.run(round.modeSession.runtime()::resetServerState);
                }
                cleanup.run(() -> resetWorldAfterGame(world, roundEnd, cleanup));
                try {
                    gameComponent.clearRoleMap(false);
                } catch (RuntimeException | Error failure) {
                    cleanup.record(failure);
                }
                cleanup.run(gameComponent::resetPerPlayerKills);
                SREGameWorldComponent.perPlayerDarknessTime.clear();
                cleanup.run(() -> gameComponent.setGameStatus(SREGameWorldComponent.GameStatus.INACTIVE));
                cleanup.run(() -> SRETrainWorldComponent.KEY.get(world).setTime(0));
                cleanup.run(roundEnd::sync);
                cleanup.run(() -> finishWorldCleanup(world));
            } finally {
                if (current() == round) releaseStart();
            }
            cleanup.rethrow();
            scope.markCompleted();
        } finally {
            finalizing = false;
        }
    }
    private static void resetWorldAfterGame(ServerLevel world, SREGameRoundEndComponent roundEnd,
            GameLifecycleManager.Cleanup cleanup) {
        SREWorldBlackoutComponent.KEY.get(world).reset();
        SRETrainWorldComponent trainComponent = SRETrainWorldComponent.KEY.get(world);
        trainComponent.setSpeed(0);
        trainComponent.setTimeOfDay(SRETrainWorldComponent.TimeOfDay.NOON);
        resetEntities(world);
        io.wifi.starrailexpress.network.ServerPacketPreconditions.clearAllRuntimeSessions();
        for (ServerPlayer player : List.copyOf(world.players())) {
            cleanup.run(() -> {
                if (!PlayerParticipationFilter.isExcluded(player)) resetPlayerAfterGame(player);
            });
        }
        HoanMeirinFistPunchHandler.PUNCH_RECORDS.clear();
        RadioItem.RADIO_GROUP.clear();
        SREGameTimeComponent.KEY.get(world).reset();
    }
    private static void finishWorldCleanup(ServerLevel world) {
        if (AutoShutdownWhenNotRunningCommand.autoShutdownWhenGameNotRunning) {
            world.getServer().getPlayerList().broadcastSystemMessage(Component.translatable("\n\n\n\n%s\n",
                            Component.translatable("sre.shutdown.waring", 30).withStyle(ChatFormatting.YELLOW)), false);
            SRENetworkMessageUtils.sendCODSubtitleToAll(
                    Component.translatable("sre.shutdown.waring", 30).withStyle(ChatFormatting.YELLOW),
                    Component.translatable("sre.shutdown.waring", 30).withStyle(ChatFormatting.YELLOW), 30 * 20,
                    java.awt.Color.GREEN.getRGB(), false, SubtitleS2CPayload.POS_CENTER);
            AutoShutdownWhenNotRunningCommand.autoShutdownWhenGameNotRunning = false;
            serverTaskQueue.add(new ServerTaskInfoClasses.SchedulerTask(30 * 20, () -> {
                world.getServer().halt(false);
            }));
        }
        SRE.LOGGER.info("=".repeat(20));
        RoundCleanup.onWorld(world, RoundCleanup.Stage.FINISH_WORLD);
        serverCacheKillState.clear();
    }
    public static void recordWinStats(ServerLevel world, SREGameRoundEndComponent roundEnd,
            SREGameWorldComponent gameComponent, boolean onlyOneWinner) {
        GameUtils.WinStatus winStatus = roundEnd.getWinStatus();
        if (winStatus == WinStatus.NONE) return;
        var session = current();
        if (session != null && (session.world != world || session.finishing() && session.settlement == null)) return;
        var settlement = session == null ? null : session.settlement;
        boolean immediate = settlement == null;
        if (immediate) settlement = new RoundSettlementService(roundEnd);
        if (!settlement.beginDecisions(roundEnd)) return;
        {
            UUID looseEndWinner = null;
            if (onlyOneWinner) { looseEndWinner = gameComponent.getLooseEndWinner(); }
            var orderedPlayers = new ArrayList<>(world.players());
            GameLifecycleEvents.SETTLEMENT_ORDER.invoker().sort(orderedPlayers);
            for (ServerPlayer player : orderedPlayers) {
                PlayerStats stats = PlayerStatsManager.get(player);
                SRERole playerRole = gameComponent.getRole(player);
                if (playerRole == null)
                    continue;
                if (playerRole.identifier().equals(TMMRoles.DISCOVERY_CIVILIAN.identifier())) { continue; }
                boolean isWinner = false;
                if (onlyOneWinner) {
                    isWinner = Objects.equals(looseEndWinner, player.getUUID());
                } else {
                    switch (winStatus) {
                        case CUSTOM:
                        case CUSTOM_COMPONENT:
                            if (roundEnd.CustomWinnerPlayers.contains(player.getUUID()) || roundEnd.didWin(player.getUUID())
                                    || (!roundEnd.explicitWinners && WinnerIds.matches(playerRole.identifier(), roundEnd.CustomWinnerID))) {
                                isWinner = true;
                            } else if (roundEnd.CustomWinnerExtraRoleIds != null
                                    && roundEnd.CustomWinnerExtraRoleIds.stream().anyMatch(
                                            id -> WinnerIds.matches(playerRole.identifier(), id))) { isWinner = true; }
                            else if (!roundEnd.explicitWinners && legacyCoWinner(player, roundEnd.CustomWinnerID)) {
                                isWinner = true;
                            }
                            break;
                        case GAMBLER:
                        case NIAN_SHOU:
                        case RECORDER:
                            isWinner = WinnerIds.matches(playerRole.identifier(), winStatus);
                            break;
                        case KILLERS:
                            if (playerRole.winWithKiller()) { isWinner = true; }
                            if (!isWinner && playerRole.identifier().equals(ModRoles.MERCENARY_ID)) {
                                var mercenary = MercenaryPlayerComponent.KEY.getNullable(player);
                                if (mercenary != null && mercenary.canFollowFactionWin(winStatus)) { isWinner = true; }
                            }
                            break;
                        case LOOSE_END:
                            if (playerRole.identifier().equals(TMMRoles.LOOSE_END.identifier())
                                    || Objects.equals(player.getUUID(), gameComponent.getLooseEndWinner())) { isWinner = true; }
                            break;
                        case LOVERS:
                            if (roundEnd.CustomWinnerPlayers != null && roundEnd.CustomWinnerPlayers.contains(player.getUUID())) {
                                isWinner = true;
                            }
                            break;
                        case TIME:
                        case PASSENGERS:
                            if (playerRole.winWithInnocent())
                                isWinner = true;
                            if (!isWinner && playerRole.identifier().equals(ModRoles.MERCENARY_ID)) {
                                var mercenary = MercenaryPlayerComponent.KEY.getNullable(player);
                                if (mercenary != null && mercenary.canFollowFactionWin(winStatus)) { isWinner = true; }
                            }
                            break;
                        default:
                            break;
                    }
                    if (playerRole instanceof CustomWinnerRole cwr) {
                        isWinner = cwr.didPlayerWin(player, isWinner, winStatus);
                    }
                }
                PlayerStats category = new PlayerStats(player.getUUID());
                if (gameComponent.isConverted(player.getUUID())) {
                    isWinner = winStatus == WinStatus.KILLERS;
                    category.incrementTotalNeutralWins();
                } else if (playerRole.isVigilanteTeam()) {
                    category.incrementTotalSheriffWins();
                } else if (playerRole.canUseKiller()) {
                    category.incrementTotalKillerWins();
                } else if (playerRole.isNeutrals()) {
                    category.incrementTotalNeutralWins();
                } else if (playerRole.isInnocent()) {
                    category.incrementTotalCivilianWins();
                }
                var entry = settlement.decide(player, playerRole, stats, category, isWinner);
                if (immediate && entry != null) {
                    entry.record(isWinner, winStatus);
                    ProgressionDataManager.onRoundSettled(player, playerRole, isWinner);
                }
            }
        }
    }
    private static void setBooleanGameRuleIfChanged(ServerLevel world, GameRules.Key<GameRules.BooleanValue> key, boolean target) {
        GameRules.BooleanValue rule = world.getGameRules().getRule(key);
        if (rule.get() != target) {
            rule.set(target, world.getServer());
        }
    }
    public static void resetPlayer(ServerPlayer player) {
        if (PlayerParticipationFilter.isExcluded(player)) return;
        SREItemUtils.clearItem(player, (item) -> true, -1);
        {
            player.getAbilities().mayfly = false;
            player.getAbilities().flying = false;
            player.getAbilities().setFlyingSpeed(0.05F);
            player.fallDistance = 0;
            player.onUpdateAbilities();
        }
        SRERoleDataPlayerComponent.KEY.get(player).clear();
        RoundCleanup.onPlayerReset(player);
        SREPlayerMoodComponent.KEY.get(player).clear();
        SREPlayerShopComponent.KEY.get(player).clear();
        io.wifi.starrailexpress.cca.DynamicShopComponent.KEY.get(player).clear();
        SREPlayerPoisonComponent.KEY.get(player).clear();
        SREPlayerPsychoComponent.KEY.get(player).clear();
        SREPlayerNoteComponent.KEY.get(player).clear();
        SREArmorPlayerComponent.KEY.get(player).clear();
        io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent.KEY.get(player).clear();
        ResetPlayerEvent.EVENT.invoker().resetPlayer(player);
        HeliumBuzzPlayerComponent.KEY.remove(player);
        if (!TrainVoicePlugin.isVoiceChatMissing()) { TrainVoicePlugin.resetPlayer(player.getUUID()); }
        player.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
        if (player.isSleeping())
            player.stopSleeping();
        player.removeVehicle();
        ExtraSlotComponent.KEY.get(player).clear();
        player.setInvulnerable(false);
        StaminaCommand.setStamina(player, -1);
        GameLifecycleEvents.PLAYER_RESET.invoker().run(player);
    }
    public static void resetPlayerAfterGame(ServerPlayer player) {
        if (PlayerParticipationFilter.isExcluded(player) || GameLifecycleEvents.RESET_IN_PLACE.invoker().test(player)) return;
        resetPlayer(player);
        ServerPlayNetworking.send(player, new AnnounceEndingPayload());
        player.removeVehicle();
        AreasWorldComponent.PosWithOrientation spawnPos = AreasWorldComponent.KEY.get(player.level()).getSpawnPos();
        if (spawnPos == null) {
            BlockPos worldSpawnPos = player.serverLevel().getSharedSpawnPos();
            float worldSpawnAngle = player.serverLevel().getSharedSpawnAngle();
            var spawnPosVec3 = new Vec3(worldSpawnPos.getX(), worldSpawnPos.getY(), worldSpawnPos.getZ());
            spawnPos = new AreasWorldComponent.PosWithOrientation(spawnPosVec3, worldSpawnAngle, 0);
        }
        player.setCamera(player);
        player.teleportTo(player.getServer().overworld(), spawnPos.pos.x, spawnPos.pos.y, spawnPos.pos.z,
                player.getYRot(), player.getXRot());
    }
    public static boolean differentTeam(SRERole role1, SRERole role2) {
        if (role1 == null || role2 == null)
            return false;
        if (role1.isVigilanteTeam() && role2.isVigilanteTeam())
            return false;
        if (role1.isCanUseKiller() && role2.isCanUseKiller())
            return false;
        if (role1.isNeutralForKiller() && role2.isCanUseKiller())
            return false;
        if (role1.isCanUseKiller() && role2.isNeutralForKiller())
            return false;
        if (role1.isNeutralForKiller() && role2.isNeutralForKiller())
            return false;
        if (role1.isInnocent() && role2.isInnocent())
            return false;
        return true;
    }
    public static boolean isPlayerEliminatedIgnoreShitSplit(Player player) {
        if (player != null && PlayerRuleEvents.COUNTS_AS_ALIVE.invoker().test(player)) return false;
        if (PlayerEliminationEvents.IS_RESTING.invoker().matches(player)) return true;
        if (PlayerEliminationEvents.IS_STASHED.invoker().matches(player)) return false;
        return player == null || !player.isAlive() || player.isCreative() || player.isSpectator();
    }
    /** Only income may bypass the spectator check. Do not expand win or action eligibility. */
    public static boolean canReceiveSwallowedIncome(ServerPlayer player) {
        return player.isAlive() && !player.isCreative() && SwallowEvents.isSwallowed(player)
                && !PlayerEliminationEvents.IS_RESTING.invoker().matches(player);
    }
    public static boolean isPlayerEliminated(Player player) {
        if (player != null && PlayerRuleEvents.COUNTS_AS_ALIVE.invoker().test(player)) return false;
        if (PlayerEliminationEvents.IS_RESTING.invoker().matches(player)) return true;
        if (PlayerEliminationEvents.IS_STASHED.invoker().matches(player)) return false;
        if (isPlayerSplitPersonalityAndSurvive(player) == SPAliveResult.ALIVE)
            return false;
        return player == null || !player.isAlive() || player.isCreative() || player.isSpectator();
    }
    public static void killPlayer(Player victim, boolean spawnBody, @Nullable Player killer) {
        killPlayer(victim, spawnBody, killer, GameConstants.DeathReasons.GENERIC);
    }
    public static void killPlayer(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason) {
        attackObservers.accept(killer, deathReason);
        var attempt = PlayerEliminationEvents.BEFORE_STANDARD_REQUEST.invoker().check(
                new PlayerEliminationEvents.Kill(victim, spawnBody, killer, deathReason, false));
        if (attempt != null) killPlayer(victim, spawnBody, killer, attempt.reason(), false);
    }
    public static void forceKillPlayer(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason) {
        killPlayer(victim, spawnBody, killer, deathReason, true);
    }
    public static void killPlayer(Player victim, boolean spawnBody, @Nullable Player _killer,
            ResourceLocation deathReason, boolean forceDeath) {
        if (victim == null)
            return;
        if (victim.level() == null)
            return;
        if (PlayerEliminationEvents.IS_RESTING.invoker().matches(victim)) {
            if (victim.getHealth() < victim.getMaxHealth()) victim.setHealth(victim.getMaxHealth());
            return;
        }
        if (PlayerEliminationEvents.IS_RESTING.invoker().matches(_killer)) return;
        var game = SREGameWorldComponent.KEY.get(victim.level());
        if (!forceDeath && !victim.level().isClientSide() && SREConfig.instance().enforceMatchGuards
                && game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE
                && !RoleCatalogBridgeSpi.isInActivePlayZone(victim)) return;
        var attempt = PlayerEliminationEvents.BEFORE_KILL.invoker().check(
                new PlayerEliminationEvents.Kill(victim, spawnBody, _killer, deathReason, forceDeath));
        if (attempt == null) return;
        deathReason = attempt.reason();
        var gameMode = game.getModeRuntime();
        if (gameMode == null)
            return;
        try {
            if (!forceDeath && deathReason != null && "fail_exam".equals(deathReason.getPath())
                    && ProductionBalance.payExamFee(victim, _killer, false)) return;
            gameMode.killPlayer(victim, spawnBody, _killer, deathReason, forceDeath);
        } catch (Exception e) {
            String victimName = victim.getScoreboardName();
            String victimRole = RoleUtils.getPlayerRole(victim) instanceof SRERole role
                    ? role.getName().getString()
                    : "null";
            String victimModifiers = RoleUtils.getPlayerModifier(victim).stream().map(f -> f.getName().getString())
                    .collect(Collectors.joining(","));
            String killerName = _killer != null ? _killer.getScoreboardName() : "null";
            String killerRole = _killer != null && RoleUtils.getPlayerRole(_killer) instanceof SRERole role
                    ? role.getName().getString()
                    : "null";
            String killerModifiers = _killer != null
                    ? RoleUtils.getPlayerModifier(_killer).stream().map(f -> f.getName().getString())
                            .collect(Collectors.joining(","))
                    : "null";
            SRE.LOGGER.error(
                    "Error while killPlayer: [victim={}({})[{}], spawnBody={}, killer={}({})[{}], deathReason={}, forceDeath={}]",
                    victimName, victimRole, victimModifiers, spawnBody, killerName, killerRole, killerModifiers, deathReason,
                    forceDeath);
            throw e;
        }
    }
    public static boolean shouldDropOnDeath(@NotNull ItemStack stack) {
        return !stack.isEmpty() && (stack.is(TMMItems.REVOLVER) || stack.is(Items.SPYGLASS)
                || ShouldDropOnDeath.EVENT.invoker().shouldDrop(stack));
    }
    public static boolean isPlayerSpectator(Player p) {
        if (p != null && PlayerRuleEvents.COUNTS_AS_ALIVE.invoker().test(p)) return false;
        if (PlayerEliminationEvents.IS_RESTING.invoker().matches(p)) return true;
        if (p == null)
            return false;
        if (isPlayerSplitPersonalityAndSurvive(p) == SPAliveResult.ALIVE)
            return false;
        return p.isSpectator();
    }
    public static boolean isPlayerAliveAndSurvivalIgnoreShitSplit(Player player) {
        if (player != null && PlayerRuleEvents.COUNTS_AS_ALIVE.invoker().test(player)) return true;
        if (PlayerEliminationEvents.IS_RESTING.invoker().matches(player)) return false;
        if (PlayerEliminationEvents.IS_STASHED.invoker().matches(player)) return true;
        return player != null && !player.isSpectator() && !player.isCreative();
    }
    public static boolean isPlayerAliveAndSurvival(Player player, WorldModifierComponent worldModifierComponent) {
        if (PlayerEliminationEvents.IS_RESTING.invoker().matches(player)) return false;
        if (player == null)
            return false;
        if (isPlayerSplitPersonalityAndSurvive(player, worldModifierComponent) == SPAliveResult.ALIVE)
            return true;
        return isPlayerAliveAndSurvivalIgnoreShitSplit(player);
    }
    public static boolean isPlayerAliveAndSurvival(Player player) {
        if (player == null)
            return false;
        var worldModifierComponent = WorldModifierComponent.KEY.get(player.level());
        return isPlayerAliveAndSurvival(player, worldModifierComponent);
    }
    public static boolean isPlayerAliveAndSurvivalOrCreative(Player player) {
        return player != null && (isPlayerAliveAndSurvival(player)
                || (player.isCreative() && player.isAlive() && !isPlayerSpectator(player)));
    }
    public static boolean isPlayerCreative(Player player) { return player != null && player.isCreative(); }
    public static boolean isPlayerSpectatingOrCreative(Player player) {
        if (PlayerEliminationEvents.IS_RESTING.invoker().matches(player)) return true;
        if (player == null)
            return false;
        if (isPlayerSplitPersonalityAndSurvive(player) == SPAliveResult.ALIVE)
            return false;
        return isPlayerSpectatingOrCreativeIgnoreShitSplit(player);
    }
    public static enum SPAliveResult {
        ALIVE, DEAD, NOT
    }
    public static SPAliveResult isPlayerSplitPersonalityAndSurvive(Player player) {
        if (player == null)
            return SPAliveResult.DEAD;
        return io.wifi.starrailexpress.util.CollisionRuntimeCache.getSplitPersonalityAlive(player, null);
    }
    public static SPAliveResult isPlayerSplitPersonalityAndSurvive(Player player, WorldModifierComponent worldModifierComponent) {
        if (player == null)
            return SPAliveResult.DEAD;
        return io.wifi.starrailexpress.util.CollisionRuntimeCache.getSplitPersonalityAlive(player, worldModifierComponent);
    }
    public static boolean isPlayerSpectatingOrCreativeIgnoreShitSplit(Player player) {
        if (player != null && PlayerRuleEvents.COUNTS_AS_ALIVE.invoker().test(player)) return false;
        if (PlayerEliminationEvents.IS_RESTING.invoker().matches(player)) return true;
        return player != null && (player.isSpectator() || player.isCreative());
    }
    public record BlockEntityInfo(CompoundTag nbt, DataComponentMap components) {
    }
    public record BlockInfo(BlockPos pos, BlockState state, @Nullable BlockEntityInfo blockEntityInfo) {
    }
    public static void resetEntities(ServerLevel serverWorld) {
        for (PlayerBodyEntity body : serverWorld.getEntities(TMMEntities.PLAYER_BODY, playerBodyEntity -> true)) {
            body.discard();
        }
        for (ItemEntity item : serverWorld.getEntities(EntityType.ITEM, playerBodyEntity -> true)) { item.discard(); }
        for (FirecrackerEntity entity : serverWorld.getEntities(TMMEntities.FIRECRACKER, entity -> true))
            entity.discard();
        for (NoteEntity entity : serverWorld.getEntities(TMMEntities.NOTE, entity -> true))
            entity.discard();
        EntityClearUtils.clearAllEntities(serverWorld);
    }
    public static boolean isTmmDoorBlock(Block block) {
        return block == TMMBlocks.SMALL_GLASS_DOOR || block == TMMBlocks.SMALL_WOOD_DOOR
                || block == TMMBlocks.ANTHRACITE_STEEL_DOOR || block == TMMBlocks.KHAKI_STEEL_DOOR
                || block == TMMBlocks.MAROON_STEEL_DOOR || block == TMMBlocks.MUNTZ_STEEL_DOOR
                || block == TMMBlocks.NAVY_STEEL_DOOR || block == TMMBlocks.METAL_SHEET_DOOR || block == TMMBlocks.COCKPIT_DOOR;
    }
    public static int getReadyPlayerCount(Level world) {
        List<? extends Player> players = world.players();
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(world);
        ParticipationComponent participation = ParticipationComponent.KEY.get(world);
        var readyArea = areas.getReadyArea();
        int count = 0;
        for (int i = 0, n = players.size(); i < n; i++) {
            Player p = players.get(i);
            if (p instanceof ServerPlayer sp && PlayerParticipationFilter.isExcluded(sp)) {
                continue;
            }
            if (participation.isParticipating(p) && readyArea.contains(p.position())) {
                count++;
            }
        }
        return count;
    }
    public static int getParticipatingPlayerCount(Level world) {
        return ParticipationComponent.KEY.get(world).getParticipatingOnlineCount();
    }
    public static int getOptedOutPlayerCount(Level world) {
        return ParticipationComponent.KEY.get(world).getOptedOutOnlineCount();
    }
    public enum WinStatus {
        NOT_MODIFY, NONE, KILLERS, PASSENGERS, TIME, LOOSE_END, GAMBLER, RECORDER, NO_PLAYER, NIAN_SHOU, LOVERS,
        CUSTOM_COMPONENT, CUSTOM;
        public boolean isKillerWin() { return this.equals(WinStatus.KILLERS); }
        public boolean isInnocentWin() { return this.equals(WinStatus.TIME) || this.equals(WinStatus.PASSENGERS); }
    }
    public static long getAlivePlayerCount(Level level) {
        List<? extends Player> players = level.players();
        long count = 0L;
        for (int i = 0, n = players.size(); i < n; i++) {
            if (isPlayerAliveAndSurvivalIgnoreShitSplit(players.get(i))) {
                count++;
            }
        }
        return count;
    }
    private static void clearRevivalPenalties(ServerPlayer player) {
        DeathPenaltyComponent.KEY.remove(player);
        DefibrillatorComponent.KEY.remove(player);
        player.removeEffect(ModEffects.MOVE_BANED);
        player.removeEffect(ModEffects.USED_BANED);
        if (player.getCamera() != player) {
            player.setCamera(player);
        }
    }
    public static void revivePlayerToItsRoom(ServerPlayer player) {
        PlayerEliminationEvents.BEFORE_REVIVE.invoker().revive(player);
        clearRevivalPenalties(player);
        GameUtils.teleportBackToRoom(player);
        player.setGameMode(GameType.ADVENTURE);
        {
            var gravityAttr = player.getAttribute(Attributes.GRAVITY);
            if (gravityAttr != null) {
                var areas = AreasWorldComponent.KEY.get(player.level());
                AttributeModifier gravityModifier = new AttributeModifier(SRE.id("map"),
                        areas.areasSettings.gravityModifier, AttributeModifier.Operation.ADD_VALUE);
                gravityAttr.addOrReplacePermanentModifier(gravityModifier);
            }
        }
        TrainVoicePlugin.resetPlayer(player.getUUID());
        SRE.REPLAY_MANAGER.recordPlayerRevival(player.getUUID(), null);
        PlayerEliminationEvents.AFTER_REVIVE.invoker().revive(player);
    }
    public static void revivePlayer(ServerPlayer player, double x, double y, double z) {
        PlayerEliminationEvents.BEFORE_REVIVE.invoker().revive(player);
        finishRevival(player, x, y, z);
    }

    public static boolean revivePlayerWithRole(ServerPlayer player, ServerLevel match, SRERole role,
                                               double x, double y, double z) {
        if (!RoleChanges.changeRoleForRevival(player, role, match)) return false;
        finishRevival(player, x, y, z);
        return true;
    }

    private static void finishRevival(ServerPlayer player, double x, double y, double z) {
        clearRevivalPenalties(player);
        {
            var gravityAttr = player.getAttribute(Attributes.GRAVITY);
            if (gravityAttr != null) {
                var areas = AreasWorldComponent.KEY.get(player.level());
                AttributeModifier gravityModifier = new AttributeModifier(SRE.id("map"),
                        areas.areasSettings.gravityModifier, AttributeModifier.Operation.ADD_VALUE);
                gravityAttr.addOrReplacePermanentModifier(gravityModifier);
            }
        }
        player.teleportTo(x, y, z);
        player.setGameMode(GameType.ADVENTURE);
        TrainVoicePlugin.resetPlayer(player.getUUID());
        SRE.REPLAY_MANAGER.recordPlayerRevival(player.getUUID(), null);
        PlayerEliminationEvents.AFTER_REVIVE.invoker().revive(player);
    }
    public static boolean isGameRunning(Player player) {
        if (player == null)
            return false;
        return SREGameWorldComponent.KEY.get(player.level()).isGameRunning(player);
    }
    public static boolean isGameRunning(Level level) {
        if (level == null)
            return false;
        return SREGameWorldComponent.KEY.get(level).isRunning();
    }
    public static boolean haveUsedoutDerringer(Player player) {
        for (List<ItemStack> list : player.getInventory().compartments) {
            for (int i = 0; i < list.size(); i++) {
                ItemStack stack = list.get(i);
                if (stack.is(TMMItems.DERRINGER)) { return stack.getOrDefault(SREDataComponentTypes.USED, false); }
            }
        }
        return false;
    }
    public static boolean refillDerringer(Player player, boolean haveBullet) {
        for (List<ItemStack> list : player.getInventory().compartments) {
            for (int i = 0; i < list.size(); i++) {
                ItemStack stack = list.get(i);
                if (stack.is(TMMItems.DERRINGER)) {
                    stack.set(SREDataComponentTypes.USED, !haveBullet);
                    return true;
                }
            }
        }
        return false;
    }
    public static record PlayerKillResultInfo(long time, boolean dead, UUID killer, UUID victim, ResourceLocation deathReason) {
    }
    public static class PlayerKillInfo {
        public PlayerKillInfo() {
        }
        public PlayerKillResultInfo getLastDeathInfo() {
            if (deaths.isEmpty())
                return null;
            return deaths.getLast();
        }
        public ArrayList<PlayerKillResultInfo> deaths = new ArrayList<>();
        public ArrayList<PlayerKillResultInfo> kills = new ArrayList<>();
        public void recordDeath(PlayerKillResultInfo info) { this.deaths.addLast(info); }
        public void recordKill(PlayerKillResultInfo info) { this.kills.addLast(info); }
        public PlayerKillResultInfo getLastKillInfo() {
            if (kills.isEmpty())
                return null;
            return kills.getLast();
        }
    }

    private static java.util.function.BiConsumer<Player, ResourceLocation> attackObservers = (killer, reason) -> {};
    public static void registerAttackObserver(java.util.function.BiConsumer<Player, ResourceLocation> observer) {
        attackObservers = attackObservers.andThen(observer);
    }
}
