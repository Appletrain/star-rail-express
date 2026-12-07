// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.world.entity.Entity;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface IsPlayerPunchable {
    Event<IsPlayerPunchable> EVENT = createArrayBacked(IsPlayerPunchable.class, listeners -> player -> {
        for (IsPlayerPunchable listener : listeners) {
            if (listener.gotPunchable(player)) { return true; }
        }
        return false;
    });
    boolean gotPunchable(Entity player);
}
