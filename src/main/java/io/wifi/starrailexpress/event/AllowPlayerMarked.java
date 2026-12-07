// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.world.entity.player.Player;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface AllowPlayerMarked {
    Event<AllowPlayerMarked> EVENT = createArrayBacked(AllowPlayerMarked.class, listeners -> (marker, target) -> {
        for (AllowPlayerMarked listener : listeners) {
            if (!listener.allowMarked(marker, target)) { return false; }
        }
        return true;
    });
    boolean allowMarked(Player marker, Player target);
}
