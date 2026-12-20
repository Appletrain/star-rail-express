package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.contract.match.GameLifecycleEvents;
import io.wifi.starrailexpress.game.ServerTaskInfoClasses.SchedulerTask;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.util.Scheduler;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class StartOwnershipGameTest implements FabricGameTest {
    @GameTest(template = EMPTY_STRUCTURE)
    public void lateTimeoutDoesNotTakeNewRequest(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var mode = new SREMurderGameMode(SRE.id("audit_timeout"), 100, 0);
        var resolutions = new ArrayList<UUID>();
        var counting = new AtomicBoolean(true);
        GameLifecycleEvents.START_RESOLVED.register((level, id, started) -> {
            if (counting.get())
                resolutions.add(id);
        });
        var run = new AtomicInteger();
        var lobby = new SchedulerTask(1, run::incrementAndGet);
        try {
            GameUtils.serverTaskQueue.add(lobby);
            GameUtils.beginStart(world, mode, 100);
            var old = GameLifecycleManager.current();
            helper.assertTrue(
                    GameLifecycleEvents.RESERVE_START.invoker().reserve(world, old.request, false), "Reserve first");
            var cancelled = GameUtils.startConfirmationTask();
            GameUtils.queueResetTask(null, cancelled);
            old.preparingTicks = GameUtils.MAX_PREPARING_TICKS;
            GameUtils.tickResetQueue(world.getServer());
            helper.assertTrue(
                    !GameUtils.isStartingGame && GameLifecycleManager.current() == null, "Timed-out start retained");
            GameUtils.beginStart(world, mode, 100);
            var fresh = GameLifecycleManager.current();
            helper.assertTrue(
                    GameLifecycleEvents.RESERVE_START.invoker().reserve(world, fresh.request, false), "Reserve second");
            var retry = GameUtils.startConfirmationTask();
            GameUtils.queueResetTask(null, retry);
            GameUtils.cancelPendingStart(old, null);
            GameUtils.cancelPendingStart(old, new IllegalStateException("late cancellation"));
            cancelled.onFinished();
            helper.assertTrue(GameUtils.ownsStartTask(retry) && resolutions.equals(List.of(old.request))
                            && GameUtils.isStartingGame,
                    "Late cancellation changed retry");
            for (int i = 0; i < 8; i++) GameUtils.tickResetQueue(world.getServer());
            SRE.LOGGER.info("[B03] timeout_retry={} callbacks={} unrelated={}", game.getGameStatus(),
                    resolutions.size(), run.get());
            helper.assertTrue(game.getGameStatus() == GameStatus.STARTING
                            && resolutions.equals(List.of(old.request, fresh.request)) && run.get() == 1,
                    "Retry did not start exactly once");
        } finally {
            counting.set(false);
            if (game.getGameStatus() != GameStatus.INACTIVE)
                GameUtils.stopGame(world);
            GameUtils.cancelPendingStart(GameLifecycleManager.current(), null);
            GameUtils.serverTaskQueue.remove(lobby);
        }
        helper.succeed();
    }

    private static SREMurderGameMode ordinary(Runnable runnable) {
        return new SREMurderGameMode(SRE.id("audit_failure"), 100, 1) {
            @Override
            public void beforeInitializeGame(ServerLevel world, SREGameWorldComponent game, List<ServerPlayer> roster) {
            }
            @Override
            public void initializeGame(ServerLevel world, SREGameWorldComponent game, List<ServerPlayer> roster) {
                game.addRole(roster.getFirst(), TMMRoles.CIVILIAN, false);
                runnable.run();
            }
        };
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void rollbackWithThrowingDisposer(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previous = game.gameMode;
        var failure = new IllegalStateException("initialization error");
        var secondary = new IllegalStateException("task cleanup error");
        var mode = ordinary(() -> {
            GameUtils.serverAsynTaskLists.add(new SchedulerTask(1, () -> {}) {
                @Override
                public void onCleanup() {
                    throw secondary;
                }
            });
            throw failure;
        });
        try (var actor = new LifecycleGameTest.TestPlayer(world, "audit_rollback")) {
            GameUtils.setForcedReadyPlayers(List.of(actor.getUUID()));
            GameUtils.trueStartGame(world, mode, 100);
            try {
                GameUtils.initializeGame(world);
                helper.fail("Missing initialization failure");
            } catch (IllegalStateException actual) {
                helper.assertTrue(
                        actual == failure && List.of(actual.getSuppressed()).contains(secondary), "Incorrect cause");
            }
            SRE.LOGGER.info("[B03] rollback status={} current={} starting={} previousMode={} roles={}",
                    game.getGameStatus(), GameLifecycleManager.current() != null, GameUtils.isStartingGame,
                    game.gameMode == previous, game.getRoles().size());
            helper.assertTrue(game.getGameStatus() == GameStatus.INACTIVE && GameLifecycleManager.current() == null
                            && !GameUtils.isStartingGame && game.gameMode == previous && game.getRoles().isEmpty(),
                    "Disposer leaked rollback");
            GameUtils.setForcedReadyPlayers(List.of(actor.getUUID()));
            GameUtils.trueStartGame(world, ordinary(() -> {}), 100);
            helper.assertTrue(game.getGameStatus() == GameStatus.STARTING, "Restart blocked");
        } finally {
            if (game.getGameStatus() != GameStatus.INACTIVE)
                GameUtils.finalizeGame(world);
            game.gameMode = previous;
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void previousRoundPlayerCallback(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previous = game.gameMode;
        var mode = ordinary(() -> {});
        var id = UUID.randomUUID();
        var profile = new com.mojang.authlib.GameProfile(id, "audit_clock");
        var first = net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false);
        var second = net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false);
        var calls = new AtomicInteger();
        var lobby = new AtomicInteger();
        var external = Scheduler.schedule(lobby::incrementAndGet, 1);
        Runnable work = () -> {
            var current = world.getServer().getPlayerList().getPlayer(id);
            if (current == null)
                return;
            calls.incrementAndGet();
            var wallet = io.wifi.starrailexpress.cca.SREPlayerShopComponent.KEY.get(current);
            wallet.award(-1, io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory.MODIFIER_EFFECT);
            current.addEffect(
                    new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.LUCK, 60));
        };
        Scheduler.ScheduledTask old;
        SchedulerTask delayed;
        try {
            try (var actor = new LifecycleGameTest.TestPlayer(world, first)) {
                GameUtils.setForcedReadyPlayers(List.of(id));
                GameUtils.trueStartGame(world, mode, 100);
                GameUtils.initializeGame(world);
                old = Scheduler.schedule(work, 1);
                delayed = new SchedulerTask(0, work);
                GameUtils.serverAsynTaskLists.add(delayed);
                GameUtils.finalizeGame(world);
            }
            try (var actor = new LifecycleGameTest.TestPlayer(world, second)) {
                GameUtils.setForcedReadyPlayers(List.of(id));
                GameUtils.trueStartGame(world, mode, 100);
                GameUtils.initializeGame(world);
                var wallet = io.wifi.starrailexpress.cca.SREPlayerShopComponent.KEY.get(actor);
                wallet.initializeBalance(9);
                actor.removeEffect(net.minecraft.world.effect.MobEffects.LUCK);
                old.tick();
                delayed.onFinished();
                external.tick();
                GameUtils.tickServerTasks(world.getServer());
                SRE.LOGGER.info("[B03] stale calls={} wallet={} effect={} lobby={}", calls.get(), wallet.balance,
                        actor.hasEffect(net.minecraft.world.effect.MobEffects.LUCK), lobby.get());
                helper.assertTrue(calls.get() == 0 && wallet.balance == 9
                                && !actor.hasEffect(net.minecraft.world.effect.MobEffects.LUCK) && lobby.get() == 1,
                        "Previous round callback crossed generation");
                var now = Scheduler.schedule(work, 1);
                now.tick();
                SRE.LOGGER.info("[B03] current calls={} wallet={} effect={}", calls.get(), wallet.balance,
                        actor.hasEffect(net.minecraft.world.effect.MobEffects.LUCK));
                helper.assertTrue(calls.get() == 1 && wallet.balance == 8
                                && actor.hasEffect(net.minecraft.world.effect.MobEffects.LUCK),
                        "Current round callback failed");
                GameUtils.finalizeGame(world);
            }
        } finally {
            if (game.getGameStatus() != GameStatus.INACTIVE)
                GameUtils.finalizeGame(world);
            game.gameMode = previous;
        }
        helper.succeed();
    }
}
