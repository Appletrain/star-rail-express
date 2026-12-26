// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.utils;

import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

public final class PlayerAim {
    private PlayerAim() {}

    /** Use current player positions, including players who have just moved between entity sections. */
    public static @Nullable Player find(Player user, double range, Predicate<Player> allowed) {
        var start = user.getEyePosition();
        var end = start.add(user.getViewVector(1.0F).scale(range));
        Player nearest = null;
        double nearestHit = Double.POSITIVE_INFINITY;
        for (Player target : user.level().players()) {
            if (target == user || !target.isAlive() || target.isSpectator() || target.isCreative()
                    || user.distanceToSqr(target) > range * range) continue;
            var box = target.getBoundingBox().inflate(target.getPickRadius());
            var hit = box.contains(start) ? start : box.clip(start, end).orElse(null);
            if (hit == null) continue;
            double distance = start.distanceToSqr(hit);
            if (distance < nearestHit && GameUtils.isPlayerAliveAndSurvival(target) && allowed.test(target)) {
                nearest = target;
                nearestHit = distance;
            }
        }
        return nearest;
    }
}
