// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.watcher;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
public class WatcherRole extends SRERole {
    public WatcherRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
    }
    @Override public void onFinishQuest(Player player, String quest) {
        if (player == null || player.level().isClientSide()) { return; }
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(player.level());
        if (gw != null && gw.isRunning() && GameUtils.isPlayerAliveAndSurvival(player)) {
            SREPlayerShopComponent.KEY.get(player).award(25, LedgerCategory.MODIFIER_EFFECT);
        }
    }
}
