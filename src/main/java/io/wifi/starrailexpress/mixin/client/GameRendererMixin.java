// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;
import io.wifi.starrailexpress.contract.client.RoleViewEvents;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.ScopeOverlayRenderer;
import io.wifi.starrailexpress.compat.IrisHelper;
import io.wifi.starrailexpress.util.AdventureUsable;
import net.exmo.sre.EXSREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Abilities;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Shadow
    @Final
    Minecraft minecraft;
    @WrapOperation(method = "shouldRenderBlockOutline", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Abilities;mayBuild:Z"))
    public boolean useOnBlock(Abilities instance, Operation<Boolean> original) {
        if (this.minecraft.getCameraEntity() instanceof LivingEntity entity && entity.getMainHandItem().getItem() instanceof AdventureUsable)
            return true;
        return original.call(instance);
    }
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void sre$beforeWorldCamera(DeltaTracker delta, CallbackInfo ci) {
        RoleViewEvents.BEFORE_RENDER_LEVEL.invoker().beforeRender(delta);
    }
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    public void modifyFov(net.minecraft.client.Camera camera, float partialTick, boolean bobbing, CallbackInfoReturnable<Double> cir) {
        double fov = cir.getReturnValue();
        if (ScopeOverlayRenderer.isInScopeView()) {
            fov /= 3d;
        } else {
            float advancedFov = net.exmo.sre.camera.client.AdvancedCameraDirector.getFovOverride(partialTick);
            if (advancedFov > 0f) fov = advancedFov;
        }
        cir.setReturnValue(bobbing ? io.wifi.starrailexpress.client.CameraEffects.fov(partialTick, fov) : fov);
    }
    @Inject(method = "getNightVisionScale", at = @At("RETURN"), cancellable = true)
    private static void sre$scaleInstinctIrisNightVision(LivingEntity entity, float partialTick, CallbackInfoReturnable<Float> cir) {
        if (entity == null || !IrisHelper.isIrisShaderPackInUse()) {
            return;
        }
        if (entity.getEffect(MobEffects.NIGHT_VISION) == EXSREClient.night_vision_cache_) {
            cir.setReturnValue(SREClient.getInstinctIrisNightVisionScale(partialTick));
        }
    }
}
