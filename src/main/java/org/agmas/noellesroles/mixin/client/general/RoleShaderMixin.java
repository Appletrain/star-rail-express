// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.general;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.agmas.noellesroles.client.ImmersiveFilterShader;
import org.agmas.noellesroles.client.OtherworldShader;
import org.agmas.noellesroles.client.TimeStopShader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class RoleShaderMixin {
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;bindWrite(Z)V"))
    private void renderImmersive(DeltaTracker deltaTracker, boolean bl, CallbackInfo ci) {
        @SuppressWarnings("resource")
        GameRenderer renderer = (GameRenderer) (Object) this;
        {
            if (renderer != null && bl && renderer.getMinecraft().level != null) {
                ImmersiveFilterShader.instance.initPostProcessor();
                ImmersiveFilterShader.instance.renderPostProcess(deltaTracker.getGameTimeDeltaPartialTick(true));
            }
        }
    }
    @Inject(method = "resize(II)V", at = @At("TAIL"))
    private void resizeImmersive(int w, int h, CallbackInfo ci) { ImmersiveFilterShader.instance.resize(w, h); }

    @SuppressWarnings("resource")
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;bindWrite(Z)V"))
    private void renderOtherworld(DeltaTracker deltaTracker, boolean bl, CallbackInfo ci) {
        GameRenderer renderer = (GameRenderer) (Object) this;
        if (renderer != null && bl && renderer.getMinecraft().level != null) {
            OtherworldShader shader = org.agmas.noellesroles.client.OtherworldShader.instance;
            shader.initPostProcessor();
            shader.renderPostProcess(deltaTracker.getGameTimeDeltaPartialTick(true));
        }
    }
    @Inject(method = "resize(II)V", at = @At("TAIL"))
    private void resizeOtherworld(int pWidth, int pHeight, CallbackInfo ci) {
        if (org.agmas.noellesroles.client.OtherworldShader.instance != null)
            org.agmas.noellesroles.client.OtherworldShader.instance.resize(pWidth, pHeight);
    }

    @SuppressWarnings("resource")
    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;bindWrite(Z)V"))
    private void renderMonokumaInk(DeltaTracker deltaTracker, boolean bl, CallbackInfo ci) {
        // Handled by org.agmas.noellesroles.mixin.client.time_stop.GameRendererMixin via TimeStopShader.instance
    }
    @Inject(method = "resize(II)V", at = @At("TAIL"))
    private void resizeMonokumaInk(int pWidth, int pHeight, CallbackInfo ci) {
        // Handled by org.agmas.noellesroles.mixin.client.time_stop.GameRendererMixin via TimeStopShader.instance
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;bindWrite(Z)V"))
    private void timestop$renderPost(DeltaTracker deltaTracker, boolean bl, CallbackInfo ci) {
        @SuppressWarnings("resource")
        GameRenderer renderer = (GameRenderer) (Object) this;
        if (renderer != null && bl && renderer.getMinecraft().level != null) {
            TimeStopShader gui = org.agmas.noellesroles.client.TimeStopShader.instance;
            gui.initPostProcessor();
            gui.renderPostProcess(deltaTracker.getGameTimeDeltaPartialTick(true));
        }
    }
    @Inject(method = "resize(II)V", at = @At("TAIL"))
    private void timestop$resizePost(int pWidth, int pHeight, CallbackInfo ci) {
        if (org.agmas.noellesroles.client.TimeStopShader.instance != null)
            org.agmas.noellesroles.client.TimeStopShader.instance.resize(pWidth, pHeight);
    }
}
