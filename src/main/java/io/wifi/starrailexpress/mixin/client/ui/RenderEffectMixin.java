// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client.ui;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.StatusEffectRenderer;
import net.exmo.sre.camera.client.AdvancedCameraDirector;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import org.agmas.noellesroles.client.hud.CommonClientHudRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collection;

@Mixin(value = Gui.class, priority = 1100)
public class RenderEffectMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Unique
    private boolean sre$pushed = false;

    @Inject(method = "renderEffects", at = @At("HEAD"), cancellable = true)
    private void tmm$hideStatusEffectWhenCameraEvent(GuiGraphics context, DeltaTracker tickCounter, CallbackInfo ci) {
        if (AdvancedCameraDirector.shouldHideHudForCamera()) {
            ci.cancel();
            return;
        }
        // [R07-D3] Invoke custom bottom-left StatusEffectRenderer BEFORE tmm$hideEffect redirects
        // original.call(collection) -> true (which skips vanilla's RenderSystem.enableBlend() branch!)
        customRenderEffect(context, tickCounter);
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

    @WrapOperation(method = "renderEffects", at = @At(value = "INVOKE", target = "Ljava/util/Collection;isEmpty()Z"))
    private boolean tmm$hideEffect(Collection<MobEffectInstance> collection, Operation<Boolean> original) {
        if (StatusEffectRenderer.isAuditPreviewActive()) {
            return true;
        }
        LocalPlayer player = this.minecraft.player;
        if (player == null || SREClient.gameComponent == null) {
            return original.call(collection);
        }
        if (SREClient.shouldRenderVanillaChrome() || !SREClient.gameComponent.isRunning()) {
            return original.call(collection);
        }
        return true;
    }

    @Unique
    private void customRenderEffect(GuiGraphics context, DeltaTracker tickCounter) {
        LocalPlayer player = this.minecraft.player;
        boolean preview = StatusEffectRenderer.isAuditPreviewActive();
        if (!preview) {
            if (player == null || SREClient.gameComponent == null) {
                return;
            }
            if (SREClient.shouldRenderVanillaChrome() || !SREClient.gameComponent.isRunning()) {
                return;
            }
        }
        Screen activeScreen = this.minecraft.screen;
        if (activeScreen instanceof EffectRenderingInventoryScreen effectScreen && effectScreen.canSeeEffects()) {
            return;
        }
        StatusEffectRenderer.render(this.minecraft, context, player);
    }
}
