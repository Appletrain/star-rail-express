package io.wifi.starrailexpress.contract.combat;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** The attempt precedes armor checks. Only a completed elimination emits AFTER_KILL. */
public final class PlayerEliminationEvents {
    private PlayerEliminationEvents() {}

    public record Kill(Player victim, boolean spawnBody, @Nullable Player killer,
                       ResourceLocation reason, boolean forced) {
        public Kill withReason(ResourceLocation reason) {
            return new Kill(victim, spawnBody, killer, reason, forced);
        }
    }

    /** Return null to cancel. A non-null replacement may change the reason only. */
    @FunctionalInterface public interface BeforeKill { @Nullable Kill check(Kill attempt); }
    @FunctionalInterface public interface AfterKill { void killed(Kill result); }
    @FunctionalInterface public interface Revive { void revive(ServerPlayer player); }
    @FunctionalInterface public interface PenaltyHandled { void handled(Level level, List<Player> victims); }
    @FunctionalInterface public interface PenaltyCleared { Component cleared(ServerPlayer player, Component message); }
    @FunctionalInterface public interface PlayerTest { boolean matches(Player player); }

    /** Legacy four-argument kill requests alone can trigger the Jester's first-hit transformation. */
    public static final Event<BeforeKill> BEFORE_STANDARD_REQUEST = beforeKill();
    public static final Event<BeforeKill> BEFORE_KILL = beforeKill();
    private static Event<BeforeKill> beforeKill() {
        return EventFactory.createArrayBacked(BeforeKill.class,
            listeners -> attempt -> {
                for (var listener : listeners) {
                    Kill next = listener.check(attempt);
                    if (next == null) return null;
                    if (next != attempt) attempt = attempt.withReason(next.reason());
                }
                return attempt;
            });
    }
    public static final Event<AfterKill> AFTER_KILL = EventFactory.createArrayBacked(AfterKill.class,
            listeners -> result -> { for (var listener : listeners) listener.killed(result); });
    public static final Event<Revive> BEFORE_REVIVE = reviveEvent();
    public static final Event<Revive> AFTER_REVIVE = reviveEvent();
    public static final Event<PenaltyHandled> PENALTY_HANDLED = EventFactory.createArrayBacked(PenaltyHandled.class,
            listeners -> (level, victims) -> { for (var listener : listeners) listener.handled(level, victims); });
    public static final Event<PenaltyCleared> PENALTY_CLEARED = EventFactory.createArrayBacked(PenaltyCleared.class,
            listeners -> (player, message) -> {
                for (var listener : listeners) message = listener.cleared(player, message);
                return message;
            });
    /** A live, player-specific opportunity to return with the same role. Queries must be read-only. */
    public static final Event<PlayerTest> CAN_REVIVE_IN_ROLE = playerTest();
    public static final Event<PlayerTest> IS_RESTING = playerTest();
    public static final Event<PlayerTest> IS_STASHED = playerTest();
    /**
     * Invoked before spectator skill blocking when a resting player presses the skill key.
     * Return {@code true} only after returning the player to spectator mode in their match world
     * and clearing the rest-area skill seal so the skill can execute immediately.
     */
    public static final Event<PlayerTest> RETURN_FROM_REST_FOR_SKILL = playerTest();

    private static Event<Revive> reviveEvent() {
        return EventFactory.createArrayBacked(Revive.class,
                listeners -> player -> { for (var listener : listeners) listener.revive(player); });
    }

    private static Event<PlayerTest> playerTest() {
        return EventFactory.createArrayBacked(PlayerTest.class, listeners -> player -> {
            if (player != null) for (var listener : listeners) if (listener.matches(player)) return true;
            return false;
        });
    }

    /** Observe the Gambler's decision even when a role swap cancels the death event. */
    public interface DeathDecision {
        void before(ServerPlayer victim, ResourceLocation reason);
        void after(ServerPlayer victim, boolean died);
    }
    public static final Event<DeathDecision> GAMBLER_DECISION = EventFactory.createArrayBacked(DeathDecision.class,
            listeners -> new DeathDecision() {
                public void before(ServerPlayer victim, ResourceLocation reason) {
                    for (var listener : listeners) listener.before(victim, reason);
                }
                public void after(ServerPlayer victim, boolean died) {
                    for (var listener : listeners) listener.after(victim, died);
                }
            });
}
