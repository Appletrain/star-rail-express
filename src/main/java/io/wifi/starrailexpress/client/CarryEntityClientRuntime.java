// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.contract.client.PlayerPoseRenderRegistry;
import io.wifi.starrailexpress.contract.client.RoleViewEvents;
import io.wifi.starrailexpress.contract.role.CarryEntityApi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Physical-client runtime bridge for {@link CarryEntityApi}:
 * applies optional third-person carrier arm poses, hides carrier held items when requested,
 * applies optional first-person camera offsets for carried entities, and aligns container screen
 * blocking with server-side {@code CAN_OPEN_CONTAINER}.
 */
public final class CarryEntityClientRuntime {
    private static boolean installed = false;

    private CarryEntityClientRuntime() {}

    public static synchronized void install() {
        if (installed) return;
        installed = true;

        PlayerPoseRenderRegistry.AFTER_SETUP.register(CarryEntityClientRuntime::applyCarrierPose);
        PlayerPoseRenderRegistry.HIDE_HELD_ITEMS.register(CarryEntityClientRuntime::shouldHideCarrierHeldItems);
        RoleViewEvents.BLOCK_SCREEN.register(screen -> {
            if (!CarryEntityApi.hasProviders() || !(screen instanceof AbstractContainerScreen<?>)) return false;
            var player = Minecraft.getInstance().player;
            if (player == null) return false;
            var carried = CarryEntityApi.carriedBy(player);
            if (carried != null && (carried.profile().lockCarriedContainerAndHotbar() || carried.profile().lockCarriedInventory())) {
                return true;
            }
            var carrying = CarryEntityApi.carrying(player);
            return carrying != null && carrying.profile().blockCarrierContainers();
        });
        CameraEffects.register(new CameraEffects.Effect() {
            @Override
            public CameraEffects.Offset firstPerson(Entity entity) {
                if (!CarryEntityApi.hasProviders()) return CameraEffects.Offset.ZERO;
                var link = CarryEntityApi.carriedBy(entity);
                if (link == null) return CameraEffects.Offset.ZERO;
                Vec3 offset = link.profile().carriedCameraOffset();
                return offset == null || offset.equals(Vec3.ZERO)
                        ? CameraEffects.Offset.ZERO
                        : new CameraEffects.Offset(0.0F, 0.0F, offset);
            }
        });
    }

    private static void applyCarrierPose(PlayerModel<?> model, LivingEntity entity,
                                         float walk, float speed, float age, float yaw, float pitch) {
        if (!CarryEntityApi.hasProviders()) return;
        var link = CarryEntityApi.carrying(entity);
        if (link == null) return;
        switch (link.profile().carrierPose()) {
            case FRONT_HOLD -> {
                model.rightArm.xRot = -0.95F;
                model.leftArm.xRot = -0.95F;
                model.rightArm.yRot = -0.25F;
                model.leftArm.yRot = 0.25F;
                model.rightArm.zRot = 0.08F;
                model.leftArm.zRot = -0.08F;
                model.rightSleeve.copyFrom(model.rightArm);
                model.leftSleeve.copyFrom(model.leftArm);
            }
            case OVER_SHOULDER -> {
                model.rightArm.xRot = -2.25F;
                model.rightArm.yRot = -0.15F;
                model.rightArm.zRot = 0.12F;
                model.rightSleeve.copyFrom(model.rightArm);
            }
            case NONE, CUSTOM -> {}
        }
    }

    private static boolean shouldHideCarrierHeldItems(LivingEntity entity) {
        if (!CarryEntityApi.hasProviders()) return false;
        var link = CarryEntityApi.carrying(entity);
        return link != null && link.profile().hideCarrierHeldItems();
    }
}
