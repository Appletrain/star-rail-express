// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.role;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.server.level.ServerPlayer;
public class RoleTickers {
    public static void oldmanTick(ServerPlayer player, SREGameWorldComponent gameWorldComponent) {
        if (player == null || gameWorldComponent == null || !gameWorldComponent.isRunning()
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return;
        }
        var pmc = SREPlayerTaskComponent.KEY.getNullable(player);
        if (pmc != null && !pmc.tasks.isEmpty()
                && pmc.tasks.getOrDefault(SREPlayerTaskComponent.Task.EXERCISE, null) instanceof SREPlayerTaskComponent.ExerciseTask et) {
            et.timer = 0;
        }
    }
}
