// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.conspirator;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnGiveKillerBalance;
import io.wifi.starrailexpress.game.GameConstants;
import org.agmas.noellesroles.role.ModRoles;
public class ConspiratorKilledPlayer {
    public static void registerEvents() {
        OnGiveKillerBalance.EVENT.register((victim, killer, deathReason) -> {
            if (victim == null || killer == null || deathReason == null) {
                return 0;
            }
            final var gameWorldComponent = SREGameWorldComponent.KEY.get(victim.level());
            if (gameWorldComponent.isRole(killer, ModRoles.CONSPIRATOR)) {
                if ("heart_attack".equals(deathReason.getPath())) { return -GameConstants.getMoneyPerKill(); }
            }
            return 0;
        });
    }
}
