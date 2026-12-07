// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface AfterShieldAllowPlayerDeath {
    Event<AfterShieldAllowPlayerDeath> EVENT = createArrayBacked(AfterShieldAllowPlayerDeath.class, listeners -> (player, deathReason) -> {
        for (AfterShieldAllowPlayerDeath listener : listeners) {
            if (!listener.allowDeath(player, deathReason)) { return false; }
        }
        return true;
    });
    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    boolean allowDeath(Player player, ResourceLocation deathReason);
}
