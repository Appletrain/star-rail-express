// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client.ui;

import io.wifi.starrailexpress.client.StatusEffectRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EffectRenderingInventoryScreen.class)
public abstract class InventoryEffectsMixin {
    @Inject(method = "renderEffects", at = @At("HEAD"), cancellable = true)
    private void sre$hideMatchEffects(GuiGraphics graphics, int mouseX, int mouseY, CallbackInfo ci) {
        if (StatusEffectRenderer.suppressEffects(Minecraft.getInstance().player)) ci.cancel();
    }
}
