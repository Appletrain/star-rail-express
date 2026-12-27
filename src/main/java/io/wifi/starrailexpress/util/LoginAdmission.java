// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;

import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayDeque;
import java.util.function.BooleanSupplier;

/** Per-server FIFO for the last configuration step. Only the server thread touches the queue. */
@ApiStatus.Internal
public final class LoginAdmission {
    private static final int PER_TICK = 2;
    private record Pending(BooleanSupplier connected, Runnable resume) {}

    public interface Owner {
        LoginAdmission sre$loginAdmission();
    }

    private final ArrayDeque<Pending> waiting = new ArrayDeque<>();
    private int tick;
    private int used;
    private boolean stopped;

    /** A single login can continue immediately. The predicate must identify its exact connection. */
    public static void submit(MinecraftServer server, BooleanSupplier connected, Runnable resume) {
        if (!server.isSameThread()) {
            server.execute(() -> submitOnServer(server, connected, resume));
            return;
        }
        submitOnServer(server, connected, resume);
    }

    private static void submitOnServer(MinecraftServer server, BooleanSupplier connected, Runnable resume) {
        if (server.isSameThread() && server.isRunning() && !server.isStopped()) {
            ((Owner) server).sre$loginAdmission().offer(server.getTickCount(), connected, resume);
        }
    }

    void offer(int now, BooleanSupplier connected, Runnable resume) {
        if (stopped || !connected.getAsBoolean()) return;
        waiting.addLast(new Pending(connected, resume));
        advance(now);
    }

    public void advance(int now) {
        if (now != tick) {
            tick = now;
            used = 0;
            // Release closed connections even when they are near the back of the queue.
            if (!waiting.isEmpty()) waiting.removeIf(p -> !p.connected.getAsBoolean());
        }
        while (used < PER_TICK && !waiting.isEmpty()) {
            var next = waiting.removeFirst();
            if (!next.connected.getAsBoolean()) continue;
            used++;
            next.resume.run();
        }
    }

    public void stop() {
        stopped = true;
        waiting.clear();
    }
}
