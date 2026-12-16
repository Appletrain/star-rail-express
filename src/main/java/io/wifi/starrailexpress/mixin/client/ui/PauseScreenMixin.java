// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client.ui;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.wifi.starrailexpress.client.gui.screen.NocturnalPauseConsole;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Environment(EnvType.CLIENT)
@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin {

    @Inject(method = "init", at = @At("TAIL"))
    private void starrailexpress$onInitTail(CallbackInfo ci) {
        NocturnalPauseConsole.onPauseScreenInit((PauseScreen) (Object) this);
    }

    @WrapMethod(method = "renderBackground")
    private void starrailexpress$wrapRenderBackground(
            GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, Operation<Void> original) {
        NocturnalPauseConsole.renderPauseBackground(
                (PauseScreen) (Object) this, guiGraphics, mouseX, mouseY, partialTick);
    }

    @WrapMethod(method = "render")
    private void starrailexpress$wrapRender(
            GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, Operation<Void> original) {
        NocturnalPauseConsole.renderPauseScreen(
                (PauseScreen) (Object) this, guiGraphics, mouseX, mouseY, partialTick, original);
    }
}
