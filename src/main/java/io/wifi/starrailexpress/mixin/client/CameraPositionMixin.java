// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;
import io.wifi.starrailexpress.content.block.SecurityMonitorBlock;
import net.minecraft.client.Camera;
import io.wifi.starrailexpress.client.CameraEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Camera.class)
public abstract class CameraPositionMixin {
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Inject(method = "setup", at = @At("RETURN"))
    private void sre$firstPersonEffects(BlockGetter area, Entity entity, boolean thirdPerson, boolean inverse, float partialTick, CallbackInfo ci) {
        if (thirdPerson) return;
        var offset = CameraEffects.firstPerson(entity);
        if (offset == CameraEffects.Offset.ZERO) return;
        Camera camera = (Camera) (Object) this;
        setRotation(camera.getYRot() + offset.yaw(), Math.clamp(camera.getXRot() + offset.pitch(), -90f, 90f));
        setPosition(camera.getPosition().add(offset.position()));
    }
    @Shadow public abstract void setPosition(Vec3 vec3);
    @Shadow @Final private BlockPos.MutableBlockPos blockPosition;
    @Inject(method = "setup", at = @At(value = "INVOKE",
            shift = At.Shift.BEFORE, target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"), cancellable = true)
    public void setupCamera(BlockGetter blockGetter, Entity entity, boolean bl, boolean bl2, float f, CallbackInfo ci) {
        if (SecurityMonitorBlock.setupCameraMod((Camera) (Object) this, blockGetter, entity, bl, bl2, f)) { ci.cancel(); }
    }
}
