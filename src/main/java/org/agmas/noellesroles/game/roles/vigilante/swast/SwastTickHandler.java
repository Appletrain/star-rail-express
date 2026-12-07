// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.vigilante.swast;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.SRERole.MoodType;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import org.agmas.noellesroles.init.ModEffects;
public final class SwastTickHandler {
    private static final float CROWD_RANGE = 5.0f;
    private SwastTickHandler() {
    }
    public static void serverTick(ServerPlayer player, SREGameWorldComponent gameComponent) {
        if (player == null || gameComponent == null || !gameComponent.isRunning()) {
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) {
            return;
        }
        SRERole role = gameComponent.getRole(player);
        if (role == null || !role.getMoodType().equals(MoodType.REAL)) {
            return;
        }
        if (!hasNearbyAliveSurvivalPlayer(player.serverLevel(), player)) {
            MobEffectInstance existing = player.getEffect(ModEffects.MOOD_DRAIN_IMMUNITY);
            if (existing == null || existing.getDuration() <= 2) {
                player.addEffect(new MobEffectInstance(ModEffects.MOOD_DRAIN_IMMUNITY, 4, 0, false, false, false));
            }
        }
    }
    private static boolean hasNearbyAliveSurvivalPlayer(ServerLevel world, ServerPlayer self) {
        float rangeSq = CROWD_RANGE * CROWD_RANGE;
        for (ServerPlayer other : world.players()) {
            if (other == self) { continue; }
            if (!GameUtils.isPlayerAliveAndSurvival(other)) { continue; }
            if (other.distanceToSqr(self) <= rangeSq) { return true; }
        }
        return false;
    }
}
