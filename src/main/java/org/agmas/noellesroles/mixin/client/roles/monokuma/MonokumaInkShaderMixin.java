// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.roles.monokuma;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.agmas.noellesroles.client.TimeStopShader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(GameRenderer.class)
public class MonokumaInkShaderMixin {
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
}
