// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.event.CanCollideWith;
import io.wifi.starrailexpress.util.CollisionRuntimeCache;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import java.util.Random;

public class PlayerMountainHandler {
    public static boolean isOnOneHead(Player player, Player other) {
        AABB playerBox = player.getBoundingBox();
        AABB otherBox = other.getBoundingBox();
        if (playerBox.minY < otherBox.maxY - 0.1) {
            return false;
        }
        return playerBox.minX < otherBox.maxX && playerBox.maxX > otherBox.minX
                && playerBox.minZ < otherBox.maxZ && playerBox.maxZ > otherBox.minZ;
    }

    public static Random random = new Random();

    public static void pushApart(Player a, Player b, double force) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        long time = a.level().getGameTime();
        if (dist < 0.01) {
            dx = 1d * (time / 10 % 2 == 1 ? 1d : -1d);
            dz = 1d * (time / 10 % 2 == 0 ? 1d : -1d);
        } else {
            dx /= dist;
            dz /= dist;
        }
        a.push(dx * force, 0.0, dz * force);
        b.push(-dx * force, 0.0, -dz * force);
    }

    static final double pushForce = 0.05;

    public static void register() {
        CanCollideWith.PLAYER.register((player, entity) -> {
            if (!(entity instanceof Player other)) {
                return TrueFalseResult.PASS;
            }
            if (!SREConfig.instance().disablePlayerMountain) {
                return TrueFalseResult.PASS;
            }
            AABB playerBox = player.getBoundingBox();
            AABB otherBox = other.getBoundingBox();
            // Fast vertical reject: 99.9%+ of horizontal collisions are on the same floor.
            if (playerBox.minY < otherBox.maxY - 0.1 && otherBox.minY < playerBox.maxY - 0.1) {
                return TrueFalseResult.PASS;
            }
            if (playerBox.minX >= otherBox.maxX || playerBox.maxX <= otherBox.minX
                    || playerBox.minZ >= otherBox.maxZ || playerBox.maxZ <= otherBox.minZ) {
                return TrueFalseResult.PASS;
            }
            if (CollisionRuntimeCache.isGameRunning(player)) {
                pushApart(player, other, pushForce);
                player.setLastHurtByPlayer(other);
                other.setLastHurtByPlayer(player);
                return TrueFalseResult.FALSE;
            }
            return TrueFalseResult.PASS;
        });
    }
}

