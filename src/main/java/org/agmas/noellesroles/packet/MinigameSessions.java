// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import io.wifi.starrailexpress.api.RoundCleanup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.entity.LockEntity;
import org.agmas.noellesroles.packet.MinigameChallenge.Kind;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** Server thread only. One open screen per connection, consumed before applying any cost or reward. */
public final class MinigameSessions {
    private static final Map<ServerPlayer, MinigameSessions> OPEN = new WeakHashMap<>();
    private final ResourceKey<Level> level;
    private final MinigameChallenge challenge;
    private final UUID lock;
    private final long opened;
    private final int trials;
    private int attempt;
    private long started;
    private int difficulty;
    private int[] steps;
    private long submitted;

    private MinigameSessions(ServerPlayer player, Kind kind, BlockPos pos, UUID lock, int trials) {
        this.level = player.level().dimension();
        this.challenge = new MinigameChallenge(UUID.randomUUID().getLeastSignificantBits(), kind, pos.immutable(),
                lock != null && player.serverLevel().getEntity(lock) instanceof LockEntity target ? target.getResistance() : 0f);
        this.lock = lock;
        this.trials = trials;
        this.opened = this.started = player.level().getGameTime();
    }

    public static void register() {
        RoundCleanup.register(Noellesroles.id("minigame_sessions"), new RoundCleanup.Listener() {
            public void onWorld(ServerLevel world, RoundCleanup.Stage stage) { clear(world, false); }
            public void onPlayerReset(ServerPlayer player) { OPEN.remove(player); }
        });
        ServerPlayNetworking.registerGlobalReceiver(MinigameInput.ID, (input, context) -> {
            ServerPlayer player = context.player();
            var s = OPEN.get(player);
            if (s == null || input.seed() != s.challenge.seed() || !s.valid(player) || s.steps != null) return;
            if (!input.start()) {
                s.steps = input.steps();
                s.submitted = player.level().getGameTime();
                return;
            }
            if (s.attempt >= s.trials || input.steps().length != 1) return;
            s.attempt++;
            s.difficulty = input.steps()[0];
            s.started = player.level().getGameTime();
        });
    }

    public static void clear(ServerLevel world, boolean repairsOnly) {
        OPEN.values().removeIf(s -> s.level.equals(world.dimension()) && (!repairsOnly || switch (s.challenge.kind()) {
            case REACTOR, VALVE, DEBRIS -> true;
            default -> false;
        }));
    }

    public static void open(ServerPlayer p, Kind kind, BlockPos pos, UUID lock, int trials) {
        if (kind != Kind.FORCED && io.wifi.starrailexpress.network.ServerPacketPreconditions
                .hasPendingForcedProblemSet(p.getUUID(), p.level().getGameTime())) return;
        if (!ServerPlayNetworking.canSend(p, MinigameChallenge.ID)) return;
        var s = new MinigameSessions(p, kind, pos, lock, trials);
        OPEN.put(p, s);
        ServerPlayNetworking.send(p, s.challenge);
    }

    private boolean valid(ServerPlayer p) {
        long age = p.level().getGameTime() - opened;
        return level.equals(p.level().dimension()) && age >= 0 && age <= 6000;
    }

    private static MinigameSessions take(ServerPlayer p, Kind kind) {
        var s = OPEN.get(p);
        if (s == null || s.challenge.kind() != kind || !s.valid(p) || s.steps == null) return null;
        OPEN.remove(p);
        return p.level().getGameTime() - s.submitted <= 40 ? s : null;
    }

    public static boolean exam(ServerPlayer p, boolean forced, boolean success) {
        var s = take(p, forced ? Kind.FORCED : Kind.EXAM);
        return s != null && (!success || (s.attempt > 0 && MinigameRules.solved(
                s.challenge.seed() + s.attempt - 1, forced, s.steps, p.level().getGameTime() - s.started)));
    }

    public static Map<Integer, Float> cook(ServerPlayer p) {
        var s = take(p, Kind.COOK);
        return s == null ? Map.of() : CookingRound.score(s.challenge.seed(), s.steps, p.level().getGameTime() - s.opened);
    }

    public static boolean forge(ServerPlayer p, int difficulty, boolean success) {
        var s = take(p, Kind.FORGE);
        return s != null && s.difficulty == difficulty && (!success || MinigameRules.forged(s.challenge.seed(),
                difficulty, s.steps, p.level().getGameTime() - s.started));
    }

    public static boolean unlock(ServerPlayer p, BlockPos pos, LockEntity lock, boolean success) {
        var s = take(p, Kind.LOCK);
        return s != null && s.challenge.pos().equals(pos) && lock.getUUID().equals(s.lock)
                && (!success || MinigameRules.unlocked(s.challenge.seed(), lock.getLength(), lock.getResistance(), s.steps));
    }

    public static boolean repair(ServerPlayer p, Kind kind, BlockPos pos) {
        var s = take(p, kind);
        return s != null && s.challenge.pos().equals(pos) && p.level().getGameTime() > s.opened
                && MinigameRules.repaired(kind, s.challenge.seed(), s.steps);
    }
}
