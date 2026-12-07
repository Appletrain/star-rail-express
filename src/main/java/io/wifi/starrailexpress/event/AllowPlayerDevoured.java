// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.world.entity.player.Player;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface AllowPlayerDevoured {
    Event<AllowPlayerDevoured> EVENT = createArrayBacked(AllowPlayerDevoured.class, listeners -> (devourer, target) -> {
        for (AllowPlayerDevoured listener : listeners) {
            if (!listener.allowDevoured(devourer, target)) { return false; }
        }
        return true;
    });
    boolean allowDevoured(Player devourer, Player target);
}
