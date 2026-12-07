// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.mixins.client;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import io.wifi.utils.client.betterrender.FakeHudRenderCallback;
import io.wifi.utils.client.betterrender.OptimizedTextRenderer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Gui.class)
public class GuiRenderMixin {
    @Shadow
    @Final
    private Minecraft minecraft;
    @Unique
    private FakeGuiGraphics sre$fakeGuiGraphics;
    @Inject(method = "render", at = @At("HEAD"))
    private void onRenderHead(GuiGraphics graphics, DeltaTracker partialTick, CallbackInfo ci) {
        OptimizedTextRenderer.INSTANCE.beginFrame(graphics);
        sre$fakeGuiGraphics = new FakeGuiGraphics(graphics);
    }
    @Inject(method = "render", at = @At("RETURN"))
    private void onRenderReturn(GuiGraphics graphics, DeltaTracker partialTick, CallbackInfo ci) {
        if (FakeHudRenderCallback.EVENT.hasCallbacks() && !minecraft.options.hideGui) {
            FakeHudRenderCallback.EVENT.invoke(sre$fakeGuiGraphics, partialTick);
        }
        OptimizedTextRenderer.INSTANCE.endFrame();
        FakeGuiGraphics.trackCount--;
        sre$fakeGuiGraphics = null;
    }
}
