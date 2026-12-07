// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;

import net.fabricmc.fabric.api.event.Event;
import net.minecraft.world.entity.player.Player;

import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;

public interface AllowOobImmunity {
    Event<AllowOobImmunity> EVENT = createArrayBacked(AllowOobImmunity.class, listeners -> (player) -> {
        for (AllowOobImmunity listener : listeners) {
            if (listener.allowOobImmunity(player)) {
                return true;
            }
        }
        return false;
    });

    boolean allowOobImmunity(Player player);
}
