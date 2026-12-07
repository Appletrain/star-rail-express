// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.world.entity.Entity;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface DisallowPlayerOpenDoor {
    Event<DisallowPlayerOpenDoor> EVENT = createArrayBacked(DisallowPlayerOpenDoor.class, listeners -> player -> {
        for (DisallowPlayerOpenDoor listener : listeners) {
            if (listener.cantOpen(player)) { return true; }
        }
        return false;
    });
    boolean cantOpen(Entity player);
}
