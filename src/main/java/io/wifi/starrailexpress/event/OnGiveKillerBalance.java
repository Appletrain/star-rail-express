// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface OnGiveKillerBalance {
    Event<OnGiveKillerBalance> EVENT = createArrayBacked(OnGiveKillerBalance.class,
            listeners -> (victim, killer, deathReason) -> {
                int balance = 0;
                for (OnGiveKillerBalance listener : listeners) {
                    balance += listener.onGiveKillerBalance(victim, killer, deathReason);
                }
                return balance;
            });
    int onGiveKillerBalance(Player victim, Player killer, ResourceLocation deathReason);
}
