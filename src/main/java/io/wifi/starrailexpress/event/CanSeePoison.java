// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.world.entity.Entity;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface CanSeePoison {
    Event<CanSeePoison> EVENT = createArrayBacked(CanSeePoison.class, listeners -> player -> {
        for (CanSeePoison listener : listeners) {
            if (listener.visible(player)) { return true; }
        }
        return false;
    });
    boolean visible(Entity player);
}
