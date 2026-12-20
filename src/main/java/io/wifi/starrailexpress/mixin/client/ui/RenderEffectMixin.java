// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client.ui;

import io.wifi.starrailexpress.client.StatusEffectRenderer;
import net.exmo.sre.camera.client.AdvancedCameraDirector;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.agmas.noellesroles.client.hud.CommonClientHudRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Gui.class, priority = 1100)
public class RenderEffectMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Unique
    private boolean sre$pushed = false;

    @Inject(method = "renderEffects", at = @At("HEAD"), cancellable = true)
    private void tmm$hideStatusEffectWhenCameraEvent(GuiGraphics context, DeltaTracker tickCounter, CallbackInfo ci) {
        StatusEffectRenderer.resetLayout();
        if (AdvancedCameraDirector.shouldHideHudForCamera() || StatusEffectRenderer.suppressEffects(minecraft.player)) {
            ci.cancel();
            return;
        }
        if (StatusEffectRenderer.isAuditPreviewActive()) {
            StatusEffectRenderer.render(minecraft, context, minecraft.player);
            ci.cancel();
        }
    }

    @Inject(
            method = "renderEffects",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/systems/RenderSystem;enableBlend()V",
                    shift = At.Shift.AFTER))
    private void sre$moveEffectPostion_head(GuiGraphics guiGraphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0, CommonClientHudRenderer.effectStartY, 0);
        sre$pushed = true;
    }

    @Inject(method = "renderEffects", at = @At(value = "RETURN"))
    private void sre$moveEffectPostion_tail(GuiGraphics guiGraphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        if (sre$pushed) {
            guiGraphics.pose().popPose();
            sre$pushed = false;
        }
    }

}
