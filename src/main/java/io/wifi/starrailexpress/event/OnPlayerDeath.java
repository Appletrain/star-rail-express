// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface OnPlayerDeath {
    Event<OnPlayerDeath> EVENT = createArrayBacked(OnPlayerDeath.class, listeners -> (player, deathReason) -> {
        for (OnPlayerDeath listener : listeners) { listener.onPlayerDeath(player, deathReason); }
        return;
    });
    void onPlayerDeath(Player player, ResourceLocation deathReason);
}
