// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.harpymodloader.events;
import io.wifi.starrailexpress.game.GameLifecycleManager;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.modifiers.SREModifier;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface ModifierAssigned {
    Event<ModifierAssigned> EVENT = createArrayBacked(ModifierAssigned.class, listeners -> (player, modifer) -> {
        var current = GameLifecycleManager.assignmentGuard(player.level());
        for (ModifierAssigned listener : listeners) {
            if (!current.getAsBoolean()) return;
            listener.assignModifier(player, modifer);
        }
    });
    void assignModifier(Player player, SREModifier modifier);
}
