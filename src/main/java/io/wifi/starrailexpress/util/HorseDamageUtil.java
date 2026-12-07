// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.content.entity.CanyuesaHorseEntity;
import org.agmas.noellesroles.content.entity.RainbowHorseEntity;
import org.agmas.noellesroles.content.entity.SuperPigHorseEntity;
public final class HorseDamageUtil {
    private HorseDamageUtil() {
    }
    public static boolean tryDamageHorse(Entity hitEntity, Player attacker, float damage, double maxRange) {
        if (!(hitEntity instanceof RainbowHorseEntity || hitEntity instanceof CanyuesaHorseEntity
                || hitEntity instanceof SuperPigHorseEntity)) { return false; }
        if (attacker != null && hitEntity.distanceToSqr(attacker) > maxRange * maxRange) { return false; }
        ((Horse) hitEntity).hurt(hitEntity.damageSources().generic(), damage);
        return true;
    }
}
