// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.harpymodloader.events;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.game.GameLifecycleManager;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.init.RoleAssignmentService;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface ModdedRoleAssigned {
    Event<ModdedRoleAssigned> EVENT = createArrayBacked(ModdedRoleAssigned.class, listeners -> (player, role) -> {
        var current = GameLifecycleManager.assignmentGuard(player.level());
        if (!current.getAsBoolean()) return;
        RoleAssignmentService.assign(player, role);
        for (ModdedRoleAssigned listener : listeners) {
            if (!current.getAsBoolean()) return;
            listener.assignModdedRole(player, role);
        }
    });
    void assignModdedRole(ServerPlayer player, SRERole role);
}
