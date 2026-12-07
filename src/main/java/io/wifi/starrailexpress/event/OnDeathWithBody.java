// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface OnDeathWithBody {
    Event<OnDeathWithBody> EVENT = createArrayBacked(OnDeathWithBody.class, listeners -> (victim, killer, deathReason, body) -> {
                for (OnDeathWithBody listener : listeners) { listener.onDeathWithBody(victim, killer, deathReason,body); }
            });
    void onDeathWithBody(Player victim, Player killer, ResourceLocation deathReason,PlayerBodyEntity body);
}
