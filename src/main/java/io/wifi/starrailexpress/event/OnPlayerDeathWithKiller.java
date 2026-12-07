// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface OnPlayerDeathWithKiller {
    Event<OnPlayerDeathWithKiller> EVENT = createArrayBacked(OnPlayerDeathWithKiller.class,
            listeners -> (player, killer, deathReason) -> {
                for (OnPlayerDeathWithKiller listener : listeners) { listener.onPlayerDeath(player, killer, deathReason); }
                return;
            });
    void onPlayerDeath(Player player, @Nullable Player killer, ResourceLocation deathReason);
}
