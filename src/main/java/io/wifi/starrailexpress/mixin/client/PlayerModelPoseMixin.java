// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;

import io.wifi.starrailexpress.contract.client.PlayerPoseRenderRegistry;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
public abstract class PlayerModelPoseMixin<T extends LivingEntity> {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void sre$beforeSetup(
            T entity,
            float walk,
            float speed,
            float age,
            float yaw,
            float pitch,
            CallbackInfo ci
    ) {
        PlayerPoseRenderRegistry.BEFORE_SETUP.invoker().apply((PlayerModel<?>) (Object) this, entity, walk, speed, age, yaw, pitch);
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void sre$afterSetup(
            T entity,
            float walk,
            float speed,
            float age,
            float yaw,
            float pitch,
            CallbackInfo ci
    ) {
        PlayerPoseRenderRegistry.AFTER_SETUP.invoker().apply((PlayerModel<?>) (Object) this, entity, walk, speed, age, yaw, pitch);
    }
}
