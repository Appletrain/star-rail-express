package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.registries.Registries;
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
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public final class LifecyclePairTest implements ClientModInitializer {
    private static final int LAST_VISIT = 4;
    private final int port = Integer.getInteger("sre.pair.port", 0);
    private final PairRounds rounds = new PairRounds();
    private final long deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(4);
    private CompletableFuture<Void> work;
    private Process guest;
    private Path signals;
    private int visit;
    private int results;
    private String mismatch;
    private int liveViews;
    private boolean opening;
    private boolean finished;

    @Override public void onInitializeClient() {
        SREGameModes.registerGameMode(rounds);
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (message.getString().startsWith(PairRounds.VIEW)) {
                var client = Minecraft.getInstance();
                var game = SREGameWorldComponent.KEY.get(client.level);
                var parts = message.getString().substring(PairRounds.VIEW.length()).split("/");
                var target = UUID.fromString(parts[1]);
                int step = ++liveViews;
                boolean inspected = port != 0 && step == 2;
                boolean observing = port != 0 && step == 5;
                // Only the killer (host) sees its ally. The Jester guest receives no membership bit.
                boolean teammate = step == 4 && port == 0;
                var expected = inspected || observing ? io.wifi.starrailexpress.api.TMMRoles.CIVILIAN
                        : teammate ? org.agmas.noellesroles.role.ModRoles.JESTER : null;
                if (step != Integer.parseInt(parts[0]) || game.getVisibleRole(client.player.getUUID()) == null
                        || game.getRoles().size() != (expected == null ? 1 : 2) || game.getVisibleRole(target) != expected
                        || game.isVisibleTeammate(target) != teammate || game.isInspected(target) != inspected
                        || !io.wifi.starrailexpress.client.gui.RoundTextRenderer.lastRole.isEmpty()) {
                    mismatch = "Unexpected live role view " + step + ": " + game.getRoles();
                }
                SRE.LOGGER.info("Pair client live role step={} count={}", step, game.getRoles().size());
                return;
            }
            if (!message.getString().startsWith(PairRounds.RESULT)) return;
            var level = Minecraft.getInstance().level;
            if (!io.wifi.starrailexpress.cca.SRERoleWorldComponent.KEY.get(level).getRoles().isEmpty()
                    || io.wifi.starrailexpress.client.gui.RoundTextRenderer.lastRole.size() != 2) {
                mismatch = "Final role view was not transferred to the result HUD: active="
                        + io.wifi.starrailexpress.cca.SRERoleWorldComponent.KEY.get(level).getRoles().size()
                        + " results=" + io.wifi.starrailexpress.client.gui.RoundTextRenderer.lastRole.size();
            }
            var end = SREGameRoundEndComponent.KEY.get(level);
            String actual = PairRounds.snapshot(++results, end);
            if (!message.getString().equals(actual)) mismatch = message.getString() + " received " + actual;
            SRE.LOGGER.info("Pair client {}", actual);
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (finished) return;
            try {
                check(System.nanoTime() < deadline, "Timed out at visit " + visit + ", screen=" + client.screen);
                check(mismatch == null, mismatch);
                if (!client.isGameLoadFinished() || client.getOverlay() != null) return;
                if (work != null && !work.isDone()) return;
                if (work != null) work.join();
                if (!opening) {
                    client.options.pauseOnLostFocus = false;
                    client.options.renderDistance().set(3);
                    client.options.simulationDistance().set(5);
                    client.options.framerateLimit().set(40);
                    if (port == 0) openWorld(client);
                    else {
                        if (visit > 0 && !Files.exists(Path.of("rejoin" + visit))) return;
                        connect(client);
                    }
                    opening = true;
                } else if (port == 0) {
                    hostTick(client);
                } else {
                    guestTick(client);
                }
            } catch (Exception | AssertionError failure) {
                SRE.LOGGER.error("Pair test failed at visit {}", visit, failure);
                if (guest != null && guest.isAlive()) guest.destroy();
                finish(client, "FAILED " + failure);
            }
        });
    }

    private static void openWorld(Minecraft client) {
        String name = "pair_" + UUID.randomUUID();
        check(!Files.exists(client.getLevelSource().getLevelPath(name)), "Save exists");
        var settings = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT);
        client.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(123, false, false),
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT)
                        .createWorldDimensions(), new TitleScreen());
    }

    private void launchGuest(MinecraftServer server) {
        try {
            var loopback = InetAddress.getByName("127.0.0.1");
            int localPort;
            try (var reservation = new ServerSocket(0, 1, loopback)) {
                localPort = reservation.getLocalPort();
            }
            server.setUsesAuthentication(false);
            server.getConnection().startTcpServerListener(loopback, localPort);
            signals = Files.createTempDirectory(Path.of("."), "guest_");
            var arguments = signals.resolve("client.args");
            String classpath = System.getProperty("java.class.path").replace('\\', '/');
            Files.writeString(arguments, "-classpath\n\"" + classpath + "\"\n");
            var config = Path.of("../../.gradle/loom-cache/launch.cfg").toAbsolutePath().normalize();
            guest = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                    "@client.args", "-Xmx2400m", "-Dmax.bg.threads=1", "-Dsre.pair.port=" + localPort,
                    "-Dfabric.dli.config=" + config, "-Dfabric.dli.env=client",
                    "-Dfabric.dli.main=net.fabricmc.loader.impl.launch.knot.KnotClient",
                    "net.fabricmc.devlaunchinjector.Main", "--username", "pair_guest")
                    .directory(signals.toFile()).redirectErrorStream(true)
                    .redirectOutput(signals.resolve("client.log").toFile()).start();
            Runtime.getRuntime().addShutdownHook(new Thread(guest::destroy));
            SRE.LOGGER.info("Pair guest started in {}", signals);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private void hostTick(Minecraft client) throws IOException {
        var server = client.getSingleplayerServer();
        if (server == null || client.level == null || client.player == null) return;
        if (guest == null) {
            if (client.screen == null) work = server.submit(() -> launchGuest(server));
            return;
        }
        if (!guest.isAlive()) {
            check(guest.exitValue() == 0 && Files.readString(signals.resolve("pair.txt")).equals("PASS"),
                    "Guest failed, see " + signals);
            check(visit == LAST_VISIT + 2 && liveViews == PairRounds.VIEW_COUNT, "Missing rounds or host role view");
            finish(client, "PASS");
            return;
        }
        if (visit == LAST_VISIT + 2) return;
        if (visit == LAST_VISIT + 1) {
            if (results == PairRounds.RESULT_COUNT) {
                Files.writeString(signals.resolve("done"), "ok");
                visit++;
            }
            return;
        }
        if (visit > 0 && !Files.exists(signals.resolve("rejoin" + visit))) {
            int next = visit;
            work = server.submit(() -> {
                var world = server.overworld();
                if (world.players().size() != 1) return;
                if (next == 1 && SREGameWorldComponent.KEY.get(world).getGameStatus()
                        != SREGameWorldComponent.GameStatus.INACTIVE) return;
                if (next == 3 || next == 4) rounds.abortDraft(world);
                signal("rejoin" + next);
            });
            return;
        }
        if (!Files.exists(signals.resolve("joined" + visit))) return;
        int current = visit++;
        work = server.submit(() -> {
            rounds.run(server.overworld(), current);
            signal("checked" + current);
        });
    }

    private void signal(String name) {
        try {
            Files.writeString(signals.resolve(name), "ok");
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private void connect(Minecraft client) {
        String address = "127.0.0.1:" + port;
        ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
                new ServerData("Lifecycle", address, ServerData.Type.LAN), false, null);
    }

    private void guestTick(Minecraft client) throws IOException {
        if (client.level == null || client.player == null) return;
        Path joined = Path.of("joined" + visit);
        if (!Files.exists(joined)) {
            if (client.level.getPlayerByUUID(client.player.getUUID()) == null) return;
            Files.writeString(joined, client.player.getUUID().toString());
        }
        if (!Files.exists(Path.of("checked" + visit))) return;
        if (visit == 1 && liveViews != PairRounds.VIEW_COUNT) return;
        if (visit == LAST_VISIT) {
            if (Files.exists(Path.of("done")) && results == PairRounds.RESULT_COUNT) finish(client, "PASS");
            return;
        }
        client.level.disconnect();
        client.disconnect();
        client.setScreen(new TitleScreen());
        visit++;
        opening = false;
    }

    private void finish(Minecraft client, String result) {
        finished = true;
        try {
            Files.writeString(Path.of("pair.txt"), result);
            SRE.LOGGER.info("Pair result {}", result);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        } finally {
            client.stop();
        }
    }

    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
