// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.level.ServerPlayer;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface OnPlayerKilledPlayer {
    public static enum DeathReason {
        GUN_SHOOT, KNIFE, UNKNOWN, OTHER, GRENADE, BAT, POISON, ARROW, TRIDENT
    }
    /** Attributed hit. Shield and role checks may still prevent death. */
    Event<OnPlayerKilledPlayer> EVENT = create();
    /** Other-player kills only, after spectator transition and before OnPlayerDeath cleanup. */
    Event<OnPlayerKilledPlayer> CONFIRMED = create();

    private static Event<OnPlayerKilledPlayer> create() {
        return createArrayBacked(OnPlayerKilledPlayer.class, listeners -> (victim, killer, reason) -> {
            for (OnPlayerKilledPlayer listener : listeners) { listener.playerKilled(victim, killer, reason); }
        });
    }

    void playerKilled(ServerPlayer victim, ServerPlayer killer, DeathReason reason);
}
