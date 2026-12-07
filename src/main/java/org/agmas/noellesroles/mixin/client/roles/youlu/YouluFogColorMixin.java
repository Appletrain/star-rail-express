// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.roles.youlu;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import org.agmas.noellesroles.client.YouluFreeCamClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(FogRenderer.class)
public abstract class YouluFogColorMixin {
    private static final float NR$BLACK = 0.015f;
    @Inject(method = "setupColor", at = @At("TAIL"))
    private static void nr$blackenClearColor(Camera camera, float partialTick, ClientLevel level,
            int renderDistance, float darkenWorldAmount, CallbackInfo ci) {
        if (YouluFreeCamClient.shouldBlackenFog()) { RenderSystem.clearColor(NR$BLACK, NR$BLACK, NR$BLACK, 0.0F); }
    }
    @Inject(method = "levelFogColor", at = @At("TAIL"))
    private static void nr$blackenFogColor(CallbackInfo ci) {
        if (YouluFreeCamClient.shouldBlackenFog()) { RenderSystem.setShaderFogColor(NR$BLACK, NR$BLACK, NR$BLACK); }
    }
}
