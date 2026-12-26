// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface OnPlayerKilledPlayerIdentifier {
    /** Attributed hit. Shield and role checks may still prevent death. */
    Event<OnPlayerKilledPlayerIdentifier> EVENT = create();
    /** Other-player kills only, after spectator transition and before OnPlayerDeath cleanup. */
    Event<OnPlayerKilledPlayerIdentifier> CONFIRMED = create();

    private static Event<OnPlayerKilledPlayerIdentifier> create() {
        return createArrayBacked(OnPlayerKilledPlayerIdentifier.class, listeners -> (victim, killer, reason) -> {
            for (OnPlayerKilledPlayerIdentifier listener : listeners) { listener.playerKilled(victim, killer, reason); }
        });
    }

    void playerKilled(ServerPlayer victim, ServerPlayer killer, ResourceLocation reason);
}
