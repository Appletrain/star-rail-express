package org.agmas.noellesroles.init;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;

import io.wifi.starrailexpress.api.RoleMethodDispatcher;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameConstants;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.role.ModRoles;

public final class RoleAssignmentService {
    private RoleAssignmentService() {}

    public static void assign(ServerPlayer player, SRERole role) {
        RoleInitialItems.addInitialItemsForRole(player, role);
        var ability = SREAbilityPlayerComponent.KEY.get(player);
        ability.init(false);
        ability.cooldown = initialCooldown(role);
        if (role.identifier().equals(ModRoles.EXAMPLER_ID)) ability.status = 0;
        int initialCoin = role.getInitialCoinCount();
        if (initialCoin >= 0) {
            var shop = SREPlayerShopComponent.KEY.get(player);
            try (var ignored = shop.classify(LedgerCategory.INITIAL_GRANT)) {
                shop.setBalance(initialCoin);
            }
        }
        RoleMethodDispatcher.onInit(role, player.getServer(), player);
    }

    private static int initialCooldown(SRERole role) {
        var id = role.identifier();
        if (id.equals(ModRoles.EXAMPLER_ID) || id.equals(ModRoles.WAYFARER_ID) || id.equals(ModRoles.WIND_YAOSE_ID)
                || id.equals(ModRoles.ACCOUNTANT.identifier()) || id.equals(ModRoles.ALCHEMIST.identifier())
                || id.equals(TMMRoles.KILLER.identifier()) || id.equals(TMMRoles.VIGILANTE.identifier())
                || id.equals(ModRoles.SHERIFF_ID) || id.equals(ModRoles.ATTENDANT.identifier())
                || id.equals(ModRoles.BROADCASTER_ID)) return 0;
        if (id.equals(ModRoles.VOODOO_ID)) return 100 * 20;
        var config = NoellesRolesConfig.HANDLER != null ? NoellesRolesConfig.HANDLER.instance() : null;
        return config != null ? config.generalCooldownTicks : GameConstants.getInTicks(0, 30);
    }
}
