// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.registry;

import io.wifi.starrailexpress.contract.match.PlayerRuleEvents;
import io.wifi.starrailexpress.contract.role.CarryEntityApi;
import io.wifi.starrailexpress.contract.role.RoleBehaviorEvents;
import io.wifi.starrailexpress.event.CanCollideWith;
import io.wifi.starrailexpress.rules.CollisionRules;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * Common-side runtime bridge connecting {@link CarryEntityApi} providers to SRE's atomic
 * behavior, interaction, and collision contracts.
 *
 * <p>Collision predicates are attached lazily on the first provider registration so rounds
 * without carry mechanics pay zero hot-path collision cost.
 */
public final class CarryEntityRuntime {
    private static boolean installed = false;
    private static boolean collisionInstalled = false;

    private CarryEntityRuntime() {}

    public static synchronized void install() {
        if (installed) return;
        installed = true;

        RoleBehaviorEvents.KEEP_NO_PHYSICS.register(player -> {
            if (!CarryEntityApi.hasProviders()) return false;
            var link = CarryEntityApi.carriedBy(player);
            return link != null && link.profile().lockCarriedPhysics();
        });
        RoleBehaviorEvents.LOCK_TRAVEL.register(player -> {
            if (!CarryEntityApi.hasProviders()) return false;
            var link = CarryEntityApi.carriedBy(player);
            return link != null && link.profile().lockCarriedTravel();
        });
        RoleBehaviorEvents.LOCK_INVENTORY.register(player -> {
            if (!CarryEntityApi.hasProviders()) return false;
            var link = CarryEntityApi.carriedBy(player);
            return link != null && link.profile().lockCarriedInventory();
        });
        RoleBehaviorEvents.LOCK_CONTAINER_AND_VEHICLE.register(player -> {
            if (!CarryEntityApi.hasProviders()) return false;
            var link = CarryEntityApi.carriedBy(player);
            return link != null && link.profile().lockCarriedContainerAndHotbar();
        });
        RoleBehaviorEvents.CAN_OPEN_CONTAINER.register((player, menu) -> {
            if (!CarryEntityApi.hasProviders()) return true;
            var carried = CarryEntityApi.carriedBy(player);
            if (carried != null && (carried.profile().lockCarriedContainerAndHotbar() || carried.profile().lockCarriedInventory())) {
                return false;
            }
            var carrying = CarryEntityApi.carrying(player);
            return carrying == null || !carrying.profile().blockCarrierContainers();
        });

        PlayerRuleEvents.ALLOW_USE_ITEM.register((player, hand, stack) -> !blocksCarriedInteraction(player));
        PlayerRuleEvents.ALLOW_USE_BLOCK.register((player, level, pos, hand) -> !blocksCarriedInteraction(player));
        PlayerRuleEvents.ALLOW_INTERACT_ENTITY.register((player, target, hand) -> !blocksCarriedInteraction(player));
        PlayerRuleEvents.ALLOW_ATTACK_ENTITY.register((player, target) -> !blocksCarriedInteraction(player));

        PlayerRuleEvents.LOCK_MOVEMENT_INPUT.register(CarryEntityRuntime::blocksCarriedMovementInput);
        PlayerRuleEvents.LOCK_JUMP_INPUT.register(CarryEntityRuntime::blocksCarriedMovementInput);
        PlayerRuleEvents.LOCK_SNEAK_INPUT.register(CarryEntityRuntime::blocksCarriedMovementInput);

        CarryEntityApi.onFirstProvider(CarryEntityRuntime::installCollisionHooks);
    }

    private static synchronized void installCollisionHooks() {
        if (collisionInstalled) return;
        collisionInstalled = true;

        CollisionRules.notPushable.add(CarryEntityRuntime::isPushDisabledCarried);
        CollisionRules.noPush.add(CarryEntityRuntime::isPushDisabledCarried);
        CollisionRules.cantPushableBy.add(CarryEntityRuntime::isPushDisabledCarried);
        CanCollideWith.ENTITY.register((self, other) -> isSameCarryPairWithoutCollision(self, other)
                ? TrueFalseResult.FALSE : TrueFalseResult.PASS);
    }

    private static boolean blocksCarriedInteraction(Entity entity) {
        if (!CarryEntityApi.hasProviders()) return false;
        var link = CarryEntityApi.carriedBy(entity);
        return link != null && link.profile().lockCarriedInteractions();
    }

    private static boolean blocksCarriedMovementInput(Entity entity) {
        if (!CarryEntityApi.hasProviders()) return false;
        var link = CarryEntityApi.carriedBy(entity);
        return link != null && link.profile().lockCarriedMovementInput();
    }

    private static boolean isPushDisabledCarried(Entity entity) {
        if (!CarryEntityApi.hasProviders()) return false;
        var link = CarryEntityApi.carriedBy(entity);
        return link != null && link.profile().disablePushAndCollision();
    }

    private static boolean isSameCarryPairWithoutCollision(Entity self, Entity other) {
        if (!CarryEntityApi.hasProviders() || self == null || other == null) return false;
        var selfCarried = CarryEntityApi.carriedBy(self);
        if (selfCarried != null && selfCarried.profile().disablePushAndCollision()) {
            return true;
        }
        var otherCarried = CarryEntityApi.carriedBy(other);
        if (otherCarried != null && otherCarried.profile().disablePushAndCollision()) {
            return true;
        }
        if (self instanceof LivingEntity carrier) {
            var link = CarryEntityApi.carrying(carrier);
            return link != null && link.profile().disablePushAndCollision() && link.carried() == other;
        }
        return false;
    }
}
