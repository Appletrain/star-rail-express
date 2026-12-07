// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.world.entity.player.Player;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface IsShootBackFire {
    Event<IsShootBackFire> EVENT = createArrayBacked(IsShootBackFire.class, listeners -> (player, target) -> {
        for (IsShootBackFire listener : listeners) {
            if (listener.isShootBackFire(player, target)) { return true; }
        }
        return false;
    });
    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    boolean isShootBackFire(Player player, Player target);
}
