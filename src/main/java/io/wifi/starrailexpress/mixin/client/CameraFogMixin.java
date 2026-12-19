// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;

import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.client.roles.RoleViewRules;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FogRenderer.class)
public abstract class CameraFogMixin {
    @Inject(method = "setupColor", at = @At("TAIL"))
    private static void sre$blackenClearColor(Camera camera, float partialTick, ClientLevel level,
            int renderDistance, float darkenWorldAmount, CallbackInfo ci) {
        var fog = RoleViewRules.get().fog();
        if (fog != null) RenderSystem.clearColor(fog.red(), fog.green(), fog.blue(), 0.0F);
    }
    @Inject(method = "levelFogColor", at = @At("TAIL"))
    private static void sre$blackenFogColor(CallbackInfo ci) {
        var fog = RoleViewRules.get().fog();
        if (fog != null) RenderSystem.setShaderFogColor(fog.red(), fog.green(), fog.blue());
    }
}
