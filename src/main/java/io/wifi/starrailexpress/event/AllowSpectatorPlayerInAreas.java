// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.world.entity.player.Player;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface AllowSpectatorPlayerInAreas {
    Event<AllowSpectatorPlayerInAreas> EVENT = createArrayBacked(AllowSpectatorPlayerInAreas.class, listeners -> (player) -> {
        for (AllowSpectatorPlayerInAreas listener : listeners) {
            if (listener.allowInAreas(player)) { return true; }
        }
        return false;
    });
    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    boolean allowInAreas(Player player);
}
