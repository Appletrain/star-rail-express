package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.game.LifecycleGameTest.TestPlayer;
import io.wifi.starrailexpress.game.modes.SREGamblerGameMode;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.stats.PlayerStatsManager;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.harpymodloader.events.ModifierAssigned;
import org.agmas.harpymodloader.events.OnGamePlayerRolesConfirm;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.game.roles.neutral.gambler.GamblerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class InitializationGameTest implements FabricGameTest {
    @GameTest(template = EMPTY_STRUCTURE)
    public void gamblerKeepsAssignmentAndDrawsOnStart(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previousMode = game.gameMode;
        var mode = new SREGamblerGameMode(SRE.id("gambler_probe")) {
            @Override public void beforeInitializeGame(ServerLevel level, SREGameWorldComponent state,
                    List<ServerPlayer> players) {}
        };
        try (var first = new TestPlayer(world, "draw_first"); var second = new TestPlayer(world, "draw_second")) {
            var roster = List.of(first.getUUID(), second.getUUID());
            var assignments = new AtomicInteger();
            var initialInterval = new AtomicInteger();
            ModdedRoleAssigned.EVENT.register((player, role) -> {
                if (role != ModRoles.GAMBLER || !roster.contains(player.getUUID())) return;
                assignments.incrementAndGet();
                var slot = GamblerPlayerComponent.KEY.getNullable(player);
                initialInterval.set(slot.drawInterval);
                slot.roleDrawTimer = 17;
            });
            GameUtils.setForcedReadyPlayers(roster);
            GameUtils.trueStartGame(world, mode, 100);
            GameUtils.initializeGame(world);
            helper.assertTrue(game.getGameStatus() == GameStatus.ACTIVE && assignments.get() == 2
                            && game.isRole(first, ModRoles.GAMBLER) && game.isRole(second, ModRoles.GAMBLER),
                    "Expected all players to start as gambler");
            var gambler = first;
            var component = GamblerPlayerComponent.KEY.getNullable(gambler);
            helper.assertTrue(component != null, "Expected gambler component");
            helper.assertTrue(component.roleDrawTimer == 17 && initialInterval.get() == 300 && component.drawInterval == 300,
                    "Gambler state reset after assignment or incorrect interval: " + component.roleDrawTimer + "/" + initialInterval);
            helper.assertTrue(component.availableRoles.size() == 1 && component.availableRoles.contains(component.selectedRole),
                    "Expected exactly one opening draw");
            component.serverTick();
            helper.assertTrue(component.roleDrawTimer == 18 && component.availableRoles.size() == 1, "Duplicate first draw");
            game.addRole(first, TMMRoles.CIVILIAN, false);
            helper.assertTrue(mode.allowGameEnd(world, GameUtils.WinStatus.PASSENGERS, false, game) == GameUtils.WinStatus.NONE,
                    "Expected PASSENGERS win to be blocked while another gambler is still unawakened");
            GameUtils.finalizeGame(world);
            game.gameMode = previousMode;
            game.addRole(gambler, ModRoles.GAMBLER, false);
            ModdedRoleAssigned.EVENT.invoker().assignModdedRole(gambler, ModRoles.GAMBLER);
            helper.assertTrue(initialInterval.get() == 2400, "Gambler mode leaked into regular assignment");
        } finally {
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            game.clearRoleMap();
            game.gameMode = previousMode;
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void specialModesStopAfterFirstAssignment(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previousMode = game.gameMode;
        try (var first = new TestPlayer(world, "abort_first"); var second = new TestPlayer(world, "abort_second")) {
            var roster = List.of(first.getUUID(), second.getUUID());
            var assignments = new AtomicInteger();
            ModdedRoleAssigned.EVENT.register((player, role) -> {
                if (roster.contains(player.getUUID()) && assignments.incrementAndGet() == 1) {
                    GameUtils.stopGame(player.serverLevel());
                }
            });
            for (var mode : List.of(SREGameModes.TNT_TAG, SREGameModes.SUPER_LOOSE_END,
                    SREGameModes.EVIL_WAR, SREGameModes.GAMBLER)) {
                assignments.set(0);
                GameUtils.setForcedReadyPlayers(roster);
                GameUtils.trueStartGame(world, mode, 100);
                helper.assertTrue(game.getGameStatus() == GameStatus.STARTING, "Start rejected: " + mode.identifier);
                mode.initializeGame(world, game, List.of(first, second));
                helper.assertTrue(assignments.get() == 1 && game.getGameStatus() == GameStatus.INACTIVE
                        && game.getRoles().isEmpty(), "Stale assignment in " + mode.identifier);
            }
        } finally {
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            game.gameMode = previousMode;
        }
        helper.succeed();
    }

    private enum RestartAt { CONFIRM, ROLE, MODIFIER }

    @GameTest(template = EMPTY_STRUCTURE)
    public void restartDuringConfirmation(GameTestHelper helper) { restart(helper, RestartAt.CONFIRM); }

    @GameTest(template = EMPTY_STRUCTURE)
    public void restartDuringRoleAssignment(GameTestHelper helper) { restart(helper, RestartAt.ROLE); }

    @GameTest(template = EMPTY_STRUCTURE)
    public void restartDuringModifierAssignment(GameTestHelper helper) { restart(helper, RestartAt.MODIFIER); }

    private static void restart(GameTestHelper helper, RestartAt point) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previousMode = game.gameMode;
        var modifiers = WorldModifierComponent.KEY.get(world);
        var previousModifiers = List.copyOf(HMLModifiers.MODIFIERS);
        var probe = new SREModifier(SRE.id("restart_probe"), 0, null, null, false, false);
        var restarted = new AtomicBoolean();
        var roles = new AtomicInteger();
        var assignedModifiers = new AtomicInteger();
        var staleListeners = new AtomicInteger();
        var mode = new SREMurderGameMode(SRE.id("restart_probe"), 100, 2) {
            @Override public void beforeInitializeGame(ServerLevel level, SREGameWorldComponent state,
                    List<ServerPlayer> players) {}

            @Override public void initializeGame(ServerLevel level, SREGameWorldComponent state, List<ServerPlayer> players) {
                if (!restarted.get()) {
                    for (var player : players) {
                        Harpymodloader.addToForcedRoles(TMMRoles.CIVILIAN, player);
                        Harpymodloader.addToForcedModifiers(probe, player);
                    }
                    assignRole(level, state, players);
                    return;
                }
                WorldModifierComponent.KEY.get(level).getModifiers().clear();
                for (var player : players) state.addRole(player, TMMRoles.VIGILANTE, false);
                Harpymodloader.addToForcedRoles(TMMRoles.VIGILANTE, players.getFirst());
            }
        };
        try (var first = new TestPlayer(world, "restart_first"); var second = new TestPlayer(world, "restart_second")) {
            HMLModifiers.MODIFIERS.clear();
            HMLModifiers.MODIFIERS.add(probe);
            var roster = List.of(first.getUUID(), second.getUUID());
            Runnable restart = () -> {
                if (!restarted.compareAndSet(false, true)) return;
                GameUtils.stopGame(world);
                GameUtils.setForcedReadyPlayers(roster);
                GameUtils.trueStartGame(world, mode, 100);
                GameUtils.initializeGame(world);
            };
            OnGamePlayerRolesConfirm.EVENT.register((level, assignments) -> {
                if (point == RestartAt.CONFIRM && assignments.keySet().stream()
                        .anyMatch(player -> roster.contains(player.getUUID()))) restart.run();
            });
            OnGamePlayerRolesConfirm.EVENT.register((level, assignments) -> {
                if (restarted.get() && assignments.keySet().stream()
                        .anyMatch(player -> roster.contains(player.getUUID()))) staleListeners.incrementAndGet();
            });
            ModdedRoleAssigned.EVENT.register((player, role) -> {
                if (!roster.contains(player.getUUID())) return;
                roles.incrementAndGet();
                if (point == RestartAt.ROLE) restart.run();
            });
            ModdedRoleAssigned.EVENT.register((player, role) -> {
                if (restarted.get() && roster.contains(player.getUUID())) staleListeners.incrementAndGet();
            });
            ModifierAssigned.EVENT.register((player, modifier) -> {
                if (modifier != probe) return;
                assignedModifiers.incrementAndGet();
                if (point == RestartAt.MODIFIER) restart.run();
            });
            ModifierAssigned.EVENT.register((player, modifier) -> {
                if (restarted.get() && modifier == probe) staleListeners.incrementAndGet();
            });
            GameUtils.setForcedReadyPlayers(roster);
            GameUtils.trueStartGame(world, mode, 100);
            GameUtils.initializeGame(world);
            helper.assertTrue(restarted.get() && game.getGameStatus() == GameStatus.ACTIVE
                    && game.getGameMode() == mode, "Replacement round did not start");
            int expectedRoles = switch (point) {
                case CONFIRM -> 0;
                case ROLE -> 1;
                case MODIFIER -> 2;
            };
            helper.assertTrue(roles.get() == expectedRoles && assignedModifiers.get() == (point == RestartAt.MODIFIER ? 1 : 0),
                    "Stale callbacks: roles=" + roles + ", modifiers=" + assignedModifiers);
            helper.assertTrue(staleListeners.get() == 0, "Old event continued into new round: " + staleListeners);
            helper.assertTrue(game.isRole(first, TMMRoles.VIGILANTE) && game.isRole(second, TMMRoles.VIGILANTE)
                    && modifiers.getModifiers().isEmpty() && Harpymodloader.FORCED_MODDED_ROLE_FLIP.containsValue(TMMRoles.VIGILANTE),
                    "Old assignment overwrote replacement state");
        } finally {
            HMLModifiers.MODIFIERS.clear();
            HMLModifiers.MODIFIERS.addAll(previousModifiers);
            Harpymodloader.FORCED_MODDED_ROLE.clear();
            Harpymodloader.FORCED_MODDED_ROLE_FLIP.clear();
            Harpymodloader.FORCED_MODDED_MODIFIER.clear();
            modifiers.getModifiers().clear();
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            game.gameMode = previousMode;
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "late_start_failure")
    public void lateStartupFailureDoesNotCountTheRound(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previous = game.gameMode;
        var failure = new IllegalStateException("Late start callback failed");
        var mode = new SREMurderGameMode(SRE.id("late_failure"), 100, 1) {
            @Override public void initializeGame(ServerLevel level, SREGameWorldComponent state,
                    List<ServerPlayer> players) {
                state.addRole(players.getFirst(), TMMRoles.CIVILIAN, false);
            }

            @Override public void gameStarted(ServerLevel level, SREGameWorldComponent state,
                    java.util.ArrayList<ServerPlayer> players) {
                throw failure;
            }
        };
        try (var player = new TestPlayer(world, "late_failure")) {
            var stats = PlayerStatsManager.get(player);
            var role = stats.getOrCreateRoleStats(TMMRoles.CIVILIAN.identifier());
            int games = stats.getTotalGamesPlayed(), civilians = stats.getTotalCivilianGames();
            int times = role.getTimesPlayed();
            GameUtils.setForcedReadyPlayers(List.of(player.getUUID()));
            GameUtils.trueStartGame(world, mode, 100);
            try {
                GameUtils.initializeGame(world);
                helper.fail("Expected failure in gameStarted");
            } catch (IllegalStateException actual) {
                helper.assertTrue(actual == failure, "Unexpected initialization error");
            }
            helper.assertTrue(game.getGameStatus() == GameStatus.INACTIVE && GameLifecycleManager.current() == null,
                    "Late failure did not release the round");
            helper.assertTrue(stats.getTotalGamesPlayed() == games && stats.getTotalCivilianGames() == civilians
                    && role.getTimesPlayed() == times, "Failed startup changed match, faction or role totals");
        } finally {
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            game.gameMode = previous;
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void rollbackSurvivesModeCleanupFailure(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var timer = SREGameTimeComponent.KEY.get(world);
        var previousMode = game.gameMode;
        int previousTime = timer.getResetTime();
        var failure = new IllegalStateException("Initialization failure");
        var cleanupFailure = new IllegalStateException("Reset failure");
        var mode = new SREMurderGameMode(SRE.id("broken_reset"), 100, 1) {
            @Override public void beforeInitializeGame(ServerLevel level, SREGameWorldComponent state,
                    List<ServerPlayer> players) {
                var player = players.getFirst();
                state.addRole(player, TMMRoles.CIVILIAN, false);
                state.looseEndWinner = player.getUUID();
                SREGameRoundEndComponent.KEY.get(level).setPlayerWin(player.getUUID(), true);
                throw failure;
            }

            @Override public void resetServerState() { throw cleanupFailure; }
        };
        try (var player = new TestPlayer(world, "broken_reset")) {
            player.setGameMode(GameType.SURVIVAL);
            var roster = List.of(player.getUUID());
            GameUtils.setForcedReadyPlayers(roster);
            GameUtils.trueStartGame(world, mode, 123);
            try {
                GameUtils.initializeGame(world);
                helper.fail("Expected initialization failure");
            } catch (IllegalStateException actual) {
                helper.assertTrue(actual == failure && actual.getSuppressed().length == 1
                        && actual.getSuppressed()[0] == cleanupFailure, "Initialization failure was lost");
            }
            helper.assertTrue(game.getGameStatus() == GameStatus.INACTIVE && GameLifecycleManager.current() == null
                    && !GameUtils.isStartingGame && !GameUtils.isGameStarted && GameUtils.forcedReadyPlayers() == null
                    && game.gameMode == previousMode && timer.getResetTime() == previousTime, "Round still partially started");
            helper.assertTrue(game.getRoles().isEmpty() && game.getStartingPlayerCount() == 0 && game.getFade() == 0
                    && game.looseEndWinner == null && SREGameRoundEndComponent.KEY.get(world).players.isEmpty()
                    && player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "Residual player or result state");
            GameUtils.setForcedReadyPlayers(roster);
            GameUtils.trueStartGame(world, new SREMurderGameMode(SRE.id("retry"), 100, 1), 124);
            helper.assertTrue(game.getGameStatus() == GameStatus.STARTING, "Retry blocked");
            GameUtils.stopGame(world);
        } finally {
            game.gameMode = previousMode;
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
        }
        helper.succeed();
    }
}
