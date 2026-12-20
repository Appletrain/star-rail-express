package io.wifi.starrailexpress.contract.match;

import java.util.ArrayDeque;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.UUID;

/** Server-thread events. Vetoes short circuit and status callbacks run after component sync. */
public final class GameLifecycleEvents {
    private GameLifecycleEvents() {}

    @FunctionalInterface public interface AllowStart { boolean allow(ServerLevel world, boolean confirmation); }
    @FunctionalInterface public interface StartResult { void confirmed(ServerLevel world, boolean success); }
    @FunctionalInterface public interface StartFailure { void failed(ServerLevel world, Throwable failure); }
    @FunctionalInterface public interface StartReservation {
        boolean reserve(ServerLevel world, UUID request, boolean confirmation);
    }
    @FunctionalInterface public interface StartResolution {
        void resolve(ServerLevel world, UUID request, boolean started);
    }
    @FunctionalInterface public interface StatusChange { void changed(ServerLevel world, String status); }
    @FunctionalInterface public interface AllowEnd { boolean allow(ServerLevel world, String winner, boolean looseEnds); }
    @FunctionalInterface public interface AllowStop { boolean allow(ServerLevel world, @org.jetbrains.annotations.Nullable String winnerId); }
    @FunctionalInterface public interface AllowMeeting { boolean allow(ServerLevel world, ServerPlayer reporter); }
    @FunctionalInterface public interface WorldAction { void run(ServerLevel world); }
    @FunctionalInterface public interface PlayerAction { void run(ServerPlayer player); }
    @FunctionalInterface public interface PlayerFlag { boolean test(ServerPlayer player); }
    @FunctionalInterface public interface PlayerOrder { void sort(List<ServerPlayer> players); }
    @FunctionalInterface public interface Finalization {
        boolean begin(ServerLevel world, FinalizationScope scope);
    }

    /** Registered cleanup runs in reverse order even if a later participant vetoes reentry or throws. */
    public static final class FinalizationScope implements AutoCloseable {
        private final ArrayDeque<Consumer<Boolean>> callbacks = new ArrayDeque<>();
        private boolean completed;

        public void onFinish(Consumer<Boolean> callback) { callbacks.push(callback); }
        public void markCompleted() { completed = true; }

        @Override public void close() {
            Throwable first = null;
            while (!callbacks.isEmpty()) {
                try { callbacks.pop().accept(completed); }
                catch (RuntimeException | Error failure) {
                    if (first == null) first = failure;
                    else if (first != failure) first.addSuppressed(failure);
                }
            }
            if (first instanceof RuntimeException error) throw error;
            if (first instanceof Error error) throw error;
        }
    }
    @FunctionalInterface public interface ReplayGate { boolean allow(ServerLevel world); }

    /** Server thread. Hosts claim the request before legacy vetoes. A direct confirmation may be the first call. */
    public static final Event<StartReservation> RESERVE_START = EventFactory.createArrayBacked(StartReservation.class,
            listeners -> (world, request, confirmation) -> {
                for (var listener : listeners) if (!listener.reserve(world, request, confirmation)) return false;
                return true;
            });
    /** A host must ignore resolutions for requests it did not reserve. Delivered once, including veto and failure. */
    public static final Event<StartResolution> START_RESOLVED = EventFactory.createArrayBacked(StartResolution.class,
            listeners -> (world, request, started) -> {
                Throwable first = null;
                for (var listener : listeners) {
                    try { listener.resolve(world, request, started); }
                    catch (RuntimeException | Error error) {
                        if (first == null) first = error;
                        else if (first != error) first.addSuppressed(error);
                    }
                }
                if (first instanceof RuntimeException error) throw error;
                if (first instanceof Error error) throw error;
            });
    public static final Event<AllowStart> ALLOW_START = EventFactory.createArrayBacked(AllowStart.class,
            listeners -> (world, confirmation) -> {
                for (var listener : listeners) if (!listener.allow(world, confirmation)) return false;
                return true;
            });
    public static final Event<StartResult> START_CONFIRMED = EventFactory.createArrayBacked(StartResult.class,
            listeners -> (world, started) -> { for (var listener : listeners) listener.confirmed(world, started); });
    public static final Event<StartFailure> START_FAILED = EventFactory.createArrayBacked(StartFailure.class,
            listeners -> (world, failure) -> { for (var listener : listeners) listener.failed(world, failure); });
    public static final Event<StatusChange> STATUS_CHANGED = EventFactory.createArrayBacked(StatusChange.class,
            listeners -> (world, status) -> { for (var listener : listeners) listener.changed(world, status); });
    public static final Event<AllowEnd> ALLOW_GAME_END = EventFactory.createArrayBacked(AllowEnd.class,
            listeners -> (world, winner, looseEnds) -> {
                for (var listener : listeners) if (!listener.allow(world, winner, looseEnds)) return false;
                return true;
            });
    /** A direct stop has no custom winner. Veto before publishing any winner data. */
    public static final Event<AllowStop> ALLOW_STOP = EventFactory.createArrayBacked(AllowStop.class,
            listeners -> (world, winner) -> {
                for (var listener : listeners) if (!listener.allow(world, winner)) return false;
                return true;
            });
    public static final Event<AllowMeeting> ALLOW_MEETING_START = EventFactory.createArrayBacked(AllowMeeting.class,
            listeners -> (world, reporter) -> {
                for (var listener : listeners) if (!listener.allow(world, reporter)) return false;
                return true;
            });
    public static final Event<WorldAction> BEFORE_REFUGEE_SNAPSHOT = worldAction();
    public static final Event<WorldAction> BEFORE_INITIALIZE = worldAction();
    public static final Event<WorldAction> BEFORE_ROLE_RESET = worldAction();
    public static final Event<WorldAction> BEFORE_STOP = worldAction();
    public static final Event<WorldAction> AFTER_WIN_STATS = worldAction();
    public static final Event<PlayerAction> PLAYER_RESET = EventFactory.createArrayBacked(PlayerAction.class,
            listeners -> player -> { for (var listener : listeners) listener.run(player); });
    public static final Event<PlayerFlag> KEEP_START_POSITION = playerFlag();
    public static final Event<PlayerFlag> RESET_IN_PLACE = playerFlag();
    public static final Event<PlayerFlag> ON_CONFIRMED_ROSTER = playerFlag();
    public static final Event<ReplayGate> ALLOW_REPLAY = EventFactory.createArrayBacked(ReplayGate.class,
            listeners -> world -> {
                for (var listener : listeners) if (!listener.allow(world)) return false;
                return true;
            });
    public static final Event<PlayerOrder> SETTLEMENT_ORDER = EventFactory.createArrayBacked(PlayerOrder.class,
            listeners -> players -> { for (var listener : listeners) listener.sort(players); });

    public static final Event<Finalization> FINALIZE_ROUND = EventFactory.createArrayBacked(Finalization.class,
            listeners -> (world, scope) -> {
                for (var listener : listeners) if (!listener.begin(world, scope)) return false;
                return true;
            });

    private static Event<WorldAction> worldAction() {
        return EventFactory.createArrayBacked(WorldAction.class,
                listeners -> world -> { for (var listener : listeners) listener.run(world); });
    }

    private static Event<PlayerFlag> playerFlag() {
        return EventFactory.createArrayBacked(PlayerFlag.class, listeners -> player -> {
            for (var listener : listeners) if (listener.test(player)) return true;
            return false;
        });
    }
}
