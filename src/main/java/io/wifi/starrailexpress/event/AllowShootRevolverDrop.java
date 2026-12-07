// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.world.entity.player.Player;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface AllowShootRevolverDrop {
    Event<AllowShootRevolverDrop> EVENT = createArrayBacked(AllowShootRevolverDrop.class, listeners -> (player, target) -> {
                for (AllowShootRevolverDrop listener : listeners) {
                    var re = listener.allowDrop(player, target);
                    if (re != null && re != TrueFalseResult.PASS) { return re; }
                }
                return TrueFalseResult.PASS;
            });
    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    TrueFalseResult allowDrop(Player player, Player target);
}
