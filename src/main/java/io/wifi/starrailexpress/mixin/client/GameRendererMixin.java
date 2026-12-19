// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;
import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.client.RoleClientAssets;
import io.wifi.starrailexpress.client.roles.RoleViewRules;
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
        if (bobbing) for (var controller : RoleClientAssets.controllers()) fov = controller.fov(fov);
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

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;bindWrite(Z)V"))
    private void sre$renderPost(DeltaTracker tracker, boolean renderLevel, CallbackInfo ci) {
        if (renderLevel && Minecraft.getInstance().level != null) {
            RoleViewRules.get().renderPost(tracker.getGameTimeDeltaPartialTick(true));
        }
    }

    @Inject(method = "resize(II)V", at = @At("TAIL"))
    private void sre$resizePost(int width, int height, CallbackInfo ci) {
        RoleViewRules.get().resize(width, height);
    }

    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    private void sre$hurtCamera(PoseStack poses, float partialTick, CallbackInfo ci) {
        for (var controller : RoleClientAssets.controllers()) {
            if (controller.hurtCamera(poses)) {
                ci.cancel();
                return;
            }
        }
    }

    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void sre$bobView(CallbackInfo ci) {
        for (var controller : RoleClientAssets.controllers()) {
            if (controller.suppressBobbing()) {
                ci.cancel();
                return;
            }
        }
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void sre$afterRender(CallbackInfo ci) {
        for (var controller : RoleClientAssets.controllers()) controller.afterRender();
    }
}
