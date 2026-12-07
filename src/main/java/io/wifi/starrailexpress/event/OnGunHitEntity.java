// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;

import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;

public interface OnGunHitEntity {
    Event<OnGunHitEntity> EVENT = createArrayBacked(OnGunHitEntity.class, listeners -> (shooter, target, stack) -> {
        for (OnGunHitEntity listener : listeners) {
            if (listener.onGunHit(shooter, target, stack)) {
                return true;
            }
        }
        return false;
    });

    boolean onGunHit(ServerPlayer shooter, Entity target, ItemStack stack);
}
