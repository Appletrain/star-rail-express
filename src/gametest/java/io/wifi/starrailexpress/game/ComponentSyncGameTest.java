package io.wifi.starrailexpress.game;

import io.netty.buffer.ByteBufUtil;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.NetworkStatsComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.content.command.NetworkStatsCommand;
import io.wifi.starrailexpress.game.LifecycleGameTest.TestPlayer;
import io.wifi.starrailexpress.network.NetworkStatistics;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ClientboundDisconnectPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.ladysnake.cca.api.v3.component.ComponentContainer;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentProvider;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.sync.PlayerSyncPredicate;
import org.ladysnake.cca.internal.base.ComponentUpdatePayload;

import java.util.ArrayList;
import java.util.List;

public final class ComponentSyncGameTest implements FabricGameTest {
    private record Sent(ResourceLocation key, boolean required, String bytes) {}

    private static final class Capture extends ChannelOutboundHandlerAdapter {
        final List<Sent> sent = new ArrayList<>();
        final List<Thread> disconnects = new ArrayList<>();

        Capture(TestPlayer player) { player.channel.pipeline().addLast(this); }

        @Override public void write(ChannelHandlerContext context, Object packet, ChannelPromise promise) throws Exception {
            if (packet instanceof ClientboundCustomPayloadPacket custom && custom.payload() instanceof ComponentUpdatePayload<?> update) {
                sent.add(new Sent(update.componentKeyId(), update.required(), ByteBufUtil.hexDump(update.buf())));
            }
            if (packet instanceof ClientboundDisconnectPacket) disconnects.add(Thread.currentThread());
            super.write(context, packet, promise);
        }
    }

    private static final class Probe implements PlayerSyncPredicate, AutoCloseable {
        final TestPlayer recipient;
        final boolean required;
        RegistryFriendlyByteBuf data;
        int checks;
        int writes;

        Probe(TestPlayer recipient, boolean required) {
            this.recipient = recipient;
            this.required = required;
        }

        @Override public boolean shouldSyncWith(ServerPlayer player) { checks++; return player == recipient; }
        @Override public boolean isRequiredOnClient() { return required; }

        void send(GameTestHelper helper, ComponentKey<?> key, ComponentProvider provider, TestPlayer player, boolean empty) {
            key.syncWith(player, provider, (buffer, target) -> {
                writes++;
                helper.assertTrue(target == recipient && buffer.refCnt() == 1, "Wrong writer recipient or ownership");
                data = buffer;
                data.retain();
                if (!empty) data.writeInt(0x1234abcd);
            }, this);
            player.channel.runPendingTasks();
            boolean allowed = player == recipient;
            helper.assertTrue(checks == 1 && writes == (allowed ? 1 : 0), "Unexpected predicate or writer calls");
            if (allowed) helper.assertTrue(data.refCnt() == 1, "Expected exactly one CCA release: " + data.refCnt());
        }

        @Override public void close() { if (data != null) data.release(); }
    }

    private static final ComponentProvider MISSING = new ComponentProvider() {
        @Override public ComponentContainer getComponentContainer() { throw new AssertionError(); }
        @Override public <Sync extends AutoSyncedComponent> CustomPacketPayload toComponentPacket(
                ComponentKey<? super Sync> key, boolean required, RegistryFriendlyByteBuf data) {
            return new ComponentUpdatePayload<>(ComponentUpdatePayload.id("probe_missing"), 0, required, key.getId(), data);
        }
    };

