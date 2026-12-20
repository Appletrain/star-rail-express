package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Server-thread scope around legacy AllowGameEnd. One evaluation, one candidate, no nested stop. */
public final class EndEvaluation implements AutoCloseable {
    private static final List<Function<ServerLevel, RoundOutcome>> claims = new ArrayList<>();
    private static EndEvaluation active;
    private final ServerLevel world;
    private final GameSession owner;
    private RoundOutcome proposed;
    private Runnable legacyPublisher;
    private final List<Runnable> accepted = new ArrayList<>();
    private final List<Runnable> continuations = new ArrayList<>();
    private boolean submitted;

    private EndEvaluation(ServerLevel world) {
        this.world = world;
        this.owner = GameLifecycleManager.current();
    }

    /** Built-in content can claim an otherwise final faction result after all continuation rules. */
    public static void registerClaim(Function<ServerLevel, RoundOutcome> claim) {
        claims.add(claim);
    }

    public static @Nullable EndEvaluation begin(ServerLevel world) {
        if (active != null || !GameLifecycleManager.canFinish(world)) return null;
        return active = new EndEvaluation(world);
    }

    static boolean evaluating() { return active != null; }

    static void afterApproval(ServerLevel world, Runnable action) {
        if (active != null && active.world == world && active.owner == GameLifecycleManager.current()) {
            active.accepted.add(action);
        }
    }

    public static void onContinuation(ServerLevel world, Runnable action) {
        if (active != null && active.world == world && active.owner == GameLifecycleManager.current()) {
            active.continuations.add(action);
        }
    }

    public void submit(@Nullable RoundOutcome outcome) {
        if (submitted || active != null || owner != GameLifecycleManager.current()) return;
        submitted = true;
        if (outcome == null) {
            continuations.forEach(Runnable::run);
        } else if (outcome == proposed && legacyPublisher != null) {
            GameUtils.stopWithWinner(world, outcome.key(), () -> {
                legacyPublisher.run();
                accepted.forEach(Runnable::run);
            });
        } else {
            GameUtils.requestEnd(world, outcome, accepted);
        }
    }

    static boolean deferLegacy(ServerLevel world, @Nullable String key, Runnable publisher) {
        if (active == null) return false;
        if (key != null && !key.isBlank() && active.world == world
                && active.owner == GameLifecycleManager.current() && active.proposed == null) {
            active.proposed = new RoundOutcome(WinStatus.CUSTOM, WinnerIds.canonical(key), 0, List.of(), false);
            active.legacyPublisher = publisher;
        }
        return true;
    }

    static boolean collect(ServerLevel world, RoundOutcome outcome) {
        if (active == null) return false;
        if (active.world == world && active.owner == GameLifecycleManager.current() && active.proposed == null) {
            active.proposed = outcome;
        }
        return true;
    }

    public @Nullable RoundOutcome choose(WinStatus status, boolean looseEnds, @Nullable RoundOutcome fallback) {
        if (active != this || owner != GameLifecycleManager.current() || status == WinStatus.NONE) return null;
        if (proposed != null) return proposed;
        if (!looseEnds && switch (status) {
            case PASSENGERS, KILLERS, TIME, NIAN_SHOU -> true;
            default -> false;
        }) {
            for (var claim : claims) {
                var outcome = claim.apply(world);
                if (outcome != null) return outcome;
            }
        }
        return fallback;
    }

    @Override public void close() {
        if (active == this) active = null;
    }
}
