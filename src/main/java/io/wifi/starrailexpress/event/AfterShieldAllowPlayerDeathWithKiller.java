// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface AfterShieldAllowPlayerDeathWithKiller {
    Event<AfterShieldAllowPlayerDeathWithKiller> EVENT = createArrayBacked(AfterShieldAllowPlayerDeathWithKiller.class,
            listeners -> (player, killer, deathReason) -> {
                for (AfterShieldAllowPlayerDeathWithKiller listener : listeners) {
                    if (!listener.allowDeath(player, killer, deathReason)) { return false; }
                }
                return true;
            });
    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    boolean allowDeath(Player player, Player killer, ResourceLocation deathReason);
}
