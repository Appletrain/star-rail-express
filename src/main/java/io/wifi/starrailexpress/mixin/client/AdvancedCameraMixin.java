// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;
import net.exmo.sre.camera.client.AdvancedCameraDirector;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Camera.class)
public abstract class AdvancedCameraMixin {
    @Shadow
    public abstract void setPosition(Vec3 vec3);
    @Shadow
    protected abstract void setRotation(float yRot, float xRot);
    @Inject(method = "setup", at = @At(value = "INVOKE",
            shift = At.Shift.BEFORE, target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"), cancellable = true)
    public void sre$advancedCameraSetup(BlockGetter blockGetter, Entity entity, boolean detached,
                                        boolean thirdPersonReverse, float partialTick, CallbackInfo ci) {
        if (AdvancedCameraDirector.shouldOverride()) {
            setRotation(AdvancedCameraDirector.getYaw(partialTick), AdvancedCameraDirector.getPitch(partialTick));
            setPosition(AdvancedCameraDirector.getCameraPos(partialTick));
            ci.cancel();
        }
    }
}
