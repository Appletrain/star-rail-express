// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.harpymodloader.events;
import io.wifi.starrailexpress.api.RoleMethodDispatcher;
import io.wifi.starrailexpress.api.SRERole;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.init.RoleInitialItems;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface ModdedRoleAssigned {
    Event<ModdedRoleAssigned> EVENT = createArrayBacked(ModdedRoleAssigned.class, listeners -> (player, role) -> {
        RoleInitialItems.addInitialItemsForRole(player, role);
        if (player instanceof ServerPlayer serverPlayer) {
            RoleMethodDispatcher.onInit(role, serverPlayer.getServer(), serverPlayer);
        }
        for (ModdedRoleAssigned listener : listeners) { listener.assignModdedRole(player, role); }
    });
    void assignModdedRole(ServerPlayer player, SRERole role);
}
