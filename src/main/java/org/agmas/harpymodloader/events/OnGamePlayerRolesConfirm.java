// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.harpymodloader.events;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.game.GameLifecycleManager;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import java.util.Map;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface OnGamePlayerRolesConfirm {
    Event<OnGamePlayerRolesConfirm> EVENT = createArrayBacked(OnGamePlayerRolesConfirm.class,
            listeners -> (serverWorld, roleAssignments) -> {
                var current = GameLifecycleManager.assignmentGuard(serverWorld);
                for (OnGamePlayerRolesConfirm listener : listeners) {
                    if (!current.getAsBoolean()) return;
                    listener.beforeAssignRole(serverWorld, roleAssignments);
                }
            });
    void beforeAssignRole(ServerLevel serverWorld, Map<Player, SRERole> roleAssignments);
}
