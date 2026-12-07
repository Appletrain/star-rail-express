// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.world.entity.player.Player;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface AllowPlayerControlled {
    Event<AllowPlayerControlled> EVENT = createArrayBacked(AllowPlayerControlled.class, listeners -> (controller, target) -> {
        for (AllowPlayerControlled listener : listeners) {
            if (!listener.allowControlled(controller, target)) { return false; }
        }
        return true;
    });
    boolean allowControlled(Player controller, Player target);
}
