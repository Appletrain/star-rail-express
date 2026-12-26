package io.wifi.starrailexpress.game;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.PlayerParticipationFilter;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.api.replay.GameReplayData;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.contract.combat.PlayerEliminationEvents;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnRoleSkillUse;
import io.wifi.starrailexpress.game.ServerTaskInfoClasses.SchedulerTask;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.game.modes.SRERolePickGameMode;
import io.wifi.starrailexpress.game.modes.SRERoleRotationGameMode;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.network.ServerPacketPreconditions;
import io.wifi.starrailexpress.stats.PlayerStatsManager;
import io.wifi.starrailexpress.util.Scheduler;
import net.exmo.sre.record.MatchRecord;
import net.exmo.sre.record.MatchRecordService;
import net.exmo.sre.record.MatchRecordStore;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.impl.networking.RegistrationPayload;
import net.fabricmc.fabric.impl.networking.server.ServerNetworkingImpl;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.game.roles.innocence.recaller.RecallerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.singer.SingerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.voodoo.VoodooDeathHandler;
import org.agmas.noellesroles.game.roles.innocence.voodoo.VoodooPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.mercenary.MercenaryPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.monokuma.MonokumaPlayerComponent;
import org.agmas.noellesroles.init.ModPacketsReciever;
import org.agmas.noellesroles.init.RoleInitialItems;
import org.agmas.noellesroles.packet.SingerMusicS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.BounsRoles;
import org.agmas.noellesroles.utils.RoleUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public class LifecycleGameTest implements FabricGameTest, ModInitializer {
    @GameTest(template = EMPTY_STRUCTURE)
    public void catalogIsReadOnly(GameTestHelper helper) {
        var original = TMMRoles.CIVILIAN;
        var id = original.identifier();
        helper.assertTrue(original.isInCatalog(), "Missing builtin " + id);
        try {
            TMMRoles.ROLES.put(id, new NormalRole(id, 0, true, false, SRERole.MoodType.NONE, -1, false));
            helper.fail("Direct registry write succeeded");
        } catch (UnsupportedOperationException expected) {
            helper.assertTrue(TMMRoles.getRole(id) == original, "Rejected write changed role identity");
        }
        helper.succeed();
    }

    static final class TestPlayer extends ServerPlayer implements AutoCloseable {
        final EmbeddedChannel channel;

        TestPlayer(ServerLevel world, String name) {
            this(world, CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false), null);
        }

        TestPlayer(ServerLevel world, CommonListenerCookie cookie) {
            this(world, cookie, null);
        }

        TestPlayer(ServerLevel world, String name, java.util.function.Consumer<EmbeddedChannel> beforeJoin) {
            this(world, CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false), beforeJoin);
        }

        TestPlayer(ServerLevel world, CommonListenerCookie cookie, java.util.function.Consumer<EmbeddedChannel> beforeJoin) {
            super(world.getServer(), world, cookie.gameProfile(), cookie.clientInformation());
            var connection = new Connection(PacketFlow.SERVERBOUND);
            channel = new EmbeddedChannel(connection);
            if (beforeJoin != null) beforeJoin.accept(channel);
            world.getServer().getPlayerList().placeNewPlayer(connection, this, cookie);
        }

        long musicStops() {
            channel.runPendingTasks();
            channel.flushOutbound();
            return channel.outboundMessages().stream().filter(packet -> packet instanceof ClientboundCustomPayloadPacket custom
                    && custom.payload() instanceof SingerMusicS2CPacket music
                    && music.action() == SingerMusicS2CPacket.ACTION_STOP_ALL).count();
        }

        @Override public void close() {
            var players = serverLevel().getServer().getPlayerList();
            if (players.getPlayer(getUUID()) == this) players.remove(this);
            channel.finishAndReleaseAll();
        }
    }

    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> server.setMotd("SRE Lifecycle GameTest"));
        ServerPlayConnectionEvents.INIT.register((handler, server) -> {
            if (!(handler.player instanceof TestPlayer)) return;
            var channels = List.of("world_sync", "entity_sync", "scoreboard_sync", "team_sync").stream()
                    .map(path -> ResourceLocation.fromNamespaceAndPath("cardinal-components", path)).toList();
            ServerNetworkingImpl.getAddon(handler).handle(new RegistrationPayload(RegistrationPayload.REGISTER, channels));
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void failedStartsReleaseRoster(GameTestHelper helper) throws IOException {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var areas = AreasWorldComponent.KEY.get(world);
        var previousMap = areas.mapName;
        var mode = new SREMurderGameMode(SRE.id("probe"), 100, 1);
        helper.assertTrue(!SRE.isLobby, "Unexpected lobby");
        try {
            var directory = world.getServer().getWorldPath(LevelResource.ROOT).resolve("train_maps");
            Files.createDirectories(directory);
            Files.writeString(directory.resolve("bad_probe.json"), "{");
            for (String map : List.of("missing_probe", "bad_probe")) {
                areas.mapName = map;
                GameUtils.setForcedReadyPlayers(List.of(UUID.randomUUID()));
                GameUtils.startGame(world, mode, 100);
                helper.assertTrue(!GameUtils.isStartingGame && game.getGameStatus() == GameStatus.INACTIVE, map);
                helper.assertTrue(GameUtils.forcedReadyPlayers() == null && GameUtils.serverTaskQueue.isEmpty(), map);
            }
            GameUtils.trueStartGame(world, mode, 100);
            helper.assertTrue(!GameUtils.isStartingGame && game.getGameStatus() == GameStatus.INACTIVE, "Insufficient players");
        } finally {
            areas.mapName = previousMap;
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void cancelEachStartTask(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var areas = AreasWorldComponent.KEY.get(world);
        var mode = new SREMurderGameMode(SRE.id("cancel_probe"), 100, 0);
        for (int stage = 0; stage < 3; stage++) {
            GameUtils.setForcedReadyPlayers(List.of(UUID.randomUUID()));
            GameUtils.beginStart(world, mode, 100);
            var task = switch (stage) {
                case 0 -> new ServerTaskInfoClasses.FullTrainResetTask(areas, world, mode, 100);
                case 1 -> new ServerTaskInfoClasses.OnlySomeBlockResetTask(new ArrayList<>(), world, mode, 100, areas);
                default -> GameUtils.startConfirmationTask();
            };
            GameUtils.queueResetTask(null, task);
            task.cancelled = true;
            GameUtils.tickResetQueue(world.getServer());
            helper.assertTrue(GameUtils.forcedReadyPlayers() == null && !GameUtils.isStartingGame, "Stuck stage " + stage);
            GameUtils.trueStartGame(world, mode, 100);
            task.onFinished();
            helper.assertTrue(game.getGameStatus() == GameStatus.STARTING && GameUtils.serverTaskQueue.isEmpty(), "Stale continuation");
            GameUtils.stopGame(world);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void rollbackDuringInitialization(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var timer = SREGameTimeComponent.KEY.get(world);
        var previousMode = game.gameMode;
        int previousTime = timer.getResetTime();
        var failure = new IllegalStateException("Injected initialization failure");
        var player = new TestPlayer(world, "rollback");
        var mode = new SREMurderGameMode(SRE.id("failing_probe"), 100, 1) {
            @Override public void beforeInitializeGame(ServerLevel level, SREGameWorldComponent component,
                    List<ServerPlayer> players) {
                helper.assertTrue(players.equals(List.of(player)) && player.gameMode.getGameModeForPlayer() == GameType.ADVENTURE,
                        "Forced roster was not applied");
                throw failure;
            }
        };
        try (player) {
            player.setGameMode(GameType.SURVIVAL);
            GameUtils.setForcedReadyPlayers(List.of(player.getUUID()));
            GameUtils.beginStart(world, mode, 117);
            GameUtils.queueResetTask(null, GameUtils.startConfirmationTask());
            for (int tick = 0; tick < 6; tick++) GameUtils.tickResetQueue(world.getServer());
            helper.assertTrue(game.getGameStatus() == GameStatus.STARTING && timer.getResetTime() == 117, "Delayed start");
            try {
                GameUtils.initializeGame(world);
                helper.fail("Initialization unexpectedly succeeded");
            } catch (IllegalStateException actual) {
                helper.assertTrue(actual == failure && actual.getSuppressed().length == 0, "Wrong failure or cleanup error");
            }
            helper.assertTrue(!GameUtils.isStartingGame && game.getGameStatus() == GameStatus.INACTIVE, "Startup lock");
            helper.assertTrue(game.gameMode == previousMode && timer.getResetTime() == previousTime, "Mode and timer");
            helper.assertTrue(game.getRoles().isEmpty() && game.getFade() == 0 && !game.isSkillAvailable, "Partial state");
            helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL
                    && GameUtils.forcedReadyPlayers() == null && game.getStartingPlayerCount() == 0, "Player rollback");
            GameUtils.setForcedReadyPlayers(List.of(player.getUUID()));
            GameUtils.trueStartGame(world, mode, 118);
            helper.assertTrue(game.getGameStatus() == GameStatus.STARTING, "Retry blocked");
            GameUtils.stopGame(world);
            helper.assertTrue(game.getGameStatus() == GameStatus.INACTIVE && !GameUtils.isStartingGame, "Stop during fade");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void failedInitializationDropsOnlyItsOwnTasks(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previousMode = game.gameMode;
        var failure = new IllegalStateException("Failure after scheduling work");
        var calls = new ArrayList<String>();
        var mode = new SREMurderGameMode(SRE.id("task_retry"), 100, 1) {
            int attempts;
            @Override public void beforeInitializeGame(ServerLevel level, SREGameWorldComponent state,
                    List<ServerPlayer> players) {}
            @Override public void initializeGame(ServerLevel level, SREGameWorldComponent state,
                    List<ServerPlayer> players) {
                int attempt = ++attempts;
                GameUtils.serverTaskQueue.addFirst(new SchedulerTask(0, () -> calls.add("queue:" + attempt)));
                GameUtils.serverAsynTaskLists.add(new SchedulerTask(0, () -> calls.add("async:" + attempt)));
                if (attempt == 1) throw failure;
                state.addRole(players.getFirst(), TMMRoles.CIVILIAN, false);
            }
        };
        var manual = new SchedulerTask(0, () -> calls.add("manual"));
        var unrelated = new SchedulerTask(0, () -> calls.add("unrelated"));
        try (var player = new TestPlayer(world, "task_retry")) {
            var roster = List.of(player.getUUID());
            GameUtils.serverTaskQueue.add(manual);
            GameUtils.serverAsynTaskLists.add(unrelated);
            GameUtils.setForcedReadyPlayers(roster);
            GameUtils.trueStartGame(world, mode, 100);
            try {
                GameUtils.initializeGame(world);
                helper.fail("Missing initialization failure");
            } catch (IllegalStateException actual) {
                helper.assertTrue(actual == failure && actual.getSuppressed().length == 0, "Wrong rollback exception");
            }
            helper.assertTrue(game.getGameStatus() == GameStatus.INACTIVE && !GameUtils.isStartingGame, "Retry locked");
            GameUtils.setForcedReadyPlayers(roster);
            GameUtils.trueStartGame(world, mode, 100);
            GameUtils.initializeGame(world);
            helper.assertTrue(game.getGameStatus() == GameStatus.ACTIVE, "Retry did not start");
            for (int tick = 0; tick < 3; tick++) GameUtils.tickServerTasks(world.getServer());
            helper.assertTrue(calls.equals(List.of("queue:2", "unrelated", "async:2", "manual")), "Task leak or loss: " + calls);
            GameUtils.finalizeGame(world);
        } finally {
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            GameUtils.serverTaskQueue.remove(manual);
            GameUtils.serverAsynTaskLists.remove(unrelated);
            game.gameMode = previousMode;
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void callbacksCannotOutliveTheirRound(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previousMode = game.gameMode;
        var calls = new ArrayList<String>();
        var mode = new SREMurderGameMode(SRE.id("task_ownership"), 100, 1) {
            @Override public void beforeInitializeGame(ServerLevel level, SREGameWorldComponent state,
                    List<ServerPlayer> players) {}
            @Override public void initializeGame(ServerLevel level, SREGameWorldComponent state,
                    List<ServerPlayer> players) {
                state.addRole(players.getFirst(), TMMRoles.CIVILIAN, false);
            }
        };
        OnGameEnd.EVENT.register((level, state) -> {
            if (state.gameMode == mode) {
                GameUtils.serverAsynTaskLists.add(new SchedulerTask(0, () -> calls.add("lobby")));
                GameUtils.serverTaskQueue.add(new SchedulerTask(1, () -> calls.add("stale end")));
            }
        });
        try (var player = new TestPlayer(world, "task_owner")) {
            var roster = List.of(player.getUUID());
            var external = Scheduler.schedule(() -> calls.add("external"), 1);
            GameUtils.setForcedReadyPlayers(roster);
            GameUtils.trueStartGame(world, mode, 100);
            GameUtils.initializeGame(world);
            var delayed = Scheduler.schedule(() -> calls.add("stale scheduler"), 1);
            GameUtils.serverAsynTaskLists.add(new SchedulerTask(0, () -> GameUtils.finalizeGame(world)));
            GameUtils.serverAsynTaskLists.add(new SchedulerTask(0, () -> calls.add("stale async")));
            GameUtils.tickServerTasks(world.getServer());
            helper.assertTrue(calls.isEmpty() && game.getGameStatus() == GameStatus.INACTIVE, "Stale tick " + calls);
            GameUtils.tickServerTasks(world.getServer());
            helper.assertTrue(calls.equals(List.of("lobby")), "Lost lobby callback " + calls);
            GameUtils.setForcedReadyPlayers(roster);
            GameUtils.trueStartGame(world, mode, 100);
            GameUtils.initializeGame(world);
            var fresh = Scheduler.schedule(() -> calls.add("new"), 1);
            delayed.tick();
            external.tick();
            fresh.tick();
            GameUtils.tickServerTasks(world.getServer());
            helper.assertTrue(calls.equals(List.of("lobby", "external", "new")), "Wrong callback owner " + calls);
        } finally {
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            game.gameMode = previousMode;
            GameUtils.resetServerState();
            SRE.REPLAY_MANAGER.resetReplay();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void stoppingFromModeInitializationCannotReactivateTheRound(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previousMode = game.gameMode;
        var calls = new AtomicInteger();
        var mode = new SREMurderGameMode(SRE.id("stop_init"), 100, 1) {
            @Override public void beforeInitializeGame(ServerLevel level, SREGameWorldComponent state,
                    List<ServerPlayer> players) {
                GameUtils.serverAsynTaskLists.add(new SchedulerTask(0, calls::incrementAndGet));
                GameUtils.stopGame(level);
            }
            @Override public void initializeGame(ServerLevel level, SREGameWorldComponent state,
                    List<ServerPlayer> players) {
                helper.fail("Cancelled mode continued initialization");
            }
        };
        try (var player = new TestPlayer(world, "stop_init")) {
            player.setGameMode(GameType.SURVIVAL);
            GameUtils.setForcedReadyPlayers(List.of(player.getUUID()));
            GameUtils.trueStartGame(world, mode, 100);
            GameUtils.initializeGame(world);
            GameUtils.tickServerTasks(world.getServer());
            helper.assertTrue(game.getGameStatus() == GameStatus.INACTIVE && game.gameMode == previousMode
                    && !GameUtils.isStartingGame && !GameUtils.isGameStarted && calls.get() == 0
                    && player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "Incomplete in-callback rollback");
        } finally {
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            game.gameMode = previousMode;
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void onlyTheOwningWorldCanInitializeOnce(GameTestHelper helper) {
        var world = helper.getLevel();
        var other = world.getServer().getLevel(Level.NETHER);
        var game = SREGameWorldComponent.KEY.get(world);
        var foreignGame = SREGameWorldComponent.KEY.get(other);
        var previousMode = game.gameMode;
        var calls = new AtomicInteger();
        var mode = new SREMurderGameMode(SRE.id("session_owner"), 100, 1) {
            @Override public void beforeInitializeGame(ServerLevel level, SREGameWorldComponent state,
                    List<ServerPlayer> players) {}
            @Override public void initializeGame(ServerLevel level, SREGameWorldComponent state,
                    List<ServerPlayer> players) {
                helper.assertTrue(calls.incrementAndGet() == 1 && level == world, "Duplicate or foreign initialization");
                GameUtils.initializeGame(level);
                state.addRole(players.getFirst(), TMMRoles.CIVILIAN, false);
            }
        };
        try (var player = new TestPlayer(world, "owner_probe")) {
            GameUtils.setForcedReadyPlayers(List.of(player.getUUID()));
            GameUtils.trueStartGame(world, mode, 100);
            foreignGame.setGameStatus(GameStatus.STARTING);
            GameUtils.initializeGame(other);
            helper.assertTrue(foreignGame.getGameStatus() == GameStatus.STARTING && GameUtils.isStartingGame
                    && GameUtils.forcedReadyPlayers().contains(player.getUUID()), "Foreign world consumed the start");
            foreignGame.setGameStatus(GameStatus.INACTIVE);
            GameUtils.initializeGame(world);
            GameUtils.finalizeGame(other);
            GameUtils.initializeGame(world);
            helper.assertTrue(calls.get() == 1 && game.getGameStatus() == GameStatus.ACTIVE && GameUtils.isGameStarted
                    && game.getRole(player) == TMMRoles.CIVILIAN, "Foreign cleanup or repeated initialization");
            GameUtils.finalizeGame(world);
        } finally {
            foreignGame.setGameStatus(GameStatus.INACTIVE);
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            game.gameMode = previousMode;
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void roleAssignment(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var player = FakePlayer.get(world);
        var ability = SREAbilityPlayerComponent.KEY.get(player);
        var shop = SREPlayerShopComponent.KEY.get(player);
        var calls = new ArrayList<String>();
        var role = new NormalRole(SRE.id("assignment_probe"), 0, true, false, SRERole.MoodType.REAL, 100, true) {
            @Override public void onInit(MinecraftServer server, ServerPlayer actor) {
                calls.add("role");
                helper.assertTrue(ability.charges == -1 && shop.balance == 43, "Uninitialized defaults");
                ability.cooldown = 73;
                ability.setCharges(3);
            }
        };
        role.setInitialCoinCount(43);
        role.setComponentKey(SREAbilityPlayerComponent.KEY);
        role.setRoleData(context -> new SimpleRoleData(context) {
            @Override public void init() { calls.add("data"); }
            @Override public void clear() { calls.add("clear"); }
        });
        RoleInitialItems.INITIAL_ITEMS_MAP.put(role, List.of(() -> {
            calls.add("items");
            return Items.APPLE.getDefaultInstance();
        }));
        var playerId = player.getUUID();
        var roleId = role.identifier();
        ModdedRoleAssigned.EVENT.register((actor, assigned) -> {
            if (actor.getUUID().equals(playerId) && assigned.identifier().equals(roleId)) calls.add("listener");
        });
        try {
            game.addRole(player, role, false);
            ability.charges = 9;
            ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, role);
            helper.assertTrue(calls.equals(List.of("items", "role", "data", "listener")), calls.toString());
            helper.assertTrue(player.getInventory().countItem(Items.APPLE) == 1, "Expected one initial item");
            helper.assertTrue(ability.cooldown == 73 && ability.charges == 3 && shop.balance == 43, "Role defaults overwritten");
            ModdedRoleRemoved.EVENT.invoker().removeModdedRole(player, role);
            helper.assertTrue(calls.getLast().equals("clear"), "RoleData retained");
            game.addRole(player, ModRoles.MERCENARY, false);
            game.setStartingPlayerCount(20);
            ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, ModRoles.MERCENARY);
            var contract = MercenaryPlayerComponent.KEY.getNullable(player);
            helper.assertTrue(contract != null && contract.requiredContractKills == 3, "Mercenary assignment");
            ModdedRoleRemoved.EVENT.invoker().removeModdedRole(player, ModRoles.MERCENARY);
            helper.assertTrue(MercenaryPlayerComponent.KEY.getNullable(player) == null, "Slot retained after removal");
        } finally {
            RoleInitialItems.INITIAL_ITEMS_MAP.remove(role);
            game.setStartingPlayerCount(0);
            game.clearRoleMap();
            player.getInventory().clearContent();
            ability.init(false);
            shop.setBalance(0);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void roleChangesAndReassignment(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previousMode = game.gameMode;
        var calls = new ArrayList<String>();
        var automatic = new NormalRole(SRE.id("auto_probe"), 0, true, false, SRERole.MoodType.REAL, 100, true) {
            @Override public List<ItemStack> getDefaultItems() { return List.of(Items.APPLE.getDefaultInstance()); }
            @Override public void onInit(MinecraftServer server, ServerPlayer actor) {
                calls.add("auto-init");
                helper.assertTrue(game.getRole(actor) == this, "Role not mapped at initialization");
            }
        };
        automatic.setComponentKey(MercenaryPlayerComponent.KEY).setInitialCoinCount(43);
        automatic.setRoleData(context -> new SimpleRoleData(context) {
            @Override public void init() { calls.add("data"); }
            @Override public void clear() { calls.add("clear"); }
        });
        var manual = new NormalRole(SRE.id("manual_probe"), 0, true, false, SRERole.MoodType.REAL, 100, true) {
            @Override public List<ItemStack> getDefaultItems() { return List.of(Items.CARROT.getDefaultInstance()); }
            @Override public void onInit(MinecraftServer server, ServerPlayer actor) {
                calls.add("manual-init");
                helper.assertTrue(game.getRole(actor) == this && RoleData.getNullable(actor) == null
                        && MercenaryPlayerComponent.KEY.getNullable(actor) == null, "Old state visible to new role");
            }
        };
        manual.setComponentKey(MonokumaPlayerComponent.KEY).setAutoReset(false).setInitialCoinCount(17);
        var mode = new SREMurderGameMode(SRE.id("assignment_mode"), 100, 1) {
            @Override public void beforeInitializeGame(ServerLevel level, SREGameWorldComponent state,
                    List<ServerPlayer> players) {}
        };
        try (var player = new TestPlayer(world, "role_change")) {
            var id = player.getUUID();
            ModdedRoleAssigned.EVENT.register((actor, role) -> {
                if (actor.getUUID().equals(id)) calls.add("assigned:" + role.identifier().getPath());
            });
            ModdedRoleRemoved.EVENT.register((actor, role) -> {
                if (actor.getUUID().equals(id)) calls.add("removed:" + role.identifier().getPath());
            });
            var inventory = player.getInventory();
            var shop = SREPlayerShopComponent.KEY.get(player);
            var stats = PlayerStatsManager.get(player);
            var autoStats = stats.getOrCreateRoleStats(automatic.identifier());
            int before = autoStats.getTimesPlayed();
            for (int round = 1; round <= 2; round++) {
                calls.clear();
                Harpymodloader.addToForcedRoles(automatic, player);
                GameUtils.setForcedReadyPlayers(List.of(id));
                GameUtils.trueStartGame(world, mode, 100);
                GameUtils.initializeGame(world);
                helper.assertTrue(game.getGameStatus() == GameStatus.ACTIVE && game.getRole(player) == automatic
                        && calls.equals(List.of("auto-init", "data", "assigned:auto_probe")), "Round " + round + ": " + calls);
                var slot = MercenaryPlayerComponent.KEY.getNullable(player);
                helper.assertTrue(slot != null && slot.contractKillCount == 0 && inventory.countItem(Items.APPLE) == 1
                        && shop.balance == 43 && autoStats.getTimesPlayed() == before + round, "Bad initial state in round " + round);
                if (round == 1) {
                    slot.contractKillCount = 7;
                    var owned = MonokumaPlayerComponent.KEY.get(player);
                    owned.kill_count = 9;
                    var manualStats = stats.getOrCreateRoleStats(manual.identifier());
                    int manualBefore = manualStats.getTimesPlayed();
                    calls.clear();
                    RoleUtils.changeRole(player, manual, true, true, true);
                    helper.assertTrue(calls.equals(List.of("clear", "removed:auto_probe", "manual-init", "assigned:manual_probe")),
                            "Transfer order: " + calls);
                    helper.assertTrue(slot.contractKillCount == 0 && inventory.countItem(Items.APPLE) == 0
                            && inventory.countItem(Items.CARROT) == 1 && shop.balance == 17
                            && manualStats.getTimesPlayed() == manualBefore + 1, "Transfer state or stats");
                    calls.clear();
                    RoleUtils.changeRole(player, TMMRoles.CIVILIAN, false, false, false);
                    helper.assertTrue(calls.equals(List.of("removed:manual_probe", "assigned:" + TMMRoles.CIVILIAN.identifier().getPath()))
                            && MonokumaPlayerComponent.KEY.getNullable(player) == owned && owned.kill_count == 9
                            && inventory.countItem(Items.CARROT) == 1, "Manual slot or retained item reset: " + calls);
                    calls.clear();
                    RoleUtils.changeRole(player, automatic, false, false, false, true);
                    helper.assertTrue(game.getRole(player) == automatic && calls.isEmpty() && autoStats.getTimesPlayed() == before + 1
                            && MercenaryPlayerComponent.KEY.getNullable(player) == null && inventory.countItem(Items.APPLE) == 0,
                            "Silent transfer emitted events, rewards or stats");
                    var changes = SRE.REPLAY_MANAGER.currentReplayData.getTimeline().stream()
                            .filter(event -> event.getType() == GameReplayData.EventType.CHANGE_ROLE).toList();
                    helper.assertTrue(changes.size() == 1 && id.equals(changes.getFirst().getSourcePlayer())
                            && (automatic.identifier() + "===" + manual.identifier()).equals(changes.getFirst().getMessage()),
                            "Wrong role change in replay");
                }
                GameUtils.finalizeGame(world);
                helper.assertTrue(game.getGameStatus() == GameStatus.INACTIVE && game.getRole(player) == null
                        && MonokumaPlayerComponent.KEY.getNullable(player) == null && MercenaryPlayerComponent.KEY.getNullable(player) == null,
                        "Round state retained");
            }
        } finally {
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            Harpymodloader.FORCED_MODDED_ROLE.remove(automatic);
            Harpymodloader.FORCED_MODDED_ROLE_FLIP.values().remove(automatic);
            game.gameMode = previousMode;
            SREGameRoundEndComponent.KEY.get(world).resetForNewGame();
            SRE.REPLAY_MANAGER.resetReplay();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void playerLeavesDuringFade(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var round = SREGameRoundEndComponent.KEY.get(world);
        var mode = new SREMurderGameMode(SRE.id("fade_probe"), 100, 1);
        var settlements = new AtomicInteger();
        OnGameEnd.EVENT.register((level, component) -> {
            if (level == world) settlements.incrementAndGet();
        });
        try (var player = new TestPlayer(world, "leaving")) {
            round.setRoundEndData(List.of(player), GameUtils.WinStatus.PASSENGERS);
            round.setPlayerWin(player.getUUID(), true);
            round.CustomWinnerPlayers.add(player.getUUID());
            game.setLooseEndWinner(player.getUUID());
            GameUtils.setForcedReadyPlayers(List.of(player.getUUID()));
            GameUtils.trueStartGame(world, mode, 100);
            helper.assertTrue(game.getGameStatus() == GameStatus.STARTING, "Fade not entered");
            world.getServer().getPlayerList().remove(player);
            GameUtils.initializeGame(world);
            helper.assertTrue(game.getGameStatus() == GameStatus.INACTIVE && !GameUtils.isStartingGame, "Still starting");
            helper.assertTrue(settlements.get() == 0 && GameUtils.forcedReadyPlayers() == null, "Unexpected settlement");
            helper.assertTrue(!round.didWin(player.getUUID()) && round.CustomWinnerPlayers.isEmpty(), "Stale winner after abort");
            helper.assertTrue(game.getLooseEndWinner() == null && round.getWinStatus() == GameUtils.WinStatus.NONE, "Stale solo result");
        } finally {
            round.resetForNewGame();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void singerCleanupBaseline(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previousMode = game.gameMode;
        var mode = new SREMurderGameMode(SRE.id("singer_cleanup"), 100, 2) {
            @Override public void beforeInitializeGame(ServerLevel level, SREGameWorldComponent state,
                    List<ServerPlayer> players) {}
            @Override public void initializeGame(ServerLevel level, SREGameWorldComponent state, List<ServerPlayer> players) {
                state.addRole(players.getFirst(), ModRoles.SINGER, false);
                state.addRole(players.getLast(), TMMRoles.CIVILIAN, false);
            }
        };
        try (var singer = new TestPlayer(world, "singer_probe"); var listener = new TestPlayer(world, "listener_probe")) {
            for (boolean stopFirst : List.of(true, false)) {
                GameUtils.setForcedReadyPlayers(List.of(singer.getUUID(), listener.getUUID()));
                GameUtils.trueStartGame(world, mode, 100);
                GameUtils.initializeGame(world);
                helper.assertTrue(game.getRole(singer) == ModRoles.SINGER, "Missing singer at start");
                var music = SingerPlayerComponent.KEY.get(singer);
                music.musicRemainingTicks = 60;
                music.currentMusicIndex = 1;
                long singerBefore = singer.musicStops();
                long listenerBefore = listener.musicStops();
                if (stopFirst) {
                    GameUtils.stopGame(world);
                    GameUtils.stopGame(world);
                    helper.assertTrue(music.musicRemainingTicks == 0 && music.currentMusicIndex == -1,
                            "Music was not cleared before settlement");
                    expectMusicStops(helper, singer, singerBefore, 2);
                    expectMusicStops(helper, listener, listenerBefore, 2);
                }
                GameUtils.finalizeGame(world);
                GameUtils.finalizeGame(world);
                int settlementStops = 4;
                int expected = settlementStops + (stopFirst ? 2 : 0);
                expectMusicStops(helper, singer, singerBefore, expected);
                expectMusicStops(helper, listener, listenerBefore, expected);
                helper.assertTrue(music.musicRemainingTicks == 0 && music.currentMusicIndex == -1
                        && SingerPlayerComponent.KEY.getNullable(listener) == null, "Unexpected singer state after cleanup");
            }
            GameUtils.setForcedReadyPlayers(List.of(singer.getUUID(), listener.getUUID()));
            GameUtils.trueStartGame(world, mode, 100);
            long before = listener.musicStops();
            GameUtils.stopGame(world);
            expectMusicStops(helper, listener, before, 1);
        } finally {
            GameUtils.finalizeGame(world);
            game.gameMode = previousMode;
            SRE.REPLAY_MANAGER.resetReplay();
        }
        helper.succeed();
    }

    private static void expectMusicStops(GameTestHelper helper, TestPlayer player, long before, int expected) {
        long count = player.musicStops() - before;
        helper.assertTrue(count == expected, player.getScoreboardName() + " expected " + expected + " stops, got " + count);
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void musicResetDistinguishesExcludedListeners(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previous = game.gameMode;
        try (var listener = new TestPlayer(world, "music_excluded"); var participant = new TestPlayer(world, "music_active")) {
            UUID excluded = listener.getUUID();
            PlayerParticipationFilter.registerExclusion(player -> excluded.equals(player.getUUID()));
            game.gameMode = new SREMurderGameMode(SRE.id("excluded_cleanup"), 100, 1);
            game.setGameStatus(GameStatus.ACTIVE);
            long listenerBefore = listener.musicStops();
            long participantBefore = participant.musicStops();
            GameUtils.resetPlayer(participant);
            expectMusicStops(helper, listener, listenerBefore, 0);
            expectMusicStops(helper, participant, participantBefore, 1);
            GameUtils.finalizeGame(world);
            expectMusicStops(helper, listener, listenerBefore, 3);
            expectMusicStops(helper, participant, participantBefore, 5);
            helper.assertTrue(SingerPlayerComponent.KEY.getNullable(listener) == null, "Allocated a listener slot");
        } finally {
            GameUtils.finalizeGame(world);
            game.gameMode = previous;
            SRE.REPLAY_MANAGER.resetReplay();
        }
        helper.assertTrue(world.getServer().getPlayerList().getPlayerCount() == 0, "Expected empty test server");
        game.setGameStatus(GameStatus.STOPPING);
        game.setGameStatus(GameStatus.INACTIVE);
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void settlementCannotReenterOrRepeatStop(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previousMode = game.gameMode;
        var ends = new AtomicInteger();
        var mode = new SREMurderGameMode(SRE.id("settle_once"), 100, 1) {
            int stops;
            int stats;
            int finishes;
            @Override public void beforeInitializeGame(ServerLevel level, SREGameWorldComponent state,
                    List<ServerPlayer> players) {}
            @Override public void initializeGame(ServerLevel level, SREGameWorldComponent state,
                    List<ServerPlayer> players) { state.addRole(players.getFirst(), TMMRoles.CIVILIAN, false); }
            @Override public void stopGame(ServerLevel level) { stops++; }
            @Override public void recordWinStats(ServerLevel level, SREGameRoundEndComponent round,
                    SREGameWorldComponent state) { stats++; }
            @Override public void finalizeGame(ServerLevel level, SREGameWorldComponent state) { finishes++; }
        };
        OnGameEnd.EVENT.register((level, state) -> {
            if (state.gameMode == mode && ends.incrementAndGet() == 1) {
                GameUtils.stopGame(level);
                GameUtils.finalizeGame(level);
            }
        });
        try (var player = new TestPlayer(world, "settle_once")) {
            GameUtils.setForcedReadyPlayers(List.of(player.getUUID()));
            GameUtils.trueStartGame(world, mode, 100);
            GameUtils.initializeGame(world);
            GameUtils.stopGame(world);
            GameUtils.stopGame(world);
            GameUtils.finalizeGame(world);
            GameUtils.finalizeGame(world);
            helper.assertTrue(mode.stops == 1 && ends.get() == 1 && mode.stats == 1 && mode.finishes == 1,
                    "stop/end/stats/finish: " + mode.stops + "/" + ends + "/" + mode.stats + "/" + mode.finishes);
            helper.assertTrue(game.getGameStatus() == GameStatus.INACTIVE && !GameUtils.isGameStarted,
                    "Settlement retained the round");
            GameUtils.setForcedReadyPlayers(List.of(player.getUUID()));
            GameUtils.trueStartGame(world, mode, 100);
            helper.assertTrue(game.getGameStatus() == GameStatus.STARTING, "Settlement blocked the next round");
            GameUtils.stopGame(world);
        } finally {
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            game.gameMode = previousMode;
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void failedReplayCannotRepeatSettlement(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previousMode = game.gameMode;
        var failure = new IllegalStateException("Injected replay failure");
        var mode = new SREMurderGameMode(SRE.id("replay_failure"), 100, 1) {
            int stats;
            @Override public void recordWinStats(ServerLevel level, SREGameRoundEndComponent round,
                    SREGameWorldComponent state) { stats++; }
            @Override public void showReplay(ServerLevel level, SREGameRoundEndComponent round,
                    SREGameWorldComponent state) { if (stats == 1) throw failure; }
        };
        try (var player = new TestPlayer(world, "replay_failure")) {
            game.gameMode = mode;
            game.setGameStatus(GameStatus.ACTIVE);
            game.addRole(player, TMMRoles.CIVILIAN, false);
            mode.afterInitializeGame(world, game, new ArrayList<>(List.of(player)));
            try {
                GameUtils.finalizeGame(world);
                helper.fail("Missing replay failure");
            } catch (IllegalStateException actual) {
                helper.assertTrue(actual == failure, "Cleanup replaced the replay failure");
            }
            boolean cleaned = game.getGameStatus() == GameStatus.INACTIVE && game.getRoles().isEmpty();
            GameUtils.finalizeGame(world);
            helper.assertTrue(cleaned && mode.stats == 1, "After replay failed: cleaned=" + cleaned + ", stats=" + mode.stats);
            GameUtils.setForcedReadyPlayers(List.of(player.getUUID()));
            GameUtils.trueStartGame(world, mode, 100);
            helper.assertTrue(game.getGameStatus() == GameStatus.STARTING, "Failed replay blocked the next round");
            GameUtils.stopGame(world);
        } finally {
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            game.gameMode = previousMode;
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void failedEndStillCleansAndPreservesTheFirstError(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previousMode = game.gameMode;
        var endFailure = new IllegalStateException("Injected end failure");
        var resetFailure = new IllegalStateException("Injected mode reset failure");
        var playerFailure = new IllegalStateException("Injected player reset failure");
        var ends = new AtomicInteger();
        var mode = new SREMurderGameMode(SRE.id("end_failure"), 100, 1) {
            @Override public void recordWinStats(ServerLevel level, SREGameRoundEndComponent round,
                    SREGameWorldComponent state) { helper.fail("Failed event still counted a result"); }
            @Override public void resetServerState() {
                if (GameLifecycleManager.current() != null && GameLifecycleManager.current().phase == GameSession.Phase.CLEANING) {
                    GameUtils.finalizeGame(world);
                    throw resetFailure;
                }
            }
        };
        OnGameEnd.EVENT.register((level, state) -> {
            if (state.gameMode == mode && ends.incrementAndGet() == 1) throw endFailure;
        });
        try (var player = new TestPlayer(world, "end_failure")) {
            var playerId = player.getUUID();
            PlayerParticipationFilter.registerExclusion(candidate -> {
                if (candidate.getUUID().equals(playerId) && GameLifecycleManager.current() != null
                        && GameLifecycleManager.current().phase == GameSession.Phase.CLEANING) throw playerFailure;
                return false;
            });
            game.gameMode = mode;
            game.setGameStatus(GameStatus.ACTIVE);
            game.addRole(player, TMMRoles.CIVILIAN, false);
            try {
                GameUtils.finalizeGame(world);
                helper.fail("Missing end failure");
            } catch (IllegalStateException actual) {
                helper.assertTrue(actual == endFailure && List.of(actual.getSuppressed()).equals(List.of(resetFailure, playerFailure)),
                        "Lost end or cleanup failure: " + actual + " / " + List.of(actual.getSuppressed()));
            }
            GameUtils.finalizeGame(world);
            helper.assertTrue(ends.get() == 1 && GameLifecycleManager.current() == null && !GameUtils.isGameStarted
                    && game.getGameStatus() == GameStatus.INACTIVE && game.getRoles().isEmpty(), "Failed end repeated or retained a round");
        } finally {
            game.gameMode = previousMode;
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void failedDraftCommitReleasesSession(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previousMode = game.gameMode;
        var failure = new IllegalStateException("Injected assignment failure");
        var mode = new SRERolePickGameMode(SRE.id("failing_pick")) {
            @Override public void beforeInitializeGame(ServerLevel level, SREGameWorldComponent state,
                    List<ServerPlayer> players) {}
        };
        try (var first = new TestPlayer(world, "failed_pick"); var second = new TestPlayer(world, "failed_other")) {
            var roster = List.of(first.getUUID(), second.getUUID());
            var assignments = new AtomicInteger();
            ModdedRoleAssigned.EVENT.register((player, role) -> {
                if (roster.contains(player.getUUID()) && assignments.incrementAndGet() == 1) throw failure;
            });
            var stats = PlayerStatsManager.get(first);
            int games = stats.getTotalGamesPlayed();
            int outcomes = stats.getTotalWins() + stats.getTotalLosses();
            GameUtils.setForcedReadyPlayers(roster);
            GameUtils.trueStartGame(world, mode, 100);
            GameUtils.initializeGame(world);
            mode.handleSelectPacket(first, TMMRoles.CIVILIAN.identifier().toString());
            try {
                mode.handleSelectPacket(second, TMMRoles.CIVILIAN.identifier().toString());
                helper.fail("Draft listener did not fail");
            } catch (IllegalStateException actual) {
                helper.assertTrue(actual == failure && actual.getSuppressed().length == 0, "Wrong draft failure");
            }
            helper.assertTrue(game.getGameStatus() == GameStatus.INACTIVE && GameLifecycleManager.current() == null
                    && !mode.isRoleSelectionPending() && game.getRoles().isEmpty() && stats.getTotalGamesPlayed() == games
                    && stats.getTotalWins() + stats.getTotalLosses() == outcomes, "Failed draft counted or locked the round");
            GameUtils.setForcedReadyPlayers(roster);
            GameUtils.trueStartGame(world, mode, 100);
            GameUtils.initializeGame(world);
            helper.assertTrue(mode.isRoleSelectionPending() && assignments.get() == 1, "New draft blocked or auto-assigned");
            GameUtils.finalizeGame(world);
        } finally {
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            game.gameMode = previousMode;
            SREGameRoundEndComponent.KEY.get(world).resetForNewGame();
            SRE.REPLAY_MANAGER.resetReplay();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void draftCallbacksCannotCommitIntoTheNextRound(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previousMode = game.gameMode;
        var pick = new SRERolePickGameMode(SRE.id("owned_pick")) {
            @Override public void beforeInitializeGame(ServerLevel level, SREGameWorldComponent state,
                    List<ServerPlayer> players) {}
        };
        var rotation = new SRERoleRotationGameMode(SRE.id("owned_rotation")) {
            @Override public void beforeInitializeGame(ServerLevel level, SREGameWorldComponent state,
                    List<ServerPlayer> players) {}
        };
        try (var first = new TestPlayer(world, "draft_first"); var second = new TestPlayer(world, "draft_second")) {
            var roster = List.of(first.getUUID(), second.getUUID());
            var assignments = new AtomicInteger();
            var restart = new AtomicBoolean();
            ModdedRoleAssigned.EVENT.register((player, role) -> {
                if (!roster.contains(player.getUUID())) return;
                assignments.incrementAndGet();
                if (!restart.compareAndSet(true, false)) return;
                var level = player.serverLevel();
                var mode = SREGameWorldComponent.KEY.get(level).getGameMode();
                GameUtils.finalizeGame(level);
                GameUtils.setForcedReadyPlayers(roster);
                GameUtils.trueStartGame(level, mode, 100);
                GameUtils.initializeGame(level);
            });
            for (var mode : List.of(pick, rotation)) {
                var stats = PlayerStatsManager.get(first);
                int games = stats.getTotalGamesPlayed();
                int outcomes = stats.getTotalWins() + stats.getTotalLosses();
                assignments.set(0);
                restart.set(true);
                GameUtils.setForcedReadyPlayers(roster);
                GameUtils.trueStartGame(world, mode, 100);
                GameUtils.initializeGame(world);
                var original = GameLifecycleManager.current();
                helper.assertTrue(original != null && original.phase == GameSession.Phase.SELECTING
                        && game.getGameStatus() == GameStatus.ACTIVE && GameUtils.isGameStarted, "Expected draft phase");
                for (int attempt = 0; attempt < 2; attempt++) {
                    if (mode == pick) {
                        pick.handleSelectPacket(first, TMMRoles.CIVILIAN.identifier().toString());
                        pick.handleSelectPacket(second, TMMRoles.CIVILIAN.identifier().toString());
                    } else {
                        var owner = GameLifecycleManager.current();
                        for (int tick = 0; tick < 1401 && rotation.isRoleSelectionPending()
                                && GameLifecycleManager.current() == owner; tick++) rotation.tickServerGameLoop(world, game);
                    }
                    if (attempt == 0) {
                        helper.assertTrue(GameLifecycleManager.current() != original && mode.isRoleSelectionPending()
                                && game.getRole(first) == SpecialGameModeRoles.CUSTOM_PENDING && assignments.get() == 1
                                && stats.getTotalGamesPlayed() == games && stats.getTotalWins() + stats.getTotalLosses() == outcomes
                                && SRE.REPLAY_MANAGER.currentReplayData.getPlayerRoles().isEmpty(), "Stale draft committed: " + mode.identifier);
                    }
                }
                helper.assertTrue(GameLifecycleManager.current().phase == GameSession.Phase.ACTIVE
                        && !mode.isRoleSelectionPending() && assignments.get() == 3 && stats.getTotalGamesPlayed() == games + 1
                        && SRE.REPLAY_MANAGER.currentReplayData.getPlayerRoles().size() == 2, "Invalid final draft: " + mode.identifier);
                GameUtils.finalizeGame(world);
            }
        } finally {
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            game.gameMode = previousMode;
            SREGameRoundEndComponent.KEY.get(world).resetForNewGame();
            SRE.REPLAY_MANAGER.resetReplay();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void patchedWinnersDriveStats(GameTestHelper helper) throws ReflectiveOperationException {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var round = SREGameRoundEndComponent.KEY.get(world);
        var previousMode = game.gameMode;
        try (var passenger = new TestPlayer(world, "patched_out"); var opponent = new TestPlayer(world, "patched_in")) {
            var mode = new SREMurderGameMode(SRE.id("patch_results")) {
                @Override public void recordWinStats(ServerLevel level, SREGameRoundEndComponent result,
                        SREGameWorldComponent state) {
                    super.recordWinStats(level, result, state);
                    super.recordWinStats(level, result, state);
                    helper.assertTrue(result.didWin(passenger.getUUID()) && !result.didWin(opponent.getUUID()),
                            "Missing baseline decisions");
                    result.setPlayerWin(passenger.getUUID(), false);
                    result.setPlayerWin(opponent.getUUID(), true);
                }
            };
            var players = new ArrayList<ServerPlayer>(List.of(passenger, opponent));
            game.gameMode = mode;
            game.setGameStatus(GameStatus.ACTIVE);
            game.addRole(passenger, TMMRoles.CIVILIAN, false);
            game.addRole(opponent, TMMRoles.KILLER, false);
            mode.afterInitializeGame(world, game, players);
            var removed = PlayerStatsManager.get(passenger);
            var added = PlayerStatsManager.get(opponent);
            int losses = removed.getTotalLosses();
            int wins = added.getTotalWins();
            int factionWins = added.getTotalKillerWins();
            OnGameEnd.EVENT.register((level, state) -> {
                if (state.gameMode == mode) GameUtils.recordWinStats(level, round, state, false);
            });
            round.setRoundEndData(players, GameUtils.WinStatus.PASSENGERS);
            GameUtils.finalizeGame(world);
            helper.assertTrue(!round.didWin(passenger.getUUID()) && round.didWin(opponent.getUUID()), "Lost patch");
            helper.assertTrue(removed.getTotalLosses() == losses + 1 && removed.getTotalWins() == 0
                    && added.getTotalLosses() == 0 && added.getTotalWins() == wins + 1
                    && added.getTotalKillerWins() == factionWins + 1, "Stats ignored or duplicated the final winners");
            var expected = Map.of(passenger.getUUID(), false, opponent.getUUID(), true);
            if (Boolean.getBoolean("sre.testLotteryRecords")) verifySavedMatch(helper, expected);
            var replay = SRE.REPLAY_MANAGER.currentReplayData;
            helper.assertTrue(replay.getPlayerResults().equals(expected), "Replay ignored the final winners");
            var saved = SRE.REPLAY_MANAGER.loadReplay();
            helper.assertTrue(saved != null && saved.getPlayerResults().equals(expected), "Replay file lost results");
            var build = MatchRecordService.class.getDeclaredMethod("build", io.wifi.starrailexpress.api.replay.GameReplayManager.class,
                    GameReplayData.class, net.minecraft.core.RegistryAccess.class);
            build.setAccessible(true);
            var record = (MatchRecord) build.invoke(null, SRE.REPLAY_MANAGER, saved, world.registryAccess());
            var stored = MatchRecord.fromJson(record.toJson());
            helper.assertTrue(stored.players.size() == 2 && stored.players.stream()
                    .allMatch(row -> expected.get(UUID.fromString(row.uuid)).equals(row.won)), "Record lost results");
            round.resetForNewGame();
            helper.assertTrue(replay.getPlayerResults().equals(expected), "Next round mutated the old replay");
        } finally {
            game.gameMode = previousMode;
            game.clearRoleMap();
            game.setGameStatus(GameStatus.INACTIVE);
            round.resetForNewGame();
            SRE.REPLAY_MANAGER.resetReplay();
        }
        helper.succeed();
    }

    static void verifySavedMatch(GameTestHelper helper, Map<UUID, Boolean> expected) {
        helper.assertTrue(MatchRecordStore.isAvailable(), "Lottery match store is unavailable");
        var page = MatchRecordStore.listWindowAsync(0, 10).orTimeout(5, TimeUnit.SECONDS).join();
        int matches = 0;
        for (var summary : page.items()) {
            var record = MatchRecordStore.loadAsync(summary.matchId).orTimeout(5, TimeUnit.SECONDS).join().orElseThrow();
            if (record.players.stream().noneMatch(row -> expected.containsKey(UUID.fromString(row.uuid)))) continue;
            var actual = new java.util.HashMap<UUID, Boolean>();
            for (var row : record.players) actual.put(UUID.fromString(row.uuid), row.won);
            helper.assertTrue(record.players.size() == expected.size() && actual.equals(expected),
                    "Lottery record lost final winners: " + actual);
            matches++;
        }
        helper.assertTrue(matches == 1, "Expected one indexed match for this roster, got " + matches);
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void unrankedResultsExcludeSpectatorsAndAbortedRounds(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var round = SREGameRoundEndComponent.KEY.get(world);
        var previousMode = game.gameMode;
        var mode = new SREMurderGameMode(SRE.id("unranked"), 100, 2) {
            @Override public boolean shouldRecordPlayerStats() { return false; }
            @Override public void beforeInitializeGame(ServerLevel level, SREGameWorldComponent state,
                    List<ServerPlayer> players) {}
            @Override public void initializeGame(ServerLevel level, SREGameWorldComponent state,
                    List<ServerPlayer> players) {
                players.forEach(player -> state.addRole(player, TMMRoles.CIVILIAN, false));
            }
        };
        try (var first = new TestPlayer(world, "unranked_a"); var second = new TestPlayer(world, "unranked_b");
                var viewer = new TestPlayer(world, "unranked_viewer")) {
            var expected = Map.of(first.getUUID(), true, second.getUUID(), false);
            for (var status : List.of(GameUtils.WinStatus.CUSTOM, GameUtils.WinStatus.NONE)) {
                GameUtils.setForcedReadyPlayers(expected.keySet());
                GameUtils.trueStartGame(world, mode, 100);
                GameUtils.initializeGame(world);
                round.setRoundEndData(List.of(first, second, viewer), status);
                if (status == GameUtils.WinStatus.CUSTOM) {
                    round.CustomWinnerID = "probe";
                    round.setPlayerWin(first.getUUID(), true);
                }
                GameUtils.finalizeGame(world);
                var results = SRE.REPLAY_MANAGER.currentReplayData.getPlayerResults();
                helper.assertTrue(status == GameUtils.WinStatus.NONE ? results.isEmpty() : results.equals(expected),
                        "Wrong unranked results " + results);
                helper.assertTrue(PlayerStatsManager.get(first).getTotalWins() == 0
                        && PlayerStatsManager.get(second).getTotalLosses() == 0, "Unranked mode wrote stats");
            }
        } finally {
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            game.gameMode = previousMode;
            round.resetForNewGame();
            SRE.REPLAY_MANAGER.resetReplay();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void staleSkillTargetCannotSpendCharge(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var player = FakePlayer.get(world);
        var ability = SREAbilityPlayerComponent.KEY.get(player);
        var role = new NormalRole(SRE.id("target_probe"), 0, true, false, SRERole.MoodType.REAL, 100, true);
        var skill = SRE.id("stale_target");
        var attempts = new AtomicInteger();
        try {
            game.setGameStatus(GameStatus.ACTIVE);
            game.isSkillAvailable = true;
            game.addRole(player, role, false);
            RoleSkill.register(role, RoleSkill.skill(skill, "probe", context -> {
                attempts.incrementAndGet();
                return true;
            }).withTarget().charges(1).build());
            helper.assertTrue(!RoleSkill.beginUseWithTarget(player, UUID.randomUUID()) && attempts.get() == 0
                    && ability.getCastCount(skill) == 0, "Stale target reached the handler");
            helper.assertTrue(RoleSkill.beginUse(player) && attempts.get() == 1, "Lost handler-selected target path");
        } finally {
            RoleSkill.unregister(role.identifier());
            ability.init(false);
            game.clearRoleMap();
            game.isSkillAvailable = false;
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void settlementAndDrafts(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var round = SREGameRoundEndComponent.KEY.get(world);
        var previousMode = game.gameMode;
        try (var player = new TestPlayer(world, "contract")) {
            helper.assertTrue(world.getServer().getPlayerList().getPlayer(player.getUUID()) == player, "Mock disconnected");
            player.setGameMode(GameType.ADVENTURE);
            var players = new ArrayList<ServerPlayer>(List.of(player));
            var stats = PlayerStatsManager.get(player);
            int wins = stats.getTotalWins();
            int losses = stats.getTotalLosses();
            int games = stats.getTotalGamesPlayed();
            game.setGameStatus(GameStatus.ACTIVE);
            game.addRole(player, ModRoles.MERCENARY, false);
            ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, ModRoles.MERCENARY);
            var mercenary = MercenaryPlayerComponent.KEY.getNullable(player);
            for (boolean achieved : List.of(false, true)) {
                round.resetForNewGame();
                mercenary.contractKillCount = achieved ? mercenary.requiredContractKills : 0;
                round.setRoundEndData(players, GameUtils.WinStatus.PASSENGERS);
                GameUtils.recordWinStats(world, round, game, false);
                helper.assertTrue(round.didWin(player.getUUID()) == achieved, "Contract result");
            }
            helper.assertTrue(stats.getTotalWins() == wins + 1 && stats.getTotalLosses() == losses + 1, "Outcome count");
            ModdedRoleRemoved.EVENT.invoker().removeModdedRole(player, ModRoles.MERCENARY);
            helper.assertTrue(round.didWin(player.getUUID()), "Result lost during role cleanup");
            round.resetForNewGame();
            helper.assertTrue(!round.didWin(player.getUUID()) && round.CustomWinnerPlayers.isEmpty(), "Stale result");
            for (var mode : List.of(new SRERolePickGameMode(SRE.id("pick_probe")),
                    new SRERoleRotationGameMode(SRE.id("rotation_probe")))) {
                game.gameMode = mode;
                mode.initializeGame(world, game, players);
                mode.afterInitializeGame(world, game, players);
                mode.recordPlayerStats(world, game, players);
                var replay = SRE.REPLAY_MANAGER.currentReplayData;
                helper.assertTrue(mode.isRoleSelectionPending() && replay.getPlayerRoles().isEmpty(), "Provisional replay");
                helper.assertTrue(stats.getTotalGamesPlayed() == games, "Provisional game counted");
                if (mode instanceof SRERolePickGameMode pick) {
                    pick.handleSelectPacket(player, TMMRoles.CIVILIAN.identifier().toString());
                    pick.handleSelectPacket(player, "random");
                } else if (mode instanceof SRERoleRotationGameMode rotation) {
                    for (int tick = 0; tick < 701 && mode.isRoleSelectionPending(); tick++) {
                        mode.tickServerGameLoop(world, game);
                    }
                    rotation.handleSelectPacket(player, "random");
                }
                var selected = game.getRole(player);
                helper.assertTrue(!mode.isRoleSelectionPending() && selected != null
                        && selected != SpecialGameModeRoles.CUSTOM_PENDING, "Draft unfinished for " + mode.identifier);
                games++;
                helper.assertTrue(stats.getTotalGamesPlayed() == games, "Draft counted more or less than once");
                helper.assertTrue(replay == SRE.REPLAY_MANAGER.currentReplayData
                        && selected.identifier().toString().equals(replay.getPlayerRoles().get(player.getUUID())), "Replay role");
                helper.assertTrue(replay.getTimeline().stream().filter(event -> event.getType() == GameReplayData.EventType.GAME_START)
                        .count() == 1, "Replay start count");
                ModdedRoleRemoved.EVENT.invoker().removeModdedRole(player, selected);
                mode.resetServerState();
            }
        } finally {
            game.gameMode = previousMode;
            game.clearRoleMap();
            game.setGameStatus(GameStatus.INACTIVE);
            round.resetForNewGame();
            SRE.REPLAY_MANAGER.resetReplay();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void nearestSurvivorAtSettlement(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var round = SREGameRoundEndComponent.KEY.get(world);
        var previousMode = game.gameMode;
        try (var player = new TestPlayer(world, "observer");
                var passenger = new TestPlayer(world, "passenger");
                var opponent = new TestPlayer(world, "opponent")) {
            var players = new ArrayList<ServerPlayer>(List.of(player, passenger, opponent));
            for (var actor : players) actor.setGameMode(GameType.ADVENTURE);
            helper.assertTrue(players.stream().allMatch(GameUtils::isPlayerAliveAndSurvivalIgnoreShitSplit),
                    "Expected three active players");
            var mode = new SREMurderGameMode(SRE.id("nearest_probe"));
            game.gameMode = mode;
            game.setGameStatus(GameStatus.ACTIVE);
            game.setPlayerCount(players.size());
            game.addRole(player, ModRoles.MONOKUMA, false);
            game.addRole(passenger, TMMRoles.CIVILIAN, false);
            game.addRole(opponent, TMMRoles.KILLER, false);
            passenger.setPos(player.position().add(3, 0, 0));
            opponent.setPos(player.position().add(1, 0, 0));
            var state = MonokumaPlayerComponent.KEY.get(player);
            state.phase = 3;
            mode.afterInitializeGame(world, game, players);
            round.setRoundEndData(players, GameUtils.WinStatus.PASSENGERS);
            mode.recordWinStats(world, round, game);
            helper.assertTrue(!round.didWin(player.getUUID()), "Followed a more distant passenger");
            round.resetForNewGame();
            opponent.setGameMode(GameType.SPECTATOR);
            helper.assertTrue(opponent.isSpectator(), "Spectator mode ignored");
            round.setRoundEndData(players, GameUtils.WinStatus.PASSENGERS);
            GameUtils.finalizeGame(world);
            helper.assertTrue(round.didWin(player.getUUID()) && round.didWin(passenger.getUUID()),
                    "Lost the surviving passenger's result during cleanup");
            helper.assertTrue(game.getPlayerCount() == 0 && game.getRoles().isEmpty(), "Unfinished cleanup");
        } finally {
            game.gameMode = previousMode;
            game.setPlayerCount(0);
            game.clearRoleMap();
            game.setGameStatus(GameStatus.INACTIVE);
            round.resetForNewGame();
            SRE.REPLAY_MANAGER.resetReplay();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void abortedDraftsAndOrdinaryMode(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var round = SREGameRoundEndComponent.KEY.get(world);
        var previousMode = game.gameMode;
        try (var player = new TestPlayer(world, "draft")) {
            var players = new ArrayList<ServerPlayer>(List.of(player));
            var stats = PlayerStatsManager.get(player);
            int wins = stats.getTotalWins();
            int losses = stats.getTotalLosses();
            int games = stats.getTotalGamesPlayed();
            for (var mode : List.of(new SRERolePickGameMode(SRE.id("abort_pick")),
                    new SRERoleRotationGameMode(SRE.id("abort_rotation")))) {
                player.setGameMode(GameType.ADVENTURE);
                game.gameMode = mode;
                game.setGameStatus(GameStatus.ACTIVE);
                mode.initializeGame(world, game, players);
                mode.afterInitializeGame(world, game, players);
                mode.recordPlayerStats(world, game, players);
                helper.assertTrue(mode.isRoleSelectionPending() && game.getRole(player) == SpecialGameModeRoles.CUSTOM_PENDING,
                        "Expected provisional role");
                round.setRoundEndData(players, GameUtils.WinStatus.PASSENGERS);
                GameUtils.finalizeGame(world);
                helper.assertTrue(!mode.isRoleSelectionPending() && game.getGameStatus() == GameStatus.INACTIVE,
                        "Unfinished abort");
                game.setGameStatus(GameStatus.ACTIVE);
                if (mode instanceof SRERolePickGameMode pick) pick.handleSelectPacket(player, "random");
                if (mode instanceof SRERoleRotationGameMode rotation) rotation.handleSelectPacket(player, "random");
                helper.assertTrue(game.getRoles().isEmpty() && stats.getTotalGamesPlayed() == games, "Late selection accepted");
                helper.assertTrue(stats.getTotalWins() == wins && stats.getTotalLosses() == losses, "Draft outcome counted");
                helper.assertTrue(SRE.REPLAY_MANAGER.currentReplayData.getPlayerResults().isEmpty(), "Draft recorded outcomes");
                round.resetForNewGame();
            }
            player.setGameMode(GameType.ADVENTURE);
            var ordinary = new SREMurderGameMode(SRE.id("ordinary_probe"));
            game.gameMode = ordinary;
            game.addRole(player, TMMRoles.CIVILIAN, false);
            ordinary.afterInitializeGame(world, game, players);
            ordinary.recordPlayerStats(world, game, players);
            helper.assertTrue(stats.getTotalGamesPlayed() == games + 1, "Ordinary game not counted");
            round.setRoundEndData(players, GameUtils.WinStatus.PASSENGERS);
            GameUtils.finalizeGame(world);
            helper.assertTrue(stats.getTotalWins() == wins + 1 && round.didWin(player.getUUID()), "Ordinary result lost");
        } finally {
            game.gameMode = previousMode;
            game.clearRoleMap();
            game.setGameStatus(GameStatus.INACTIVE);
            round.resetForNewGame();
            SRE.REPLAY_MANAGER.resetReplay();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void invalidRecallKeepsBalanceAndCooldown(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var player = FakePlayer.get(world);
        var ability = SREAbilityPlayerComponent.KEY.get(player);
        var shop = SREPlayerShopComponent.KEY.get(player);
        game.setGameStatus(GameStatus.ACTIVE);
        game.isSkillAvailable = true;
        try {
            game.addRole(player, ModRoles.RECALLER, false);
            ability.cooldown = 0;
            shop.setBalance(100);
            helper.assertTrue(RoleSkill.beginUse(player), "Mark rejected");
            var mark = RecallerPlayerComponent.KEY.getNullable(player);
            helper.assertTrue(mark != null && mark.placed, "No mark");
            mark.markedDimension = SRE.id("other_dimension");
            ability.cooldown = 0;
            helper.assertTrue(!RoleSkill.beginUse(player), "Invalid recall succeeded");
            helper.assertTrue(mark.placed && ability.cooldown == 0 && shop.balance == 100, "Failed recall spent resources");
        } finally {
            ModdedRoleRemoved.EVENT.invoker().removeModdedRole(player, ModRoles.RECALLER);
            game.clearRoleMap();
            ability.init(false);
            shop.setBalance(0);
            game.isSkillAvailable = false;
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void voodooBindsEliminatedPlayersAndConsumesOnce(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previousMode = game.gameMode;
        boolean previousSkills = game.isSkillAvailable;
        var kills = new ArrayList<UUID>();
        var resting = new AtomicBoolean();
        try (var owner = new TestPlayer(world, "voodoo_owner");
             var target = new TestPlayer(world, "voodoo_target");
             var killer = new TestPlayer(world, "voodoo_killer")) {
            game.gameMode = new SREMurderGameMode(SRE.id("voodoo_probe")) {
                @Override public void killPlayer(Player victim, boolean body, Player attacker,
                                                 ResourceLocation reason, boolean forced) {
                    if (GameConstants.DeathReasons.DISCONNECT.equals(reason)) return; // TestPlayer.close()
                    helper.assertTrue(forced && attacker == null && reason.toString().equals("noellesroles:voodoo"),
                            "Expected the ordinary Voodoo forced kill");
                    kills.add(victim.getUUID());
                }
            };
            owner.setGameMode(GameType.ADVENTURE);
            killer.setGameMode(GameType.ADVENTURE);
            target.setGameMode(GameType.SPECTATOR);
            game.setGameStatus(GameStatus.ACTIVE);
            game.isSkillAvailable = true;
            game.addRole(owner, ModRoles.VOODOO, false);
            game.addRole(killer, TMMRoles.KILLER, false);
            var ability = SREAbilityPlayerComponent.KEY.get(owner);
            var binding = VoodooPlayerComponent.KEY.getOrCreate(owner);
            binding.init();
            ability.cooldown = 0;
            ModPacketsReciever.handleMorphTarget(owner, owner.getUUID());
            ModPacketsReciever.handleMorphTarget(owner, target.getUUID());
            helper.assertTrue(ability.cooldown == 0 && owner.getUUID().equals(binding.target),
                    "Self or non-participant accepted");
            game.addRole(target, TMMRoles.CIVILIAN, false);
            ModPacketsReciever.handleMorphTarget(owner, target.getUUID());
            ModPacketsReciever.handleMorphTarget(owner, killer.getUUID());
            helper.assertTrue(ability.cooldown == 300 && target.getUUID().equals(binding.target),
                    "Eliminated target must bind and start the same cooldown");
            VoodooDeathHandler.triggerBoundKill(owner, killer);
            helper.assertTrue(kills.isEmpty() && owner.getUUID().equals(binding.target),
                    "An eliminated target must consume the curse without a kill");
            var targetId = target.getUUID();
            PlayerEliminationEvents.IS_RESTING.register(p -> resting.get() && p.getUUID().equals(targetId));
            target.setGameMode(GameType.ADVENTURE);
            resting.set(true);
            ability.cooldown = 0;
            ModPacketsReciever.handleMorphTarget(owner, targetId);
            helper.assertTrue(ability.cooldown == 300 && targetId.equals(binding.target), "Resting target rejected");
            VoodooDeathHandler.triggerBoundKill(owner, killer);
            helper.assertTrue(kills.isEmpty() && owner.getUUID().equals(binding.target), "Resting target killed");
            resting.set(false);
            target.setGameMode(GameType.SPECTATOR);
            ability.cooldown = 0;
            ModPacketsReciever.handleMorphTarget(owner, target.getUUID());
            target.setGameMode(GameType.ADVENTURE);
            VoodooDeathHandler.triggerBoundKill(owner, killer);
            VoodooDeathHandler.triggerBoundKill(owner, killer);
            helper.assertTrue(kills.equals(List.of(target.getUUID())) && owner.getUUID().equals(binding.target),
                    "Revived target should be killed exactly once");
            ability.cooldown = 0;
            ModPacketsReciever.handleMorphTarget(owner, killer.getUUID());
            helper.assertTrue(ability.cooldown == 300 && killer.getUUID().equals(binding.target),
                    "Living target rejected");
            target.setGameMode(GameType.SPECTATOR);
            game.addRole(owner, BounsRoles.LENGXIAO, false);
            ability.cooldown = 0;
            ModPacketsReciever.handleMorphTarget(owner, target.getUUID());
            helper.assertTrue(ability.cooldown == 0, "Lengxiao must still reject eliminated targets");
            ModPacketsReciever.handleMorphTarget(owner, killer.getUUID());
            helper.assertTrue(ability.cooldown == 300, "Lengxiao should still bind a living target");
        } finally {
            resting.set(false);
            game.gameMode = previousMode;
            game.clearRoleMap();
            game.isSkillAvailable = previousSkills;
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void targetedSkillChargesOnce(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var events = new AtomicInteger();
        try (var player = new TestPlayer(world, "sender"); var target = new TestPlayer(world, "target")) {
            player.setGameMode(GameType.ADVENTURE);
            target.setGameMode(GameType.ADVENTURE);
            game.setGameStatus(GameStatus.ACTIVE);
            game.isSkillAvailable = true;
            game.addRole(player, ModRoles.EXAMPLER, false);
            game.addRole(target, TMMRoles.CIVILIAN, false);
            var ability = SREAbilityPlayerComponent.KEY.get(player);
            var shop = SREPlayerShopComponent.KEY.get(player);
            var targetId = target.getUUID();
            ability.cooldown = 0;
            shop.setBalance(200);
            OnRoleSkillUse.AFTER.register((actor, current) -> {
                if (actor == player) events.incrementAndGet();
                return true;
            });
            var bridged = new AtomicInteger();
            org.agmas.noellesroles.events.OnRoleSkillUse.AFTER.register((actor, current) -> {
                if (actor == player) bridged.incrementAndGet();
                return true;
            });
            helper.assertTrue(!RoleSkill.beginUseWithTarget(player, UUID.randomUUID()) && shop.balance == 200,
                    "Missing target spent resources");
            shop.setBalance(99);
            helper.assertTrue(!RoleSkill.beginUseWithTarget(player, targetId) && shop.balance == 99 && ability.cooldown == 0,
                    "Insufficient funds accepted");
            helper.assertTrue(events.get() == 0 && bridged.get() == 0
                    && !ServerPacketPreconditions.consumeForcedProblemSet(targetId, world.getGameTime()), "Failure emitted success");
            shop.setBalance(200);
            helper.assertTrue(RoleSkill.beginUseWithTarget(player, targetId), "Valid target rejected");
            helper.assertTrue(ServerPacketPreconditions.consumeForcedProblemSet(targetId, world.getGameTime()),
                    "Target did not receive a session");
            helper.assertTrue(!RoleSkill.beginUseWithTarget(player, targetId), "Cooldown ignored");
            helper.assertTrue(!ServerPacketPreconditions.consumeForcedProblemSet(targetId, world.getGameTime()),
                    "Cooldown created another session");
            helper.assertTrue(events.get() == 1 && bridged.get() == 1 && ability.cooldown == 90 * 20 && shop.balance == 100,
                    "Unexpected event count, cooldown or balance");
        } finally {
            ServerPacketPreconditions.clearAllRuntimeSessions();
            game.clearRoleMap();
            game.isSkillAvailable = false;
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void skillEvents(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var player = FakePlayer.get(world);
        var after = new AtomicInteger();
        var bridged = new AtomicInteger();
        var permitted = new AtomicBoolean(true);
        var attempts = new AtomicInteger();
        var ability = SREAbilityPlayerComponent.KEY.get(player);
        var shop = SREPlayerShopComponent.KEY.get(player);
        var role = new NormalRole(SRE.id("skill_probe"), 0, true, false, SRERole.MoodType.REAL, 100, true) {
            @Override public boolean onAbilityUse(ServerPlayer actor) {
                attempts.incrementAndGet();
                return true;
            }
        };
        OnRoleSkillUse.BEFORE.register((actor, current) -> actor != player || permitted.get());
        org.agmas.noellesroles.events.OnRoleSkillUse.AFTER.register((actor, current) -> {
            if (actor == player) bridged.incrementAndGet();
            return true;
        });
        OnRoleSkillUse.AFTER.register((actor, current) -> {
            if (actor == player) after.incrementAndGet();
            return true;
        });
        game.setGameStatus(GameStatus.ACTIVE);
        game.isSkillAvailable = true;
        try {
            game.addRole(player, ModRoles.EXAMPLER, false);
            ability.cooldown = 50;
            helper.assertTrue(!RoleSkill.beginUse(player) && after.get() == 0, "Cooldown counted as success");
            ability.cooldown = 0;
            shop.setBalance(0);
            helper.assertTrue(!RoleSkill.beginUse(player), "Insufficient funds");
            shop.setBalance(300);
            helper.assertTrue(!RoleSkill.beginUseWithTarget(player, UUID.randomUUID()), "Missing target");
            helper.assertTrue(shop.balance == 300 && ability.cooldown == 0, "Target rejection spent resources");
            game.addRole(player, ModRoles.GUARD, false);
            helper.assertTrue(!RoleSkill.beginUse(player), "Empty inventory");
            game.addRole(player, role, false);
            permitted.set(false);
            helper.assertTrue(!RoleSkill.beginUse(player) && attempts.get() == 0, "BEFORE veto");
            permitted.set(true);
            RoleSkill.register(role, RoleSkill.skill(SRE.id("handler_probe"), "probe", context -> false).build());
            helper.assertTrue(!RoleSkill.beginUse(player) && attempts.get() == 0, "Rejected handler fell through");
            RoleSkill.unregister(role.identifier());
            RoleSkill.register(role, RoleSkill.skill(SRE.id("handler_probe"), "probe", context -> { attempts.incrementAndGet(); return false; }).build());
            helper.assertTrue(!RoleSkill.beginUse(player) && attempts.get() == 1, "Failed callback");
            helper.assertTrue(after.get() == 0 && bridged.get() == 0, "Failure emitted AFTER");
            RoleSkill.unregister(role.identifier());
            helper.assertTrue(RoleSkill.beginUse(player) && attempts.get() == 2, "Role hook");
            RoleSkill.register(role, RoleSkill.skill(SRE.id("handler_probe"), "probe", context -> true).build());
            helper.assertTrue(RoleSkill.beginUse(player) && attempts.get() == 2, "Bound handler");
            RoleSkill.unregister(role.identifier());
            var id = SRE.id("continuous_probe");
            var allowed = new AtomicBoolean(false);
            RoleSkill.register(role, RoleSkill.skill(id, "probe", context -> allowed.get()).charges(2).continuous(1).build());
            helper.assertTrue(!RoleSkill.beginUse(player) && ability.getSkillState(id).charges == 2, "Failed cast consumed charge");
            allowed.set(true);
            helper.assertTrue(RoleSkill.beginUse(player), "Press");
            helper.assertTrue(RoleSkill.beginUse(player, null, 0, RoleSkill.Phase.HOLD), "Hold");
            helper.assertTrue(!RoleSkill.beginUse(player, null, 0, RoleSkill.Phase.RELEASE), "Release");
            helper.assertTrue(ability.getCastingSkill() == null && ability.getSkillState(id).charges == 0, "Casting state");
            game.isSkillAvailable = false;
            RoleSkill.register(role, RoleSkill.skill(SRE.id("switch_probe"), "probe", context -> true).modeSwitch(true).build());
            helper.assertTrue(RoleSkill.beginUse(player), "Mode switch");
            helper.assertTrue(after.get() == 5 && bridged.get() == 5, "Unexpected event count");
        } finally {
            RoleSkill.unregister(role.identifier());
            ability.init(false);
            shop.setBalance(0);
            game.clearRoleMap();
            game.isSkillAvailable = false;
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }
}
