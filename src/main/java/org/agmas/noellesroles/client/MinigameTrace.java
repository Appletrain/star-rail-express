// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
import java.util.ArrayList;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.agmas.noellesroles.packet.MinigameChallenge;
import org.agmas.noellesroles.packet.MinigameInput;

/** Captured by the screen at construction, including when a forced exam replaces another screen. */
public final class MinigameTrace {
    private static MinigameChallenge pending;
    private final MinigameChallenge session;
    private final ArrayList<Integer> inputs = new ArrayList<>();
    private boolean sent;
    private MinigameTrace(MinigameChallenge session) { this.session = session; }
    static void receive(MinigameChallenge session) { pending = session; }
    public static MinigameTrace take(MinigameChallenge.Kind kind) {
        if (pending == null || pending.kind() != kind) return new MinigameTrace(null);
        var trace = new MinigameTrace(pending);
        pending = null;
        return trace;
    }
    public long seed() { return session == null ? fallback : session.seed(); }
    private final long fallback = java.util.concurrent.ThreadLocalRandom.current().nextLong();
    public float resistance(float fallback) { return session == null ? fallback : session.resistance(); }
    public void reset() { inputs.clear(); }
    public void add(int step) {
        if (session != null && !sent && inputs.size() < MinigameInput.LIMIT) inputs.add(step);
    }
    public void start(int parameter) {
        reset();
        if (session != null) ClientPlayNetworking.send(new MinigameInput(seed(), true, new int[]{parameter}));
    }
    public void submit() {
        if (session == null || sent) return;
        sent = true;
        ClientPlayNetworking.send(new MinigameInput(seed(), false, inputs.stream().mapToInt(Integer::intValue).toArray()));
    }
}
