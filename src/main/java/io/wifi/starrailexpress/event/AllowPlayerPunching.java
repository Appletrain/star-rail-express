// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.world.entity.player.Player;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface AllowPlayerPunching {
    Event<AllowPlayerPunching> EVENT = createArrayBacked(AllowPlayerPunching.class, listeners -> player -> {
        for (AllowPlayerPunching listener : listeners) {
            if (listener.allowPunching(player)) { return true; }
        }
        return false;
    });
    boolean allowPunching(Player player);
}
