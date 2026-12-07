// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.scene;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import java.util.Set;
public final class SceneRoleAccess {
    private SceneRoleAccess() {
    }
    public static SRERole roleOf(Player player) {
        try {
            return SRERoleWorldComponent.KEY.get(player.level()).getRole(player);
        } catch (Exception e) { return null; }
    }
    public static boolean isKillerOrNeutral(Player player) {
        SRERole role = roleOf(player);
        return role != null && (role.canUseKiller() || role.isNeutrals() || role.isNeutralForKiller());
    }
    public static boolean canEnterRestricted(Player player, Set<ResourceLocation> allowedRoleIds) {
        if (player.isCreative() || player.isSpectator()) { return true; }
        if (isKillerOrNeutral(player)) { return true; }
        if (allowedRoleIds != null && !allowedRoleIds.isEmpty()) {
            SRERole role = roleOf(player);
            if (role != null) { return allowedRoleIds.contains(role.identifier()); }
        }
        return false;
    }
}
