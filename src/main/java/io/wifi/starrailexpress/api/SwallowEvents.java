// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;

import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Living captives retain their role, independently of elimination and win population rules. */
public final class SwallowEvents {
    private SwallowEvents() {}

    private static Predicate<Player> swallowed = player -> false;

    public static void registerSwallowed(Predicate<Player> rule) {
        swallowed = swallowed.or(rule);
    }

    public static boolean isSwallowed(Player player) {
        return player != null && swallowed.test(player);
    }

    public enum SwallowPhase { ENTER, RELEASE, HOST_DEATH, DIGESTED }
    public interface SwallowChange {
        void changed(ServerPlayer captive, UUID host, SwallowPhase phase);
    }
    /** Fire on the server after updating the predicate, before entering spectator or after restoring play. */
    public static final Event<SwallowChange> SWALLOW_CHANGED = EventFactory.createArrayBacked(SwallowChange.class,
            listeners -> (player, host, phase) -> {
                for (var listener : listeners) listener.changed(player, host, phase);
            });

    public static void entered(ServerPlayer player, UUID host) {
        SWALLOW_CHANGED.invoker().changed(player, host, SwallowPhase.ENTER);
    }

    public static void released(ServerPlayer player, UUID host) {
        SWALLOW_CHANGED.invoker().changed(player, host, SwallowPhase.RELEASE);
    }

    public static void digested(ServerPlayer player, UUID host) {
        SWALLOW_CHANGED.invoker().changed(player, host, SwallowPhase.DIGESTED);
    }
}
