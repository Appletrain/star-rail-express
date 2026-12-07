// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import io.wifi.starrailexpress.util.TrueFalseResult;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface OnKillPlayerTriggered {
    Event<OnKillPlayerTriggered> EVENT = createArrayBacked(OnKillPlayerTriggered.class,
            listeners -> (victim, spawnBody, _killer, deathReasosn, forceKill) -> {
                for (OnKillPlayerTriggered listener : listeners) {
                    var a = listener.onKillPlayerTriggered(victim, spawnBody, _killer, deathReasosn, forceKill);
                    if (a != null && !a.isPass())
                        return a;
                }
                return TrueFalseResult.PASS;
            });
    TrueFalseResult onKillPlayerTriggered(Player victim, boolean spawnBody, @Nullable Player killer,
            ResourceLocation deathReason, boolean forceDeath);
}
