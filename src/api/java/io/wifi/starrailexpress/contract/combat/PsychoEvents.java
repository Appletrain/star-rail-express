package io.wifi.starrailexpress.contract.combat;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

public final class PsychoEvents {
    private PsychoEvents() {}

    public interface Duration { int ticks(Player player, int current); }
    public interface Grant { @Nullable Boolean grant(Player player); }
    public interface Lifecycle { void accept(Player player); }
    public interface Stop { boolean stop(Player player); }

    public static final Event<Duration> DURATION = EventFactory.createArrayBacked(Duration.class,
            handlers -> (player, ticks) -> {
                for (var handler : handlers) ticks = handler.ticks(player, ticks);
                return ticks;
            });
    /** Null delegates to the original role. False rejects starting the effect. */
    public static final Event<Grant> GRANT_ITEM = EventFactory.createArrayBacked(Grant.class,
            handlers -> player -> {
                for (var handler : handlers) {
                    Boolean result = handler.grant(player);
                    if (result != null) return result;
                }
                return null;
            });
    public static final Event<Stop> SHOULD_STOP = EventFactory.createArrayBacked(Stop.class,
            handlers -> player -> {
                for (var handler : handlers) if (handler.stop(player)) return true;
                return false;
            });
    public static final Event<Lifecycle> STARTED = lifecycle();
    public static final Event<Lifecycle> STOPPED = lifecycle();

    private static Event<Lifecycle> lifecycle() {
        return EventFactory.createArrayBacked(Lifecycle.class, handlers -> player -> {
            for (var handler : handlers) handler.accept(player);
        });
    }
}