    @GameTest(template = EMPTY_STRUCTURE)
    public void sendsOnceWithOriginalBytesAndRecipient(GameTestHelper helper) {
        var world = helper.getLevel();
        var provider = (ComponentProvider) world;
        var stats = NetworkStatistics.getInstance();
        boolean previous = NetworkStatsCommand.started_record;
        try (var recipient = new TestPlayer(world, "sync_recipient"); var other = new TestPlayer(world, "sync_other")) {
            var capture = new Capture(recipient);
            var excluded = new Capture(other);
            List<ComponentKey<?>> keys = new ArrayList<>(List.of(SREGameWorldComponent.KEY, WorldModifierComponent.KEY));
            if (FabricLoader.getInstance().isModLoaded("habitrain_core")) {
                keys.add(ComponentRegistry.get(ResourceLocation.parse("habitrain_core:role_state_world")));
            }
            for (var key : keys) {
                for (boolean enabled : List.of(true, false)) {
                    for (boolean empty : List.of(false, true)) {
                        capture.sent.clear();
                        NetworkStatsCommand.started_record = enabled;
                        stats.resetStats();
                        try (var accepted = new Probe(recipient, true); var denied = new Probe(recipient, true)) {
                            denied.send(helper, key, provider, other, empty);
                            accepted.send(helper, key, provider, recipient, empty);
                        }
                        var expected = new Sent(key.getId(), true, empty ? "" : "1234abcd");
                        helper.assertTrue(capture.sent.equals(List.of(expected)) && excluded.sent.isEmpty(), "Unexpected packets: " + capture.sent);
                        long count = enabled ? 1 : 0;
                        long bytes = enabled && !empty ? 4 : 0;
                        String id = "CCA_cardinal-components:world_sync" + key;
                        var detail = stats.getClientPacketStats(id);
                        var player = stats.getPlayerPacketStats(recipient.getScoreboardName());
                        helper.assertTrue(stats.getTotalPacketsSent() == count && stats.getTotalBytesSent() == bytes
                                && detail.count == count && detail.totalSize == bytes && player.packetsSent == count
                                && player.bytesSent == bytes, id + " enabled=" + enabled + " sent=" + stats.getTotalPacketsSent()
                                + " bytes=" + stats.getTotalBytesSent() + " detail=" + detail.count + " player=" + player.packetsSent);
                    }
                }
            }
        } finally {
            NetworkStatsCommand.started_record = previous;
            stats.resetStats();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void absentPayloadAndOptionalChannelReleaseWithoutSending(GameTestHelper helper) {
        var stats = NetworkStatistics.getInstance();
        boolean previous = NetworkStatsCommand.started_record;
        try (var recipient = new TestPlayer(helper.getLevel(), "sync_optional")) {
            var capture = new Capture(recipient);
            NetworkStatsCommand.started_record = true;
            stats.resetStats();
            try (var absent = new Probe(recipient, true); var optional = new Probe(recipient, false)) {
                absent.send(helper, SREGameWorldComponent.KEY, () -> { throw new AssertionError(); }, recipient, false);
                optional.send(helper, WorldModifierComponent.KEY, MISSING, recipient, false);
            }
            helper.assertTrue(capture.sent.isEmpty() && capture.disconnects.isEmpty() && recipient.channel.isOpen()
                    && stats.getTotalPacketsSent() == 0, "Absent or optional payload counted, sent or disconnected");
        } finally {
            NetworkStatsCommand.started_record = previous;
            stats.resetStats();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void brokenStatisticsCannotBlockSync(GameTestHelper helper) {
        var stats = NetworkStatistics.getInstance();
        boolean previous = NetworkStatsCommand.started_record;
        var key = SREGameWorldComponent.KEY;
        try (var recipient = new TestPlayer(helper.getLevel(), "sync_fault"); var probe = new Probe(recipient, true)) {
            var capture = new Capture(recipient);
            NetworkStatsCommand.started_record = true;
            var failing = new NetworkStatsComponent.PacketStats() {
                @Override public void update(long size) {
                    count++;
                    throw new IllegalStateException("Test recorder failure");
                }
            };
            stats.getAllClientPacketStats().put("CCA_cardinal-components:world_sync" + key, failing);
            probe.send(helper, key, (ComponentProvider) helper.getLevel(), recipient, false);
            helper.assertTrue(failing.count == 1 && capture.sent.equals(List.of(new Sent(key.getId(), true, "1234abcd"))),
                    "Statistics failure interrupted the send");
        } finally {
            NetworkStatsCommand.started_record = previous;
            stats.resetStats();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "cca_disconnect")
    public void requiredChannelUsesNativeDisconnectTiming(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var version = FabricLoader.getInstance().getModContainer("cardinal-components-base").orElseThrow()
                .getMetadata().getVersion().getFriendlyString();
        var recipient = new TestPlayer(helper.getLevel(), "sync_required");
        var capture = new Capture(recipient);
        try (var missing = new Probe(recipient, true)) {
            missing.send(helper, SREGameWorldComponent.KEY, MISSING, recipient, false);
            boolean queued = capture.disconnects.isEmpty();
            helper.assertTrue(queued == !version.equals("6.1.1"), version + " queued disconnect=" + queued);
            helper.assertTrue(capture.sent.isEmpty(), "Missing required channel received component data");
        } catch (RuntimeException | Error failure) {
            recipient.close();
            throw failure;
        }
        helper.runAfterDelay(2, () -> {
            try (recipient) {
                helper.assertTrue(capture.disconnects.equals(List.of(Thread.currentThread())) && server.isSameThread(),
                        "Expected one server-thread disconnect: " + capture.disconnects);
            }
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void enteringActiveBroadcastsWorldStateOnceAndPreservesRoleVisibility(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previousMode = game.gameMode;
        var activeWorldSyncs = new ArrayList<String>();
        var aliveRoleView = new SRERoleWorldComponent(null);
        var observerRoleView = new SRERoleWorldComponent(null);
        try (var alive = new TestPlayer(world, "s104_alive");
             var killer = new TestPlayer(world, "s104_killer");
             var observer = new TestPlayer(world, "s104_observer")) {
            alive.setGameMode(GameType.ADVENTURE);
            killer.setGameMode(GameType.ADVENTURE);
            observer.setGameMode(GameType.SPECTATOR);
            var mode = new GameMode(ResourceLocation.fromNamespaceAndPath("sre", "s104_active_sync_probe"), 600, 2) {
                @Override
                public void initializeGame(ServerLevel level, SREGameWorldComponent component, List<ServerPlayer> players) {
                    component.addRole(alive, TMMRoles.CIVILIAN, false);
                    component.addRole(killer, TMMRoles.KILLER, false);
                }

                @Override
                public boolean canHaveMeeting() { return false; }

                @Override
                public boolean shouldRecordPlayerStats() { return false; }
            };
            alive.channel.pipeline().addLast(new ChannelOutboundHandlerAdapter() {
                @Override
                public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
                    if (msg instanceof ClientboundCustomPayloadPacket custom
                            && custom.payload() instanceof ComponentUpdatePayload<?> update) {
                        var buf = new RegistryFriendlyByteBuf(update.buf().duplicate(), alive.registryAccess());
                        if (update.componentKeyId().equals(SREGameWorldComponent.KEY.getId())) {
                            CompoundTag tag = buf.readNbt();
                            if (tag != null && "ACTIVE".equals(tag.getString("GameStatus"))) {
                                activeWorldSyncs.add("ACTIVE");
                            }
                        } else if (update.componentKeyId().equals(SRERoleWorldComponent.KEY.getId())) {
                            aliveRoleView.applySyncPacket(buf);
                        }
                    }
                    super.write(ctx, msg, promise);
                }
            });
            observer.channel.pipeline().addLast(new ChannelOutboundHandlerAdapter() {
                @Override
                public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
                    if (msg instanceof ClientboundCustomPayloadPacket custom
                            && custom.payload() instanceof ComponentUpdatePayload<?> update
                            && update.componentKeyId().equals(SRERoleWorldComponent.KEY.getId())) {
                        var buf = new RegistryFriendlyByteBuf(update.buf().duplicate(), observer.registryAccess());
                        observerRoleView.applySyncPacket(buf);
                    }
                    super.write(ctx, msg, promise);
                }
            });
            GameUtils.setForcedReadyPlayers(List.of(alive.getUUID(), killer.getUUID()));
            GameUtils.trueStartGame(world, mode, 120);
            activeWorldSyncs.clear();
            GameUtils.initializeGame(world);
            alive.channel.runPendingTasks();
            observer.channel.runPendingTasks();
            helper.assertTrue(activeWorldSyncs.size() == 1,
                    "Expected exactly 1 ACTIVE SREGameWorldComponent sync on initializeGame, got " + activeWorldSyncs.size());
            helper.assertTrue(aliveRoleView.getRole(alive) == TMMRoles.CIVILIAN && aliveRoleView.getRole(killer) == null,
                    "Alive civilian visibility mismatch: " + aliveRoleView.getRoles());
            helper.assertTrue(observerRoleView.getRole(alive) == TMMRoles.CIVILIAN
                    && observerRoleView.getRole(killer) == TMMRoles.KILLER,
                    "Spectator visibility mismatch: " + observerRoleView.getRoles());
            // Mid-game joiner gets consistent spectator visibility without leaking to alive players
            var lateRoleView = new SRERoleWorldComponent(null);
            try (var lateJoiner = new TestPlayer(world, "s104_late")) {
                lateJoiner.setGameMode(GameType.SPECTATOR);
                lateJoiner.channel.pipeline().addLast(new ChannelOutboundHandlerAdapter() {
                    @Override
                    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
                        if (msg instanceof ClientboundCustomPayloadPacket custom
                                && custom.payload() instanceof ComponentUpdatePayload<?> update
                                && update.componentKeyId().equals(SRERoleWorldComponent.KEY.getId())) {
                            var buf = new RegistryFriendlyByteBuf(update.buf().duplicate(), lateJoiner.registryAccess());
                            lateRoleView.applySyncPacket(buf);
                        }
                        super.write(ctx, msg, promise);
                    }
                });
                SRERoleWorldComponent.KEY.get(world).syncWith(lateJoiner);
                lateJoiner.channel.runPendingTasks();
                helper.assertTrue(lateRoleView.getRole(alive) == TMMRoles.CIVILIAN
                        && lateRoleView.getRole(killer) == TMMRoles.KILLER,
                        "Mid-game spectator visibility mismatch: " + lateRoleView.getRoles());
            }
        } finally {
            GameUtils.finalizeGame(world);
            game.gameMode = previousMode;
            game.clearRoleMap(false);
            game.setGameStatus(SREGameWorldComponent.GameStatus.INACTIVE);
            GameUtils.resetServerState();
        }
        helper.succeed();
    }
}
