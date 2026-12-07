// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface ShouldReloadDerringer {
    Event<ShouldReloadDerringer> EVENT = createArrayBacked(ShouldReloadDerringer.class,
            listeners -> (victim, killer, deathReason) -> {
                for (ShouldReloadDerringer listener : listeners) {
                    var result = listener.shouldReload(victim, killer, deathReason);
                    if (result != null && result != TrueFalseResult.PASS) { return result; }
                }
                return TrueFalseResult.PASS;
            });
    TrueFalseResult shouldReload(Player victim, Player killer, ResourceLocation deathReason);
}
