package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.contract.match.GameLifecycleEvents;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.storage.LevelResource;
import org.agmas.noellesroles.game.roles.innocence.singer.SingerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.cuckoo.CuckooEggData;
import org.agmas.noellesroles.game.roles.neutral.cuckoo.CuckooPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public class RefactorGameTest implements FabricGameTest {
    @GameTest(template = EMPTY_STRUCTURE)
    public void directConfirmationVeto(GameTestHelper helper) throws IOException {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var areas = AreasWorldComponent.KEY.get(world);
        var previous = new AreasWorldComponent(world);
        previous.copyMapFrom(areas);
        var mode = new SREMurderGameMode(SRE.id("direct_probe"), 100, 0);
        var path = world.getServer().getWorldPath(LevelResource.ROOT).resolve("train_maps/direct_probe.json");
        Files.createDirectories(path.getParent());
        Files.writeString(path, "{\"noReset\":true}");
        var checking = new AtomicBoolean(true);
        var events = new ArrayList<String>();
        GameLifecycleEvents.ALLOW_START.register((level, confirmation) -> {
            if (!checking.get()) return true;
            events.add("allow:" + confirmation);
            return !confirmation;
        });
        GameLifecycleEvents.START_CONFIRMED.register((level, success) -> {
            if (checking.get()) events.add("confirmed:" + success);
        });
        try {
            areas.mapName = "direct_probe";
            GameUtils.startGame(world, mode, 100);
            checking.set(false);
            SRE.LOGGER.info("[A05] start={} active={} queue={} events={}", GameUtils.isStartingGame,
                    GameLifecycleManager.current() != null, GameUtils.serverTaskQueue.size(), events);
            helper.assertTrue(!GameUtils.isStartingGame && GameLifecycleManager.current() == null
                    && game.getGameStatus() == GameStatus.INACTIVE && GameUtils.serverTaskQueue.isEmpty()
                    && events.equals(List.of("allow:false", "allow:true", "confirmed:false")), "Stale direct start " + events);
            GameUtils.startGame(world, mode, 100);
            helper.assertTrue(game.getGameStatus() == GameStatus.STARTING, "Could not retry direct start");
        } finally {
            checking.set(false);
            GameUtils.stopGame(world);
            areas.copyMapFrom(previous);
            Files.deleteIfExists(path);
        }
        helper.succeed();
    }

    private static SREMurderGameMode using(SRERole role) {
        return new SREMurderGameMode(SRE.id("victory_probe"), 100, 1) {
            @Override public void beforeInitializeGame(ServerLevel level, SREGameWorldComponent game, List<ServerPlayer> players) {}
            @Override public void initializeGame(ServerLevel level, SREGameWorldComponent game, List<ServerPlayer> players) {
                game.addRole(players.getFirst(), role, false);
            }
        };
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "disconnect_session")
    public void disconnectRunsOnServerAndCannotFollowPlayerToNextRound(GameTestHelper helper) {
        var world = helper.getLevel();
        var server = world.getServer();
        var game = SREGameWorldComponent.KEY.get(world);
        var previous = game.gameMode;
        var mode = using(io.wifi.starrailexpress.api.TMMRoles.CIVILIAN);
        var runs = new java.util.concurrent.atomic.AtomicInteger();
        var wrongThread = new AtomicBoolean();
        try (var player = new LifecycleGameTest.TestPlayer(world, "disconnect_test")) {
            net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.Disconnect cleanup = (handler, owner) -> {
                if (!server.isSameThread()) wrongThread.set(true);
                runs.incrementAndGet();
            };
            var releases = new java.util.concurrent.atomic.AtomicInteger();
            GameUtils.setForcedReadyPlayers(List.of(player.getUUID()));
            GameUtils.trueStartGame(world, mode, 100);
            GameUtils.initializeGame(world);
            var done = new AtomicBoolean();
            Runnable fromNetwork = () -> {
                ServerDisconnect.dispatch(ServerDisconnect.Scope.ROUND, player.connection, server, cleanup);
                ServerDisconnect.dispatch(ServerDisconnect.Scope.CONNECTION, player.connection, server,
                        (handler, owner) -> releases.incrementAndGet());
                server.execute(() -> done.set(true));
            };
            java.util.concurrent.CompletableFuture.runAsync(fromNetwork).join();
            helper.assertTrue(runs.get() == 0, "Disconnect cleanup ran on the caller thread");
            server.managedBlock(done::get);
            helper.assertTrue(runs.get() == 1 && !wrongThread.get(), "Missing server-thread cleanup");
            done.set(false);
            java.util.concurrent.CompletableFuture.runAsync(fromNetwork).join();
            GameUtils.finalizeGame(world);
            GameUtils.setForcedReadyPlayers(List.of(player.getUUID()));
            GameUtils.trueStartGame(world, mode, 100);
            GameUtils.initializeGame(world);
            server.managedBlock(done::get);
            helper.assertTrue(game.getGameStatus() == GameStatus.ACTIVE && runs.get() == 1 && releases.get() == 2,
                    "Stale disconnect affected the next game or leaked connection state");
            ServerDisconnect.dispatch(ServerDisconnect.Scope.ROUND, player.connection, server, cleanup);
            helper.assertTrue(runs.get() == 2, "Already on server thread, cleanup should be synchronous");
            GameUtils.finalizeGame(world);
        } finally {
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            game.gameMode = previous;
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "disconnect_identity")
    public void disconnectChecksHandlerLoginAndServerGeneration(GameTestHelper helper) {
        var world = helper.getLevel();
        var server = world.getServer();
        var events = new ArrayList<ServerDisconnect.Scope>();
        var complete = new AtomicBoolean();
        try (var player = new LifecycleGameTest.TestPlayer(world, "disconnect_id")) {
            var handler = player.connection;
            Runnable enqueue = () -> {
                complete.set(false);
                java.util.concurrent.CompletableFuture.runAsync(() -> {
                    for (var scope : ServerDisconnect.Scope.values()) {
                        ServerDisconnect.dispatch(scope, handler, server, (leaving, owner) -> events.add(scope));
                    }
                    server.execute(() -> complete.set(true));
                }).join();
            };
            enqueue.run();
            player.connection = null;
            try {
                server.managedBlock(complete::get);
                helper.assertTrue(events.equals(List.of(ServerDisconnect.Scope.HANDLER)), "Handler identity ignored");
            } finally {
                player.connection = handler;
            }
            events.clear();
            enqueue.run();
            GameLifecycleManager.invalidateServerTasks();
            server.managedBlock(complete::get);
            helper.assertTrue(events.isEmpty(), "Cleanup crossed a server reset");
            enqueue.run();
            var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false);
            server.getPlayerList().remove(player);
            server.managedBlock(complete::get);
            helper.assertTrue(events.equals(List.of(ServerDisconnect.Scope.values())), "Late removal leaked resources");
            events.clear();
            enqueue.run();
            try (var replacement = new LifecycleGameTest.TestPlayer(world, cookie)) {
                server.managedBlock(complete::get);
                helper.assertTrue(server.getPlayerList().getPlayer(player.getUUID()) == replacement
                        && events.equals(List.of(ServerDisconnect.Scope.HANDLER)), "Stale cleanup affected new login");
            }
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void repeatedNativeStartsAfterFailure(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previous = game.gameMode;
        var mode = using(ModRoles.SINGER);
        var failure = new IllegalStateException("injected confirmation failure");
        var checking = new AtomicBoolean(true);
        var failures = new java.util.concurrent.atomic.AtomicInteger();
        GameLifecycleEvents.ALLOW_START.register((level, confirmation) -> {
            if (checking.get() && confirmation) throw failure;
            return true;
        });
        GameLifecycleEvents.START_FAILED.register((level, cause) -> {
            if (checking.get() && cause == failure) failures.incrementAndGet();
        });
        try (var player = new LifecycleGameTest.TestPlayer(world, "start_retry")) {
            try {
                GameUtils.trueStartGame(world, mode, 100);
            } catch (RuntimeException actual) {
                if (actual != failure) throw actual;
            }
            checking.set(false);
            helper.assertTrue(failures.get() == 1 && !GameUtils.isStartingGame
                    && GameLifecycleManager.current() == null, "Failed to roll back throwing allow hook");
            for (int attempt = 0; attempt < 10; attempt++) {
                GameUtils.setForcedReadyPlayers(List.of(player.getUUID()));
                GameUtils.trueStartGame(world, mode, 100);
                GameUtils.initializeGame(world);
                helper.assertTrue(game.getGameStatus() == GameStatus.ACTIVE && !GameUtils.isStartingGame, "Start " + attempt);
                GameUtils.finalizeGame(world);
                helper.assertTrue(GameLifecycleManager.current() == null && game.getGameStatus() == GameStatus.INACTIVE,
                        "Leaked native round " + attempt);
            }
        } finally {
            checking.set(false);
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            game.gameMode = previous;
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void cuckooVetoIsFinal(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previous = game.gameMode;
        var mode = using(ModRoles.CUCKOO);
        var events = new ArrayList<String>();
        var checking = new AtomicBoolean();
        GameLifecycleEvents.ALLOW_STOP.register((level, id) -> {
            if (!checking.get()) return true;
            events.add("allow:" + id);
            return id == null;
        });
        try (var player = new LifecycleGameTest.TestPlayer(world, "egg_probe")) {
            GameUtils.setForcedReadyPlayers(List.of(player.getUUID()));
            GameUtils.trueStartGame(world, mode, 100);
            GameUtils.initializeGame(world);
            var role = CuckooPlayerComponent.KEY.get(player);
            role.requiredEggs = 1;
            CuckooEggData.registerEgg(new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, world), player.getUUID());
            var result = SREGameRoundEndComponent.KEY.get(world);
            int before = role.survivingEggs;
            checking.set(true);
            var proposed = CuckooPlayerComponent.victory(world);
            helper.assertTrue(proposed != null && proposed.equals(CuckooPlayerComponent.victory(world))
                    && proposed.equals(CuckooPlayerComponent.victory(world)) && role.survivingEggs == before
                    && proposed.winners().equals(List.of(player.getUUID())) && events.isEmpty()
                    && result.getWinStatus() == GameUtils.WinStatus.NONE, "Cuckoo evaluation mutated the round");
            mode.tickServerGameLoop(world, game);
            checking.set(false);
            SRE.LOGGER.info("[A05] cuckoo={} state={} result={}", events, game.getGameStatus(), result.getWinStatus());
            helper.assertTrue(events.equals(List.of("allow:" + ModRoles.CUCKOO_ID)) && game.getGameStatus() == GameStatus.ACTIVE
                    && result.getWinStatus() == GameUtils.WinStatus.NONE && result.players.isEmpty(), "Bypassed veto " + events);
            mode.tickServerGameLoop(world, game);
            helper.assertTrue(game.getGameStatus() == GameStatus.STOPPING && result.getWinStatus() == GameUtils.WinStatus.CUSTOM
                    && ModRoles.CUCKOO_ID.toString().equals(result.CustomWinnerID), "Wrong custom winner");
            var tag = new net.minecraft.nbt.CompoundTag();
            result.writeToNbt(tag, world.registryAccess());
            var read = new SREGameRoundEndComponent(world);
            read.readFromNbt(tag, world.registryAccess());
            helper.assertTrue(read.CustomWinnerID.equals(proposed.key()) && read.explicitWinners
                    && read.CustomWinnerPlayers.equals(proposed.winners()) && read.didWin(player.getUUID()), "Lost personal winner");
            GameUtils.finalizeGame(world);
        } finally {
            checking.set(false);
            CuckooEggData.reset();
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            game.gameMode = previous;
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void singerLastOffer(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previous = game.gameMode;
        try (var player = new LifecycleGameTest.TestPlayer(world, "disc_probe")) {
            GameUtils.setForcedReadyPlayers(List.of(player.getUUID()));
            GameUtils.trueStartGame(world, using(ModRoles.SINGER), 100);
            GameUtils.initializeGame(world);
            var offers = ShopContent.getShopEntries(ModRoles.SINGER_ID);
            var offer = offers.getLast();
            var singer = SingerPlayerComponent.KEY.get(player);
            singer.init();
            boolean accepted = offer.onBuy(player);
            SRE.LOGGER.info("[A05] offers={} price={} accepted={} disc={}", offers.size(), offer.price(), accepted, singer.musicType);
            helper.assertTrue(offer.price() == 500 && accepted && singer.musicType == 5, "Last offer ran disc " + singer.musicType);
            GameUtils.finalizeGame(world);
        } finally {
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            game.gameMode = previous;
        }
        helper.succeed();
    }
}
