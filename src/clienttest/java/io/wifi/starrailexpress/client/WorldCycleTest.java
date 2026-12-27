package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.role.RoleSeats;
import io.wifi.starrailexpress.contract.client.PlayerSeat;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import org.agmas.noellesroles.client.widget.BodymakerDeathReasonWidget;
import org.agmas.noellesroles.client.widget.MorphlingPlayerWidget;
import io.wifi.starrailexpress.api.replay.GameReplayManager;
import io.wifi.starrailexpress.api.replay.board.ReplayBoardSavedData;
import io.wifi.starrailexpress.api.replay.board.ReplayBoardService;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.gui.RoundTextRenderer;
import io.wifi.starrailexpress.content.vote.VoteManager;
import io.wifi.starrailexpress.content.vote.VoteOption;
import io.wifi.starrailexpress.content.vote.client.ClientVoteCache;
import io.wifi.starrailexpress.content.vote.client.VoteScreen;
import io.wifi.starrailexpress.game.data.MapConfig;
import io.wifi.starrailexpress.game.data.ServerMapConfig;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.util.Scheduler;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class WorldCycleTest implements ClientModInitializer {
    private enum Step { OPEN, JOIN, BUGFIX, VOTE, RESULT, PAUSED, RESUMED, ENDED, LEAVE, TITLE, DONE }

    private final List<String> maps = List.of("alpha", "beta", "alpha");
    private final String prefix = "cycle_" + UUID.randomUUID() + "_";
    private final UUID replayMarker = UUID.randomUUID();
    private final AtomicInteger callbacks = new AtomicInteger();
    private final SREMurderGameMode addon = new SREMurderGameMode(SRE.id("cycle_probe"));
    private final Path report = Path.of("world-cycle.txt");
    private Step step;
    private int visit;
    private long deadline;
    private CompletableFuture<Void> serverCheck;
    private Scheduler.ScheduledTask delayed;
    private BugfixClientTest bugfixClientTest;

    @Override public void onInitializeClient() {
        SREGameModes.registerGameMode(addon);
        advance(Step.OPEN);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            try {
                tick(client);
            } catch (Exception | AssertionError failure) {
                SRE.LOGGER.error("World cycle failed at visit {} in {}", visit, step, failure);
                write(report, "FAILED: " + visit + " " + step + ": " + failure);
                step = Step.DONE;
                client.stop();
            }
        });
    }

    private void advance(Step next) {
        step = next;
        deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(90);
        SRE.LOGGER.info("World cycle {}: {}", visit, step);
    }

    private static void verifySeats(Minecraft client) {
        var player = client.player;
        var screen = new LimitedInventoryScreen(player);
        var item = net.minecraft.world.item.Items.PAPER.getDefaultInstance();
        var button = new BodymakerDeathReasonWidget(screen, 0, 0, item, "starrailexpress:knife", player.getUUID());
        button.active = false;
        check(RoleSeats.kind(button) == PlayerSeat.Kind.DEATH_REASON
                && RoleSeats.inspect(button, player, id -> false) instanceof PlayerSeat.Plaque plaque
                && plaque.dimmed() && plaque.icon() == item && plaque.reason() != null
                && plaque.name().equals(Component.translatable("death_reason.starrailexpress.knife").getString()),
                "Death reason projection changed");
        var info = client.getConnection().getPlayerInfo(player.getUUID());
        var target = new MorphlingPlayerWidget(screen, 0, 0, info);
        check(RoleSeats.kind(target) == PlayerSeat.Kind.PLAYER
                && RoleSeats.inspect(target, player, id -> false) instanceof PlayerSeat.Target view
                && view.info() == info && !view.selected() && !view.marked() && view.cooldownSeconds() == 0,
                "Target projection changed");
        check(RoleSeats.kind(screen) == PlayerSeat.Kind.UNKNOWN
                && RoleSeats.inspect(target, null, id -> false) == null, "Unexpected seat without an owner");
        SRE.LOGGER.info("Verified player, death reason and unknown seat projections");
    }

    private void tick(Minecraft client) {
        if (step == Step.DONE) return;
        check(System.nanoTime() < deadline, "Timed out in " + step + ", screen=" + client.screen);
        if (serverCheck != null) {
            if (!serverCheck.isDone()) return;
            serverCheck.join();
            serverCheck = null;
        }
        String map = maps.get(visit);
        switch (step) {
            case OPEN -> {
                if (!client.isGameLoadFinished() || client.getOverlay() != null) return;
                advance(Step.JOIN);
                open(client, map);
            }
            case JOIN -> {
                if (client.level == null || client.player == null || client.screen != null) return;
                if (MapConfig.getInstance().getMapById(map) == null) return;
                check(MapConfig.getInstance().getMaps().size() == 1, "Unexpected client map list");
                var server = client.getSingleplayerServer();
                check(RoundTextRenderer.lastRole.isEmpty() && SREGameWorldComponent.KEY.get(client.level).getRoles().isEmpty(),
                        "Previous role view on join");
                verifySeats(client);
                if (visit == 0) {
                    MapHelperClientTest.run(client);
                    bugfixClientTest = new BugfixClientTest();
                    advance(Step.BUGFIX);
                    return;
                }
                serverCheck = server.submit(() -> startVote(server, map));
                advance(Step.VOTE);
            }
            case BUGFIX -> {
                if (!bugfixClientTest.tick(client)) return;
                var server = client.getSingleplayerServer();
                serverCheck = server.submit(() -> startVote(server, map));
                advance(Step.VOTE);
            }
            case VOTE -> {
                if (!(client.screen instanceof VoteScreen screen)) return;
                check(ClientVoteCache.getTitle().getString().equals(map), "Wrong vote title");
                check(!ClientVoteCache.hasVoted(), "Previous connection already voted in " + map);
                var ballot = VoteScreen.solveBallotLayout(screen.width, screen.height);
                check(screen.mouseClicked(ballot.viewport().x() + ballot.cardW() / 2.0,
                        ballot.viewport().y() + ballot.cardH() / 2.0, 0) && ClientVoteCache.hasVoted(), "Vote failed");
                advance(Step.RESULT);
            }
            case RESULT -> {
                if (ClientVoteCache.getTotalVotes() != 1) return;
                var server = client.getSingleplayerServer();
                serverCheck = server.submit(() -> {
                    var vote = VoteManager.getCurrentSession();
                    check(vote != null && vote.getTotalVotes() == 1, "Vote was not recorded");
                    delayed = Scheduler.schedule(callbacks::incrementAndGet, 1200);
                    if (visit == 0) {
                        var world = server.overworld();
                        var game = SREGameWorldComponent.KEY.get(world);
                        game.gameMode = SREGameModes.ROLE_ROTATION;
                        game.addRole(world.players().getFirst(), TMMRoles.KILLER, false);
                        game.setStartingPlayerCount(9);
                        game.setGameStatus(SREGameWorldComponent.GameStatus.STARTING);
                        SREGameTimeComponent.KEY.get(world).setTime(789);
                    }
                    if (visit == 2) check(VoteManager.pauseCurrentVote(), "Pause failed");
                });
                advance(visit == 2 ? Step.PAUSED : Step.LEAVE);
            }
            case PAUSED -> {
                if (ClientVoteCache.getRemainingSeconds() != -1) return;
                check(ClientVoteCache.hasVoted(), "Pause lost the ballot");
                serverCheck = client.getSingleplayerServer().submit(() -> check(VoteManager.resumeCurrentVote(), "Resume failed"));
                advance(Step.RESUMED);
            }
            case RESUMED -> {
                if (ClientVoteCache.getRemainingSeconds() <= 0) return;
                check(ClientVoteCache.hasVoted() && ClientVoteCache.getSelectedIndices().contains(0)
                        && ClientVoteCache.getOptions().size() == 1, "Resume lost the ballot");
                serverCheck = client.getSingleplayerServer().submit(VoteManager::stopCurrentVote);
                advance(Step.ENDED);
            }
            case ENDED -> {
                if (ClientVoteCache.isActive()) return;
                checkEmptyVote();
                advance(Step.LEAVE);
            }
            case LEAVE -> {
                client.level.disconnect();
                client.disconnect(new TitleScreen());
                advance(Step.TITLE);
            }
            case TITLE -> {
                check(client.level == null && client.getConnection() == null, "Client still connected");
                check(SRE.SERVER == null && SRE.GAME == null, "Server references survived disconnect");
                check(delayed.tick() && callbacks.get() == (visit == 2 ? 1 : 0), "Wrong task or vote callback count");
                check(GameReplayManager.playerNames.isEmpty(), "Replay names survived disconnect");
                check(RoundTextRenderer.lastRole.isEmpty(), "Result HUD survived disconnect");
                check(!hasAnimations(), "Replay animations survived disconnect");
                check(ServerMapConfig.cache_maps.isEmpty(), "Vote candidates survived disconnect");
                check(MapConfig.getInstance().getMapById(map) == null, "Previous map visible on title screen");
                checkEmptyVote();
                if (++visit == maps.size()) {
                    advance(Step.DONE);
                    write(report, "PASS");
                    client.stop();
                } else {
                    advance(Step.OPEN);
                }
            }
        }
    }

    private static void checkEmptyVote() {
        check(!ClientVoteCache.isActive() && !ClientVoteCache.hasVoted() && ClientVoteCache.getSelectedIndices().isEmpty()
                && ClientVoteCache.getOptions().isEmpty() && ClientVoteCache.getResults().isEmpty()
                && ClientVoteCache.getTitle().getString().isEmpty() && ClientVoteCache.getTotalVotes() == 0,
                "Client retained the previous ballot");
    }

    private void open(Minecraft client, String map) {
        client.options.pauseOnLostFocus = false;
        client.options.renderDistance().set(3);
        client.options.simulationDistance().set(5);
        String name = prefix + map;
        var flows = client.createWorldOpenFlows();
        if (visit == 2) {
            flows.openWorld(name, () -> { throw new AssertionError("Could not reopen " + name); });
            return;
        }
        var config = new MapConfig();
        config.maps = List.of(new MapConfig.MapEntry(map, map, map, "0xFFFFFFFF", 10));
        Path directory = client.getLevelSource().getLevelPath(name);
        check(!Files.exists(directory), "Refusing to overwrite a save");
        write(directory.resolve("train_vote_maps.json"), MapConfig.gson.toJson(config));
        var settings = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT);
        flows.createFreshLevel(name, settings, new WorldOptions(123, false, false),
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT)
                        .createWorldDimensions(), new TitleScreen());
    }

    private void startVote(MinecraftServer server, String map) {
        check(SRE.SERVER == server && SREGameModes.GAME_MODES.get(SRE.id("cycle_probe")) == addon, "Server or mode lost");
        check(!GameReplayManager.playerNames.containsKey(replayMarker), "Stale replay player");
        SRE.REPLAY_MANAGER.recordPlayerName(replayMarker, map);
        var level = server.overworld();
        var game = SREGameWorldComponent.KEY.get(level);
        check(game.getGameStatus() == SREGameWorldComponent.GameStatus.INACTIVE && game.getStartingPlayerCount() == 0
                && game.getRoles().isEmpty() && SREGameTimeComponent.KEY.get(level).getTime() != 789, "Unfinished round restored");
        if (visit == 2) check(game.getGameMode() == SREGameModes.ROLE_ROTATION && !game.getGameMode().isRoleSelectionPending(),
                "Interrupted draft mode lost its identity or retained runtime state");
        var boards = ReplayBoardSavedData.get(level);
        check(visit == 2 ? boards.getScreen(map).isPresent() : boards.screens().isEmpty(), "Wrong saved boards");
        if (visit != 2) {
            ReplayBoardService.createScreen(level, map, level.players().getFirst().blockPosition().above(3),
                    6, 4, Direction.NORTH);
        }
        check(!ReplayBoardService.show(level, map, SRE.REPLAY_MANAGER), "Unfinished replay reached board");
        SRE.REPLAY_MANAGER.finalizeReplay(io.wifi.starrailexpress.game.GameUtils.WinStatus.NONE,
                io.wifi.starrailexpress.cca.SREGameRoundEndComponent.KEY.get(level), true);
        check(ReplayBoardService.show(level, map, SRE.REPLAY_MANAGER) && hasAnimations(), "Board did not start");
        var options = ServerMapConfig.getInstance(server).getRandomMaps(-1);
        check(options.size() == 1 && options.getFirst().id.equals(map), "Unexpected server map list");
        check(VoteManager.getCurrentSession() == null && callbacks.get() == 0, "Stale vote or task");
        var vote = VoteManager.builder(Component.literal(map)).duration(2400).showResults(true)
                .addOption(VoteOption.text(Component.literal(map), map)).allowReVote(false)
                .callback(result -> callbacks.incrementAndGet()).start();
        check(vote != null, "Vote was rejected");
    }

    private static boolean hasAnimations() {
        try {
            var field = ReplayBoardService.class.getDeclaredField("ACTIVE_ANIMATIONS");
            field.setAccessible(true);
            return !((Map<?, ?>) field.get(null)).isEmpty();
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    private static void write(Path path, String text) {
        try {
            Files.createDirectories(path.toAbsolutePath().getParent());
            Files.writeString(path, text);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
