// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;

import net.minecraft.Util;
import org.slf4j.LoggerFactory;
import java.io.IOException;
import java.io.BufferedWriter;
import java.io.StringWriter;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

/**
 * Only file writes run in parallel. Vanilla takes all snapshots in the same tick as before.
 * Drain the batch before returning from saveAll, including on exceptions. Never pass entities,
 * registries, live tags or world state to workers.
 */
public final class AutosaveBatch {
    private static final ThreadLocal<AutosaveBatch> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<NetworkPass> NETWORK = new ThreadLocal<>();

    private static final class NetworkPass {
        final Executor executor;
        AutosaveBatch pending;
        boolean closing;

        NetworkPass(Executor executor) { this.executor = executor; }
    }

    // Only adjacent, already closed network connections can share file workers. Vanilla removes
    // each player immediately; the entire pass is joined before returning to MinecraftServer.
    public static void networkPass(Runnable tick) { networkPass(tick, Util.ioPool()); }

    static void networkPass(Runnable tick, Executor executor) {
        var previous = NETWORK.get();
        if (previous != null) flushDisconnects();
        NETWORK.set(new NetworkPass(executor));
        try {
            tick.run();
        } finally {
            try { flushDisconnects(); }
            finally {
                if (previous == null) NETWORK.remove();
                else NETWORK.set(previous);
            }
        }
    }

    public static void closedConnection(Runnable disconnect) {
        var pass = NETWORK.get();
        if (pass == null || pass.closing) {
            disconnect.run();
            return;
        }
        pass.closing = true;
        try { disconnect.run(); }
        finally { pass.closing = false; }
    }

    public static void departingPlayer(Runnable save) {
        var pass = NETWORK.get();
        if (pass == null || !pass.closing || current() != null) {
            save.run();
            return;
        }
        if (pass.pending == null) pass.pending = new AutosaveBatch(pass.executor);
        CURRENT.set(pass.pending);
        try { save.run(); }
        finally { CURRENT.remove(); }
    }

    public static void flushDisconnects() {
        var pass = NETWORK.get();
        if (pass != null && pass.pending != null) {
            pass.pending.drain();
            if (current() != pass.pending) pass.pending = null;
        }
    }

    private final CompletableFuture<?>[] lanes = new CompletableFuture<?>[3];
    private final Executor executor;

    private AutosaveBatch(Executor executor) {
        this.executor = executor;
        java.util.Arrays.fill(lanes, CompletableFuture.completedFuture(null));
    }

    @FunctionalInterface public interface Write { void run() throws IOException; }

    public static AutosaveBatch current() { return CURRENT.get(); }

    public static void run(Runnable saveAll) {
        run(saveAll, Util.ioPool());
    }

    static void run(Runnable saveAll, Executor executor) {
        flushDisconnects();
        var previous = current();
        if (previous != null) previous.drain();
        var batch = new AutosaveBatch(executor);
        CURRENT.set(batch);
        try {
            saveAll.run();
        } finally {
            if (previous == null) CURRENT.remove();
            else CURRENT.set(previous);
            batch.drain();
        }
    }

    private void drain() {
        CompletableFuture.allOf(lanes).join();
    }

    /** A synchronous receipt may be read back by a nested listener before saveAll returns. */
    public static void synchronous(Runnable save) {
        flushDisconnects();
        var batch = current();
        var pass = NETWORK.get();
        if (batch != null) {
            batch.drain();
            CURRENT.remove();
        }
        if (pass != null) NETWORK.remove();
        try { save.run(); }
        finally {
            if (pass != null) NETWORK.set(pass);
            if (batch != null) CURRENT.set(batch);
        }
    }

    public BufferedWriter writer(Path path, Charset charset, OpenOption[] options) {
        return new BufferedWriter(new StringWriter() {
            @Override public void close() {
                String json = toString();
                AutosaveBatch.this.write(path, () -> Files.writeString(path, json, charset, options));
            }
        }, 1024);
    }

    public void write(Path target, Write write) {
        // Player NBT, stats and advancements use the same UUID stem in different directories.
        // Preserve their write order and parallelize only across players.
        String file = target.getFileName().toString();
        int dot = file.lastIndexOf('.');
        int lane = Math.floorMod((dot < 0 ? file : file.substring(0, dot)).hashCode(), lanes.length);
        lanes[lane] = lanes[lane].thenRunAsync(() -> {
            try {
                write.run();
            } catch (Exception failure) {
                // Vanilla also reports individual file failures and continues with the other players.
                LoggerFactory.getLogger(AutosaveBatch.class).error("Could not save {}", target, failure);
            }
        }, task -> {
            try { executor.execute(task); }
            catch (RejectedExecutionException stopped) { task.run(); }
        });
    }
}
