// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;
import io.wifi.StarRailExpressID;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.*;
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
import net.exmo.sre.nametag.NameTagInventoryComponent;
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
import org.agmas.noellesroles.packet.NameTagSyncPayload;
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
public class GameUtils {
    public static HashMap<BlockPos, Integer> taskBlocks = new HashMap<>();
    public static ArrayList<BlockPos> resetPoints = new ArrayList<>();
    public static ArrayList<ServerTaskInfoClasses.ServerTaskInfo> serverTaskQueue = new ArrayList<>();
    public static ArrayList<ServerTaskInfoClasses.ServerTaskInfo> serverAsynTaskLists = new ArrayList<>();
    public static HashMap<UUID, PlayerKillInfo> serverCacheKillState = new HashMap<>();
    private static Set<UUID> forcedReadyPlayers;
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
        if (killerInfo != null)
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
        if (SRE.isLobby || isStartingGame)
            return;
        if (SREGameWorldComponent.KEY.get(world).isRunning()) { return; }
        isStartingGame = true;
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(world);
        if (areas.mapName == null) {
            MapManager.loadRandomMap(world);
        } else { MapManager.loadMap(world, areas.mapName); }
        MapResetManager.loadArea(world);
        if (areas.areasSettings.noReset) {
            resetEntities(world);
            SRE.LOGGER.info("NO RESET MAP!");
            trueStartGame(world, gameMode, time);
            return;
        }
        if (areas.areasSettings.mustCopy || resetPoints.isEmpty() || SREConfig.instance().enableAutoTrainReset) {
            var task = new ServerTaskInfoClasses.FullTrainResetTask(areas, world, gameMode, time);
            serverTaskQueue.add(task);
        } else {
            var task = new ServerTaskInfoClasses.OnlySomeBlockResetTask(resetPoints, world, gameMode, time, areas);
            serverTaskQueue.add(task);
        }
    }
    public static PlayerBodyEntity findPlayerBodyEntity(ServerPlayer player) {
        UUID targetId = player.getUUID();
        List<? extends PlayerBodyEntity> matched = player.serverLevel().getEntities(
                TMMEntities.PLAYER_BODY, body -> Objects.equals(body.getPlayerUuid(), targetId));
        return matched.isEmpty() ? null : matched.getFirst();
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
            if (EntityClearUtils.shouldClearOnReset(entity)) {
                world.getServer().execute(() -> {
                    if (!entity.isRemoved())
                        entity.discard();
                });
            }
        });
        ServerTickEvents.START_SERVER_TICK.register(server -> {
            if (!serverTaskQueue.isEmpty()) {
                int i = 0;
                {
                    var task = serverTaskQueue.get(i);
                    if (!task.finished && task.onTick(server)) {
                        task.finished = true;
                        if (!task.cancelled)
                            task.onFinished();
                    }
                }
                serverTaskQueue.removeIf((t) -> t.finished || t.cancelled);
            }
            if (!serverAsynTaskLists.isEmpty()) {
                int size = serverAsynTaskLists.size();
                for (int i = 0; i < size; i++) {
                    var task = serverAsynTaskLists.get(i);
                    if (!task.finished && task.onTick(server)) {
                        task.finished = true;
                        if (!task.cancelled)
                            task.onFinished();
                    }
                }
                serverAsynTaskLists.removeIf((t) -> t.finished || t.cancelled);
            }
        });
    }
    public static void trueStartGame(ServerLevel world, GameMode gameMode, int time) {
        if (SRE.isLobby)
            return;
        SRE.LOGGER.info("=".repeat(20));
        SRE.LOGGER.info("Game Started!");
        executeFunction(world.getServer().createCommandSourceStack(), "harpymodloader:early_start_game");
        executeFunction(world.getServer().createCommandSourceStack(),
                "harpymodloader:early_start_game_" + MapManager.last_start_map);
        List<ServerPlayer> players = world.getServer().getPlayerList().getPlayers();
        for (ServerPlayer player : players) { ServerPlayNetworking.send(player, new CloseUiPayload()); }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(world);
        int playerCount = getStartingPlayers(world).size();
        game.gameMode = (gameMode);
        SREGameTimeComponent.KEY.get(world).setResetTime(time);
        RefugeeComponent.KEY.get(world).reset();
        if (playerCount >= gameMode.minPlayerCount) {
            game.setGameStatus(SREGameWorldComponent.GameStatus.STARTING);
        } else {
            clearForcedReadyPlayers();
            for (ServerPlayer player : players) {
                player.displayClientMessage(
                        Component.translatable("game.start_error.not_enough_players", gameMode.minPlayerCount), true);
            }
            isStartingGame = false;
        }
    }
    public static void stopGame(ServerLevel world) {
        world.players().forEach(serverPlayer -> {
            serverPlayer.addEffect(new MobEffectInstance(ModEffects.INVINCIBLE, 80, 0, false, false, false));
            serverPlayer.addEffect(new MobEffectInstance(ModEffects.USED_BANED, 80, 0, false, false, false));
        });
        SREGameWorldComponent component = SREGameWorldComponent.KEY.get(world);
        SREWorldBlackoutComponent.KEY.get(world).reset();
        org.agmas.noellesroles.game.roles.innocence.singer.SingerPlayerComponent.stopAllMusic(world.getServer());
        component.setGameStatus(SREGameWorldComponent.GameStatus.STOPPING);
        component.gameMode.stopGame(world);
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
        OnGameInitialized.EVENT.invoker().onGameInitialized(serverWorld);
        isGameStarted = false;
        SRERole.resetStatic();
        var packet = ListRolesCommand.getRoleAndModifierEnableInfoPacket(false);
        for (var p : serverWorld.players()) { ServerPlayNetworking.send(p, packet); }
        isStartingGame = false;
        HoanMeirinFistPunchHandler.PUNCH_RECORDS.clear();
        RadioItem.RADIO_GROUP.clear();
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverWorld);
        gameComponent.isSkillAvailable = true;
        RoleMethodDispatcher.onStartGame(serverWorld);
        ArrayList<ServerPlayer> readyPlayerList = new ArrayList<>(getStartingPlayers(serverWorld));
        gameComponent.setStartingPlayerCount(readyPlayerList.size());
        clearForcedReadyPlayers();
        List<ServerPlayer> players = new ArrayList<>(serverWorld.getServer().getPlayerList().getPlayers());
        io.wifi.starrailexpress.network.ServerPacketPreconditions.clearAllRuntimeSessions();
        for (ServerPlayer player : players) {
            if (!PlayerParticipationFilter.isExcluded(player)) {
                player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            }
        }
        for (ServerPlayer player : readyPlayerList) { player.setGameMode(net.minecraft.world.level.GameType.ADVENTURE); }
        serverCacheKillState.clear();
        GameInitializeEvent.EVENT.invoker().initializeGame(serverWorld, gameComponent, readyPlayerList);
        gameComponent.getGameMode().beforeInitializeGame(serverWorld, gameComponent, readyPlayerList);
        gameComponent.getGameMode().initializeGame(serverWorld, gameComponent, readyPlayerList);
        gameComponent.getGameMode().afterInitializeGame(serverWorld, gameComponent, readyPlayerList);
        gameComponent.setGameStatus(SREGameWorldComponent.GameStatus.ACTIVE);
        gameComponent.sync();
        gameComponent.getGameMode().recordPlayerStats(serverWorld, gameComponent, readyPlayerList);
        gameComponent.getGameMode().gameStarted(serverWorld, gameComponent, readyPlayerList);
        distributeMapInitialItems(serverWorld, readyPlayerList);
        gameComponent.playerBannedBlockTime.clear();
        OnGameStarted.EVENT.invoker().onGameStarted(serverWorld);
        OnTrainAreaHaveReseted.EVENT.invoker().onWorldHaveInited(serverWorld);
        isGameStarted = true;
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
    public static void addItemCooldowns(ServerLevel world, int time) {
        if (cooldownItems.isEmpty()) {
            BuiltInRegistries.ITEM.forEach(item -> {
                if (!(item instanceof LetterItem)) {
                    String namespace = BuiltInRegistries.ITEM.getKey(item).getNamespace();
                    if (namespace.equals(StarRailExpressID.MOD_ID) || namespace.equals(StarRailExpressID.STUPIDEXPRESS)
                            || namespace.equals(StarRailExpressID.NOELLESROLES_ROLE)) { cooldownItems.add(item); }
                }
            });
        }
        for (ServerPlayer player : world.players()) {
            var cooldowns = player.getCooldowns();
            var items = new ArrayList<>(MCItemsUtils.getItemsByTag(player.serverLevel(), TMMItemTags.GUNS));
            items.forEach((item) -> {
                cooldowns.addCooldown(item, (Integer) time);
            });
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
        Map<UUID, String> nameTagMap = new HashMap<>();
        java.util.Set<ServerPlayer> alreadyReset = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (ServerPlayer player : serverWorld.players()) {
            if (PlayerParticipationFilter.isExcluded(player)) continue;
            NameTagInventoryComponent nameTagInventoryComponent = NameTagInventoryComponent.KEY.get(player);
            if (!nameTagInventoryComponent.CurrentNameTag.isEmpty()) {
                nameTagMap.put(player.getUUID(), nameTagInventoryComponent.CurrentNameTag);
            }
            player.removeVehicle();
            resetPlayer(player);
            alreadyReset.add(player);
        }
        if (SREConfig.instance().isItemSkinEnabled) {
            NameTagSyncPayload payload = new NameTagSyncPayload(nameTagMap);
            for (ServerPlayer player : players) { ServerPlayNetworking.send(player, payload); }
        }
        java.util.Set<ServerPlayer> activeSet = new java.util.HashSet<>(players);
        for (ServerPlayer player : serverWorld.getServer().getPlayerList().getPlayers()) {
            if (activeSet.contains(player) || PlayerParticipationFilter.isExcluded(player))
                continue;
            player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            AreasWorldComponent.PosWithOrientation spectatorSpawnPos = areas.getSpectatorSpawnPos();
            player.teleportTo(serverWorld, spectatorSpawnPos.pos.x(), spectatorSpawnPos.pos.y(),
                    spectatorSpawnPos.pos.z(), spectatorSpawnPos.yaw, spectatorSpawnPos.pitch);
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
        if (playerIds == null || playerIds.isEmpty()) {
            forcedReadyPlayers = null;
            return;
        }
        forcedReadyPlayers = new LinkedHashSet<>(playerIds);
    }
    public static void clearForcedReadyPlayers() { forcedReadyPlayers = null; }
    private static List<ServerPlayer> getStartingPlayers(ServerLevel serverWorld) {
        ParticipationComponent participation = ParticipationComponent.KEY.get(serverWorld);
        if (forcedReadyPlayers != null && !forcedReadyPlayers.isEmpty()) {
            List<ServerPlayer> selected = forcedReadyPlayers.stream().map(serverWorld.getServer().getPlayerList()::getPlayer)
                    .filter(Objects::nonNull).filter(p -> !PlayerParticipationFilter.isExcluded(p))
                    .filter(participation::isParticipating).toList();
            if (!selected.isEmpty()) return selected;
        }
        return getReadyPlayerList(serverWorld);
    }
    private static List<ServerPlayer> getReadyPlayerList(ServerLevel serverWorld) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(serverWorld);
        ParticipationComponent participation = ParticipationComponent.KEY.get(serverWorld);
        return serverWorld.getServer().getPlayerList().getPlayers().stream()
                .filter(p -> !PlayerParticipationFilter.isExcluded(p)).filter(participation::isParticipating)
                .filter(serverPlayerEntity -> areas.getReadyArea().contains(serverPlayerEntity.position())).toList();
    }
    public static ArrayList<Predicate<Entry<Player, String>>> CustomWinnersPredicates = new ArrayList<>();
    public static final Set<ChunkPos> chunksToClearEntities = new HashSet<>();
    public static long chunksToClearEntitiesDeadline = 0;
    public static void finalizeGame(ServerLevel world) {
        SREGameWorldComponent.getInstance(world).playerBannedBlockTime.clear();
        SRE.LOGGER.info("-".repeat(20));
        SRE.LOGGER.info("Game Stopped!");
        org.agmas.noellesroles.game.roles.innocence.singer.SingerPlayerComponent.stopAllMusic(world.getServer());
        RefugeeComponent.KEY.get(world).reset();
        world.setWeatherParameters(6000, 0, false, false);
        serverTaskQueue.clear();
        serverAsynTaskLists.clear();
        isStartingGame = false;
        SREGameRoundEndComponent roundEnd = SREGameRoundEndComponent.KEY.get(world);
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(world);
        OnGameEnd.EVENT.invoker().onGameEnd(world, gameComponent);
        RoleMethodDispatcher.onEndGame(world);
        gameComponent.setPlayerCount(0);
        gameComponent.isSkillAvailable = false;
        world.setDayTime(Level.TICKS_PER_DAY / 2);
        world.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, world.getServer());
        world.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, world.getServer());
        gameComponent.getGameMode().finalizeGame(world, gameComponent);
        SRE.REPLAY_MANAGER.finalizeReplay(roundEnd.getWinStatus(), roundEnd);
        net.exmo.sre.record.MatchRecordService.recordFinishedMatch(world);
        isGameStarted = false;
        gameComponent.getGameMode().recordWinStats(world, roundEnd, gameComponent);
        gameComponent.getGameMode().showReplay(world, roundEnd, gameComponent);
        if (SREConfig.instance().logGameEvent) {
            SRE.LOGGER.info("-".repeat(20));
            SRE.LOGGER.info(ListRoleInRoundCommand.generateRoleInRoundText(world).getString().replaceAll("\n", "; "));
            SRE.LOGGER.info("-".repeat(20));
        }
        SREWorldBlackoutComponent.KEY.get(world).reset();
        SRETrainWorldComponent trainComponent = SRETrainWorldComponent.KEY.get(world);
        trainComponent.setSpeed(0);
        trainComponent.setTimeOfDay(SRETrainWorldComponent.TimeOfDay.NOON);
        resetEntities(world);
        io.wifi.starrailexpress.network.ServerPacketPreconditions.clearAllRuntimeSessions();
        for (ServerPlayer player : world.getServer().getPlayerList().getPlayers()) {
            if (!PlayerParticipationFilter.isExcluded(player)) { resetPlayerAfterGame(player); }
        }
        HoanMeirinFistPunchHandler.PUNCH_RECORDS.clear();
        RadioItem.RADIO_GROUP.clear();
        roundEnd.CustomWinnerPlayers.clear();
        SREGameTimeComponent.KEY.get(world).reset();
        gameComponent.clearRoleMap(false);
        gameComponent.resetPerPlayerKills();
        SREGameWorldComponent.perPlayerDarknessTime.clear();
        gameComponent.setGameStatus(SREGameWorldComponent.GameStatus.INACTIVE);
        trainComponent.setTime(0);
        gameComponent.roleWorldComponent.sync();
        roundEnd.sync();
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
        WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(world);
        worldModifierComponent.modifiers.clear();
        worldModifierComponent.sync();
        serverCacheKillState.clear();
    }
    public static void recordWinStats(ServerLevel world, SREGameRoundEndComponent roundEnd,
            SREGameWorldComponent gameComponent, boolean onlyOneWinner) {
        GameUtils.WinStatus winStatus = roundEnd.getWinStatus();
        boolean isLoversWin = winStatus == WinStatus.LOVERS;
        {
            UUID looseEndWinner = null;
            if (onlyOneWinner) { looseEndWinner = gameComponent.getLooseEndWinner(); }
            for (ServerPlayer player : world.players()) {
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
                            String roleIdentifier = playerRole.identifier().getPath();
                            if (roundEnd.CustomWinnerID != null && roundEnd.CustomWinnerID.equals(roleIdentifier)) {
                                isWinner = true;
                            } else if (roundEnd.CustomWinnerExtraRoleIds != null
                                    && roundEnd.CustomWinnerExtraRoleIds.contains(roleIdentifier)) { isWinner = true; }
                            else if (CustomWinnersPredicates.stream().anyMatch((pred) -> {
                                return pred.test(Map.entry(player, roundEnd.CustomWinnerID));
                            })) { isWinner = true; }
                            break;
                        case GAMBLER:
                            if (playerRole.identifier().getPath().equals("gambler")) { isWinner = true; }
                            break;
                        case KILLERS:
                            if (playerRole.winWithKiller()) { isWinner = true; }
                            if (!isWinner && playerRole.identifier().equals(ModRoles.MERCENARY_ID)) {
                                var mercenary = MercenaryPlayerComponent.KEY.maybeGet(player).orElse(null);
                                if (mercenary != null && mercenary.canFollowFactionWin(winStatus)) { isWinner = true; }
                            }
                            break;
                        case LOOSE_END:
                            if (playerRole.identifier().equals(TMMRoles.LOOSE_END.identifier())
                                    || Objects.equals(player.getUUID(), gameComponent.getLooseEndWinner())) { isWinner = true; }
                            break;
                        case NIAN_SHOU:
                            if (playerRole.identifier().getPath().equals("nianshou")) { isWinner = true; }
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
                                var mercenary = MercenaryPlayerComponent.KEY.maybeGet(player).orElse(null);
                                if (mercenary != null && mercenary.canFollowFactionWin(winStatus)) { isWinner = true; }
                            }
                            break;
                        case RECORDER:
                            if (playerRole.identifier().getPath().equals("recorder")) { isWinner = true; }
                            break;
                        default:
                            break;
                    }
                    if (isLoversWin && roundEnd.CustomWinnerPlayers != null
                            && roundEnd.CustomWinnerPlayers.contains(player.getUUID())) { isWinner = true; }
                    if (playerRole instanceof CustomWinnerRole cwr) {
                        isWinner = cwr.didPlayerWin(player, isWinner, winStatus);
                    }
                }
                if (isWinner) {
                    roundEnd.setPlayerWin(player.getUUID(), isWinner);
                    roundEnd.CustomWinnerPlayers.add(player.getUUID());
                    stats.incrementTotalWins();
                    if (playerRole != null) {
                        stats.getOrCreateRoleStats(playerRole.identifier()).incrementWinsAsRole();
                        if (playerRole.isVigilanteTeam()) {
                            stats.incrementTotalSheriffWins();
                        } else if (playerRole.canUseKiller()) {
                            stats.incrementTotalKillerWins();
                        } else if (playerRole.isNeutrals()) {
                            stats.incrementTotalNeutralWins();
                        } else if (playerRole.isInnocent() && !playerRole.isVigilanteTeam()) {
                            stats.incrementTotalCivilianWins();
                        }
                    }
                    if (isLoversWin && roundEnd.CustomWinnerPlayers != null
                            && roundEnd.CustomWinnerPlayers.contains(player.getUUID())) { stats.incrementTotalLoversWins(); }
                } else {
                    stats.incrementTotalLosses();
                    if (playerRole != null) { stats.getOrCreateRoleStats(playerRole.identifier()).incrementLossesAsRole(); }
                }
                ProgressionDataManager.onRoundSettled(player, playerRole, isWinner);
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
        SREItemUtils.clearItem(player, (item) -> true, -1);
        {
            player.getAbilities().mayfly = false;
            player.getAbilities().flying = false;
            player.getAbilities().setFlyingSpeed(0.05F);
            player.fallDistance = 0;
            player.onUpdateAbilities();
        }
        SRERoleDataPlayerComponent.KEY.get(player).clear();
        org.agmas.noellesroles.game.roles.innocence.singer.SingerPlayerComponent.stopAllMusicForPlayer(player);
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
    }
    public static void resetPlayerAfterGame(ServerPlayer player) {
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
        return player == null || !player.isAlive() || player.isCreative() || player.isSpectator();
    }
    public static boolean isPlayerEliminated(Player player) {
        if (isPlayerSplitPersonalityAndSurvive(player) == SPAliveResult.ALIVE)
            return false;
        return player == null || !player.isAlive() || player.isCreative() || player.isSpectator();
    }
    public static void killPlayer(Player victim, boolean spawnBody, @Nullable Player killer) {
        killPlayer(victim, spawnBody, killer, GameConstants.DeathReasons.GENERIC);
    }
    public static void killPlayer(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason) {
        killPlayer(victim, spawnBody, killer, deathReason, false);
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
        var gameMode = SREGameWorldComponent.KEY.get(victim.level()).getGameMode();
        if (gameMode == null)
            return;
        try {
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
        if (p == null)
            return false;
        if (isPlayerSplitPersonalityAndSurvive(p) == SPAliveResult.ALIVE)
            return false;
        return p.isSpectator();
    }
    public static boolean isPlayerAliveAndSurvivalIgnoreShitSplit(Player player) {
        return player != null && !player.isSpectator() && !player.isCreative();
    }
    public static boolean isPlayerAliveAndSurvival(Player player, WorldModifierComponent worldModifierComponent) {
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
    }
    public static void revivePlayer(ServerPlayer player, double x, double y, double z) {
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
    }
    public static boolean isGameRunning(Player player) {
        if (player == null)
            return false;
        return isGameRunning(player.level());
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
}
