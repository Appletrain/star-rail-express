// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
public class CanCollideWith {
    public static Event<CollidePlayerEvent> PLAYER = EventFactory.createArrayBacked(CollidePlayerEvent.class,
            listeners -> (player, target) -> {
                for (var listener : listeners) {
                    var re = listener.allowCollideWith(player, target);
                    if (re != null && re != TrueFalseResult.PASS) { return re; }
                }
                return TrueFalseResult.PASS;
            });
    public static Event<CollideEntityEvent> ENTITY = EventFactory.createArrayBacked(CollideEntityEvent.class,
            listeners -> (player, target) -> {
                for (var listener : listeners) {
                    var re = listener.allowCollideWith(player, target);
                    if (re != null && re != TrueFalseResult.PASS) { return re; }
                }
                return TrueFalseResult.PASS;
            });
    public static interface CollideEntityEvent { TrueFalseResult allowCollideWith(Entity entity, Entity entity2); }
    public static interface CollidePlayerEvent { TrueFalseResult allowCollideWith(Player player, Entity entity); }
}
