// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;
import org.spongepowered.asm.mixin.injection.Slice;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.NocturnalBlackoutLighting;
import io.wifi.starrailexpress.event.RenderClientLightLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(LightTexture.class)
public abstract class TrueDarknessLightmapTextureManagerMixin {
    @Inject(method = "updateLightTexture", at = @At("HEAD"))
    private void sre$syncNocturnalBlackoutPhase(float partialTicks, CallbackInfo ci) {
        NocturnalBlackoutLighting.onBeforeLightmapUpdate(Minecraft.getInstance());
    }
    @WrapOperation(method = "updateLightTexture",
            slice = @Slice(from = @At(value = "CONSTANT:LAST", args = "floatValue=0.04")),
            at = @At(value = "INVOKE", target = "Lorg/joml/Vector3f;lerp(Lorg/joml/Vector3fc;F)Lorg/joml/Vector3f;"))
    private Vector3f tmm$trueDarknessAndSunLight(Vector3f instance, Vector3fc other, float t, Operation<Vector3f> original) {
        Minecraft client = Minecraft.getInstance();
        ClientLevel world = client.level;
        float light = RenderClientLightLevel.EVENT.invoker().renderClientLightLevel(instance, other, t);
        Vector3f result;
        if (light >= 0) {
            result = original.call(instance, NocturnalBlackoutLighting.NEUTRAL_NIGHT_VISION_TARGET, light);
        } else if (client.player != null && world != null) {
            result = original.call(instance, NocturnalBlackoutLighting.NEUTRAL_NIGHT_VISION_TARGET,
                    SREClient.getInterpolatedInstinctLightLevel(
                            client.getTimer().getGameTimeDeltaPartialTick(false)));
        } else {
            result = original.call(instance, other, t);
        }
        return NocturnalBlackoutLighting.gradeLightmapRgb(result);
    }
}
