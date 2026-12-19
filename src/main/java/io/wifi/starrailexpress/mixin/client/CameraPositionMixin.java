// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;
import io.wifi.starrailexpress.client.RoleClientAssets;
import io.wifi.starrailexpress.content.block.SecurityMonitorBlock;
import net.minecraft.client.Camera;
import io.wifi.starrailexpress.client.CameraEffects;
import io.wifi.starrailexpress.contract.client.ClientCameraCutRegistry;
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
    @Shadow private boolean detached;
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Inject(method = "setup", at = @At("RETURN"))
    private void sre$firstPersonEffects(BlockGetter area, Entity entity, boolean thirdPerson, boolean inverse, float partialTick, CallbackInfo ci) {
        var shot = ClientCameraCutRegistry.shot(partialTick);
        if (shot != null) {
            setPosition(shot.position());
            if (!shot.keepRotation()) setRotation(shot.yaw(), shot.pitch());
            return;
        }
        for (var controller : RoleClientAssets.controllers()) {
            var remote = controller.camera(entity, partialTick);
            if (remote == null) continue;
            detached = true;
            setPosition(remote.position());
            if (!remote.keepRotation()) setRotation(remote.yaw(), remote.pitch());
            return;
        }
        if (thirdPerson) return;
        var impulse = ClientCameraCutRegistry.impulse(entity, partialTick);
        var offset = CameraEffects.firstPerson(entity);
        if (offset == CameraEffects.Offset.ZERO && impulse == null) return;
        Camera camera = (Camera) (Object) this;
        float yaw = camera.getYRot() + offset.yaw() + (impulse == null ? 0 : impulse.yaw());
        float pitch = camera.getXRot() + offset.pitch() + (impulse == null ? 0 : impulse.pitch());
        setRotation(yaw, Math.clamp(pitch, -90f, 90f));
        if (offset != CameraEffects.Offset.ZERO) setPosition(camera.getPosition().add(offset.position()));
    }
    @Shadow public abstract void setPosition(Vec3 vec3);
    @Shadow @Final private BlockPos.MutableBlockPos blockPosition;
    @Inject(method = "setup", at = @At(value = "INVOKE",
            shift = At.Shift.BEFORE, target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"), cancellable = true)
    public void setupCamera(BlockGetter blockGetter, Entity entity, boolean bl, boolean bl2, float f, CallbackInfo ci) {
        if (SecurityMonitorBlock.setupCameraMod((Camera) (Object) this, blockGetter, entity, bl, bl2, f)) { ci.cancel(); }
    }
}
