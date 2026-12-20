package io.wifi.starrailexpress.game;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREMonitorWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity;
import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity.ActionType;
import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity.ConditionType;
import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity.LogicOperator;
import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity.TriggerAction;
import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity.TriggerCondition;
import io.wifi.starrailexpress.content.item.DisguiseEffectSync;
import io.wifi.starrailexpress.game.LifecycleGameTest.TestPlayer;
import io.wifi.starrailexpress.index.TMMBlocks;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.SyncedEffectTracker;
import org.agmas.noellesroles.init.SyncedPlayerEffectService;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

public final class S3GameplayAndNetworkGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE, batch = "s3_spectator")
    public void spectatorCannotTriggerPassThrough(GameTestHelper helper) {
        ServerLevel world = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockState original = world.getBlockState(pos);
        var clock = SREGameTimeComponent.KEY.get(world);
        int reset = clock.getResetTime(), remaining = clock.getTime();
        try (var player = new TestPlayer(world, "s3_spec")) {
            clock.setResetTime(2000);
            clock.setTime(1500);
            player.setGameMode(GameType.SPECTATOR);
            player.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            var state = TMMBlocks.ENTITY_INTERACTION_BLOCK.defaultBlockState();
            world.setBlock(pos, state, 3);
            var block = (EntityInteractionBlockEntity) world.getBlockEntity(pos);
            var through = new TriggerCondition();
            through.type = ConditionType.PASS_THROUGH;
            var signal = new TriggerAction();
            signal.type = ActionType.OUTPUT_REDSTONE;
            signal.value = 15;
            block.updateFromServer(List.of(through), List.of(signal), 1);
            helper.assertTrue(player.isAlive() && player.isSpectator(), "Expected a live spectator");
            EntityInteractionBlockEntity.tick(world, pos, state, block);
            helper.assertFalse(block.isOutputtingRedstone(), "Spectator must not power redstone");
            player.setGameMode(GameType.ADVENTURE);
            EntityInteractionBlockEntity.tick(world, pos, state, block);
            helper.assertTrue(block.isOutputtingRedstone(), "The same player must trigger in adventure mode");
        } finally {
            world.setBlock(pos, original, 3);
            clock.setResetTime(reset);
            clock.setTime(remaining);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "s3_order")
    public void firstRewardFollowsVanillaSectionReentryOrder(GameTestHelper helper) {
        ServerLevel world = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockState original = world.getBlockState(pos);
        var monitor = SREMonitorWorldComponent.KEY.get(world);
        var clock = SREGameTimeComponent.KEY.get(world);
        int reset = clock.getResetTime(), remaining = clock.getTime();
        try (var p = new TestPlayer(world, "s3_first"); var q = new TestPlayer(world, "s3_second")) {
            clock.setResetTime(2000);
            clock.setTime(1500);
            monitor.reset();
            var state = TMMBlocks.ENTITY_INTERACTION_BLOCK.defaultBlockState();
            world.setBlock(pos, state, 3);
            var block = (EntityInteractionBlockEntity) world.getBlockEntity(pos);
            for (var player : List.of(p, q)) {
                player.setGameMode(GameType.ADVENTURE);
                player.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            }
            p.teleportTo(pos.getX() + 32.5, pos.getY(), pos.getZ() + 0.5);
            p.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            var order = world.getEntitiesOfClass(ServerPlayer.class, new AABB(pos).inflate(100)).stream()
                    .filter(player -> player == p || player == q).toList();
            helper.assertTrue(order.equals(List.of(q, p)), "Reentry must reverse vanilla encounter order");

            // (monitor broken NOR death) AND pass-through. The first action disables the second.
            var broken = new TriggerCondition();
            broken.type = ConditionType.IS_MONITOR_BROKEN;
            broken.logicOperator = LogicOperator.NOR;
            var death = new TriggerCondition();
            death.type = ConditionType.DEATH;
            death.logicOperator = LogicOperator.AND;
            var through = new TriggerCondition();
            through.type = ConditionType.PASS_THROUGH;
            var disable = new TriggerAction();
            disable.type = ActionType.MONITOR_BROKEN;
            var reward = new TriggerAction();
            reward.type = ActionType.COIN_CHANGE;
            reward.value = 10;
            block.updateFromServer(List.of(broken, death, through), List.of(disable, reward), 1);
            int pBefore = SREPlayerShopComponent.KEY.get(p).balance;
            int qBefore = SREPlayerShopComponent.KEY.get(q).balance;
            EntityInteractionBlockEntity.tick(world, pos, state, block);
            helper.assertTrue(SREPlayerShopComponent.KEY.get(q).balance == qBefore + 10
                    && SREPlayerShopComponent.KEY.get(p).balance == pBefore, "Only the vanilla first player should earn coins");
        } finally {
            world.setBlock(pos, original, 3);
            clock.setResetTime(reset);
            clock.setTime(remaining);
            monitor.reset();
        }
        helper.succeed();
    }

    // This test counts every player within 100 blocks. The network test holds two more
    // players in the same test chunk across multiple ticks, in unspecified test order.
    @GameTest(template = EMPTY_STRUCTURE, batch = "s3_interaction_rolls")
    public void interactionBlockSkipsEmptyNarrowsSpatialAndHandlesMidTickExpansion(GameTestHelper helper) {
        ServerLevel world = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockState originalState = world.getBlockState(pos);
        SREGameTimeComponent time = SREGameTimeComponent.KEY.get(world);
        SREMonitorWorldComponent monitor = SREMonitorWorldComponent.KEY.get(world);
        int prevResetTime = time.getResetTime();
        int prevTime = time.getTime();
        try (var p1 = new TestPlayer(world, "s301_p1");
             var p2 = new TestPlayer(world, "s301_p2")) {
            p1.setGameMode(GameType.ADVENTURE);
            p2.setGameMode(GameType.ADVENTURE);
            time.setResetTime(2000);
            time.setTime(1500);
            monitor.reset();

            BlockState blockState = TMMBlocks.ENTITY_INTERACTION_BLOCK.defaultBlockState();
            world.setBlock(pos, blockState, 3);
            var rawBe = world.getBlockEntity(pos);
            helper.assertTrue(rawBe instanceof EntityInteractionBlockEntity, "Expected EntityInteractionBlockEntity");
            EntityInteractionBlockEntity be = (EntityInteractionBlockEntity) rawBe;
            be.setCooldownTicks(40);

            // 1) Empty conditions skip search completely while advancing timerTick & clearing redstone
            EntityInteractionBlockEntity.resetDiagnostics();
            be.setRedstoneOutput(true, 15);
            EntityInteractionBlockEntity.tick(world, pos, blockState, be);
            var dEmpty = EntityInteractionBlockEntity.getDiagnosticsSnapshot();
            helper.assertTrue(dEmpty.skippedPrecheckCount() >= 1 && dEmpty.candidateChecks() == 0,
                    "Empty conditions must skip candidate checks: " + dEmpty);
            helper.assertFalse(be.isOutputtingRedstone(), "Redstone output must reset on tick");

            // 2) [PASS_THROUGH OR IS_MONITOR_BROKEN] with actions [MONITOR_BROKEN, COIN_CHANGE(+10), OUTPUT_REDSTONE(15)]
            // Put p1 in lower chunk section (block pos) and p2 in higher chunk section (+20 X)
            p1.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            p2.teleportTo(pos.getX() + 20.5, pos.getY(), pos.getZ() + 0.5);

            TriggerCondition cPass = new TriggerCondition();
            cPass.type = ConditionType.PASS_THROUGH;
            cPass.logicOperator = LogicOperator.OR;
            TriggerCondition cMonitorBroken = new TriggerCondition();
            cMonitorBroken.type = ConditionType.IS_MONITOR_BROKEN;
            cMonitorBroken.logicOperator = LogicOperator.AND;
            be.addCondition(cPass);
            be.addCondition(cMonitorBroken);

            TriggerAction aMonitorBroken = new TriggerAction();
            aMonitorBroken.type = ActionType.MONITOR_BROKEN;
            TriggerAction aCoin = new TriggerAction();
            aCoin.type = ActionType.COIN_CHANGE;
            aCoin.value = 10.0;
            TriggerAction aRedstone = new TriggerAction();
            aRedstone.type = ActionType.OUTPUT_REDSTONE;
            aRedstone.value = 15.0;
            be.addAction(aMonitorBroken);
            be.addAction(aCoin);
            be.addAction(aRedstone);

            int p1Before = SREPlayerShopComponent.KEY.get(p1).balance;
            int p2Before = SREPlayerShopComponent.KEY.get(p2).balance;

            EntityInteractionBlockEntity.resetDiagnostics();
            EntityInteractionBlockEntity.tick(world, pos, blockState, be);
            var dExpand = EntityInteractionBlockEntity.getDiagnosticsSnapshot();
            helper.assertTrue(dExpand.narrowedSearchCount() == 1, "Initial search must narrow to PASS_THROUGH");
            helper.assertTrue(dExpand.midTickExpansions() == 1,
                    "p1 triggering MONITOR_BROKEN with IS_MONITOR_BROKEN condition must expand mid-tick for p2");
            helper.assertTrue(monitor.isBroken(), "MONITOR_BROKEN action must break monitor");
            helper.assertTrue(be.isOutputtingRedstone(), "OUTPUT_REDSTONE must remain active after trigger");
            helper.assertTrue(SREPlayerShopComponent.KEY.get(p1).balance == p1Before + 10,
                    "p1 must receive +10 coins");
            helper.assertTrue(SREPlayerShopComponent.KEY.get(p2).balance == p2Before + 10,
                    "p2 in higher section must see post-MONITOR_BROKEN environment and receive +10 coins on same tick");

            // Even p2 outside PASS_THROUGH consumes a roll in the original eager AND evaluation.
            var probability = new TriggerCondition();
            probability.type = ConditionType.PROBABILITY;
            probability.value = 50;
            cPass.logicOperator = LogicOperator.AND;
            be.updateFromServer(List.of(cPass, probability), List.of(), 1);
            var nearby = world.getEntitiesOfClass(ServerPlayer.class, new AABB(pos).inflate(100));
            helper.assertTrue(nearby.size() == 2 && nearby.containsAll(List.of(p1, p2)),
                    "Roll test requires exactly the two participating players, got " + nearby.size());
            EntityInteractionBlockEntity.resetDiagnostics();
            EntityInteractionBlockEntity.tick(world, pos, blockState, be);
            var rolls = EntityInteractionBlockEntity.getDiagnosticsSnapshot();
            helper.assertTrue(rolls.candidateChecks() == 2, "Spatial narrowing must not skip random rolls: " + rolls);

            // 3) CLICK_BLOCK (triggerOnce=true): skips without click, triggers once after click, skips thereafter
            monitor.reset();
            be.updateFromServer(List.of(), List.of(aCoin), 1);
            TriggerCondition cClick = new TriggerCondition();
            cClick.type = ConditionType.CLICK_BLOCK;
            cClick.triggerOnce = true;
            be.addCondition(cClick);

            time.setTime(1400); // elapsed = 600
            EntityInteractionBlockEntity.resetDiagnostics();
            EntityInteractionBlockEntity.tick(world, pos, blockState, be);
            helper.assertTrue(EntityInteractionBlockEntity.getDiagnosticsSnapshot().skippedPrecheckCount() == 1,
                    "Unclicked CLICK_BLOCK must skip search");

            int p1ClickBefore = SREPlayerShopComponent.KEY.get(p1).balance;
            be.recordPlayerClick(p1, false);
            time.setTime(1390);
            EntityInteractionBlockEntity.resetDiagnostics();
            EntityInteractionBlockEntity.tick(world, pos, blockState, be);
            helper.assertTrue(EntityInteractionBlockEntity.getDiagnosticsSnapshot().narrowedSearchCount() == 1,
                    "Clicked CLICK_BLOCK must run narrowed range=2 search");
            helper.assertTrue(SREPlayerShopComponent.KEY.get(p1).balance == p1ClickBefore + 10,
                    "CLICK_BLOCK must trigger once on valid right click");

            time.setTime(1380);
            EntityInteractionBlockEntity.resetDiagnostics();
            EntityInteractionBlockEntity.tick(world, pos, blockState, be);
            helper.assertTrue(EntityInteractionBlockEntity.getDiagnosticsSnapshot().skippedPrecheckCount() == 1,
                    "Consumed triggerOnce CLICK_BLOCK must skip search on subsequent tick");
            helper.assertTrue(SREPlayerShopComponent.KEY.get(p1).balance == p1ClickBefore + 10,
                    "triggerOnce CLICK_BLOCK must not re-trigger");

            helper.succeed();
        } finally {
            monitor.reset();
            time.setResetTime(prevResetTime);
            time.setTime(prevTime);
            world.setBlock(pos, originalState != null ? originalState : Blocks.AIR.defaultBlockState(), 3);
        }
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "s3_gameplay_network")
    public void sameTickRoleChangeReflectedImmediatelyInGameWorldComponent(GameTestHelper helper) {
        ServerLevel world = helper.getLevel();
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(world);
        try (var p = new TestPlayer(world, "s303_roleswap")) {
            game.addRole(p, TMMRoles.CIVILIAN, false);
            helper.assertTrue(game.getRole(p) == TMMRoles.CIVILIAN, "Initial role must be CIVILIAN");

            game.addRole(p, TMMRoles.KILLER, false);
            helper.assertTrue(game.getRole(p) == TMMRoles.KILLER, "Same-tick swap to KILLER must reflect immediately");

            game.addRole(p, TMMRoles.VIGILANTE, false);
            helper.assertTrue(game.getRole(p) == TMMRoles.VIGILANTE, "Same-tick swap to VIGILANTE must reflect immediately");

            game.removeRole(p);
            helper.assertTrue(game.getRole(p) == null, "Same-tick removeRole must reflect immediately");
            helper.succeed();
        }
    }

    private static void joinTestChunk(GameTestHelper helper, TestPlayer player) {
        // Embedded players have no remote client to consume spawn chunks. Move into
        // the loaded test structure and send its first batch before checking tracking.
        BlockPos pos = helper.absolutePos(BlockPos.ZERO);
        player.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        var sender = player.connection.chunkSender;
        player.channel.pipeline().addLast(new ChannelOutboundHandlerAdapter() {
            @Override
            public void write(ChannelHandlerContext ctx, Object packet, ChannelPromise promise) throws Exception {
                if (packet instanceof net.minecraft.network.protocol.game.ClientboundChunkBatchFinishedPacket) {
                    sender.onChunkBatchReceivedByClient(16);
                }
                super.write(ctx, packet, promise);
            }
        });
        player.serverLevel().getChunkSource().move(player);
        sender.sendNextChunks(player);
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "s3_gameplay_network", timeoutTicks = 80)
    public void syncedEffectServiceSyncsOnChangeAvoidsSteadySpamAndResyncsNewSpectatorTracker(GameTestHelper helper) {
        ServerLevel world = helper.getLevel();

        // The lobby's delayed spawn correction would otherwise teleport only the earlier
        // arrivals out of the structure while the late spectator is joining.
        io.wifi.starrailexpress.PlayerJoinUtils.registerSkipPredicate(
                player -> player instanceof TestPlayer && player.getScoreboardName().startsWith("s302_"));
        TestPlayer speaker = new TestPlayer(world, "s302_speaker");
        TestPlayer observer = new TestPlayer(world, "s302_observer");
        AtomicReference<TestPlayer> lateSpectatorRef = new AtomicReference<>();

        List<Holder<MobEffect>> observerUpdates = new ArrayList<>();
        List<Holder<MobEffect>> observerRemoves = new ArrayList<>();
        List<Holder<MobEffect>> spectatorUpdates = new ArrayList<>();

        Runnable cleanup = () -> {
            TestPlayer late = lateSpectatorRef.getAndSet(null);
            if (late != null) {
                late.close();
            }
            speaker.removeEffect(ModEffects.HEAVY_METAL_VOICE);
            speaker.removeEffect(ModEffects.DISGUISE);
            speaker.removeEffect(ModEffects.VOICE_ECHO);
            observer.close();
            speaker.close();
        };

        observer.channel.pipeline().addLast(new ChannelOutboundHandlerAdapter() {
            @Override
            public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
                if (msg instanceof ClientboundUpdateMobEffectPacket upd && upd.getEntityId() == speaker.getId()) {
                    observerUpdates.add(upd.getEffect());
                } else if (msg instanceof ClientboundRemoveMobEffectPacket rem && rem.entityId() == speaker.getId()) {
                    observerRemoves.add(rem.effect());
                }
                super.write(ctx, msg, promise);
            }
        });

        speaker.setGameMode(GameType.ADVENTURE);
        observer.setGameMode(GameType.ADVENTURE);
        joinTestChunk(helper, speaker);
        joinTestChunk(helper, observer);
        helper.onEachTick(() -> {
            // EmbeddedChannel is outside Minecraft's socket connection tick loop.
            observer.connection.chunkSender.sendNextChunks(observer);
            world.getChunkSource().move(observer);
            TestPlayer late = lateSpectatorRef.get();
            if (late != null) {
                late.connection.chunkSender.sendNextChunks(late);
                world.getChunkSource().move(late);
            }
        });

        // Teleporting into the structure can trigger an initial unpair/re-pair as chunks
        // arrive. Start the assertions after the first view has settled.
        final int ready = 32;
        helper.runAtTickTime(ready, () -> {
            if (!PlayerLookup.tracking(speaker).contains(observer)) {
                cleanup.run();
                helper.fail("Expected ChunkMap to pair TestPlayers before effect sync check");
                return;
            }
            observer.channel.runPendingTasks();
            observerUpdates.clear();
            observerRemoves.clear();
            SyncedPlayerEffectService.resetStats();
            speaker.addEffect(new MobEffectInstance(ModEffects.HEAVY_METAL_VOICE, 600, 1, false, false, false));
            speaker.addEffect(new MobEffectInstance(ModEffects.DISGUISE, 600, 0, false, false, false));
        });

        helper.runAtTickTime(ready + 2, () -> {
            observer.channel.runPendingTasks();
            if (!observerUpdates.contains(ModEffects.HEAVY_METAL_VOICE)
                    || !observerUpdates.contains(ModEffects.DISGUISE)) {
                cleanup.run();
                helper.fail("Expected initial updates for HEAVY_METAL_VOICE and DISGUISE, got " + observerUpdates);
                return;
            }
            if (!Boolean.TRUE.equals(DisguiseEffectSync.HAD_DISGUISE.get(speaker.getUUID()))) {
                cleanup.run();
                helper.fail("DisguiseEffectSync.HAD_DISGUISE must stay true while disguised");
                return;
            }
            observerUpdates.clear();
        });

        // After 25 steady ticks (would have sent 2-3 duplicate broadcasts under old 10-tick loop), expect 0 packets
        helper.runAtTickTime(ready + 27, () -> {
            observer.channel.runPendingTasks();
            if (!observerUpdates.isEmpty() || !observerRemoves.isEmpty()) {
                cleanup.run();
                helper.fail("Steady-state ticks must not re-broadcast unchanged effects; updates="
                        + observerUpdates + " removes=" + observerRemoves);
                return;
            }
            speaker.removeEffect(ModEffects.HEAVY_METAL_VOICE);
            speaker.removeEffect(ModEffects.DISGUISE);
        });

        helper.runAtTickTime(ready + 29, () -> {
            observer.channel.runPendingTasks();
            if (!observerRemoves.contains(ModEffects.HEAVY_METAL_VOICE)
                    || !observerRemoves.contains(ModEffects.DISGUISE)) {
                boolean tracking = PlayerLookup.tracking(speaker).contains(observer);
                boolean pending = observer.connection.chunkSender.isPending(speaker.chunkPosition().toLong());
                var detail = " subject=" + speaker.position() + " observer=" + observer.position()
                        + " broadcast=" + speaker.broadcastToPlayer(observer) + " view=" + observer.getChunkTrackingView()
                        + " subjectMode=" + speaker.gameMode.getGameModeForPlayer();
                cleanup.run();
                helper.fail("Removing effects must immediately send remove packets, got " + observerRemoves
                        + ", tracking=" + tracking + ", pending=" + pending + detail);
                return;
            }
            if (Boolean.TRUE.equals(DisguiseEffectSync.HAD_DISGUISE.get(speaker.getUUID()))) {
                cleanup.run();
                helper.fail("DisguiseEffectSync.HAD_DISGUISE must clear immediately on removal");
                return;
            }
            // Apply VOICE_ECHO and spawn a new spectator observer to verify EntityTrackingEvents.START_TRACKING resync
            speaker.addEffect(new MobEffectInstance(ModEffects.VOICE_ECHO, 600, 0, false, false, false));
        });

        helper.runAtTickTime(ready + 31, () -> {
            TestPlayer lateSpectator = new TestPlayer(world, "s302_spectator");
            lateSpectatorRef.set(lateSpectator);
            lateSpectator.channel.pipeline().addLast(new ChannelOutboundHandlerAdapter() {
                @Override
                public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
                    if (msg instanceof ClientboundUpdateMobEffectPacket upd && upd.getEntityId() == speaker.getId()) {
                        spectatorUpdates.add(upd.getEffect());
                    }
                    super.write(ctx, msg, promise);
                }
            });
            lateSpectator.setGameMode(GameType.SPECTATOR);
            joinTestChunk(helper, lateSpectator);
        });

        // Assert resync on the first tracking tick, irrespective of chunk send latency.
        helper.onEachTick(() -> {
            TestPlayer lateSpectator = lateSpectatorRef.get();
            if (lateSpectator == null) return;
            boolean tracking = PlayerLookup.tracking(speaker).contains(lateSpectator);
            if (!tracking && helper.getTick() < ready + 45) return;
            try {
                helper.assertTrue(tracking, "Spectator never started tracking the speaker, subject=" + speaker.position()
                        + " spectator=" + lateSpectator.position() + " view=" + lateSpectator.getChunkTrackingView()
                        + " broadcast=" + speaker.broadcastToPlayer(lateSpectator)
                        + " pending=" + lateSpectator.connection.chunkSender.isPending(speaker.chunkPosition().toLong()));
                lateSpectator.channel.runPendingTasks();
                if (!spectatorUpdates.contains(ModEffects.VOICE_ECHO)) {
                    helper.fail("Newly tracking spectator must immediately receive VOICE_ECHO resync, got " + spectatorUpdates);
                    return;
                }
                var stats = SyncedPlayerEffectService.getStatsSnapshot();
                if (stats.get(SyncedEffectTracker.Category.VOICE).totalPackets() <= 0
                        || stats.get(SyncedEffectTracker.Category.VOICE).estimatedBytes() <= 0
                        || stats.get(SyncedEffectTracker.Category.DISGUISE).totalPackets() <= 0) {
                    helper.fail("Per-category packet/byte stats must be populated: " + stats);
                    return;
                }
                helper.succeed();
            } finally {
                cleanup.run();
            }
        });
    }
}
