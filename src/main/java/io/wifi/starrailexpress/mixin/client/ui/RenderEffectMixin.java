// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client.ui;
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
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.Collection;
@Mixin(value = Gui.class, priority = 1100)
public class RenderEffectMixin {
    @Shadow
    @Final
    private Minecraft minecraft;
    @Unique
    private boolean sre$pushed = false;
    @Inject(method = "renderEffects", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;enableBlend()V", shift = At.Shift.AFTER))
    private void sre$moveEffectPostion_head(GuiGraphics guiGraphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        customRenderEffect(guiGraphics, deltaTracker);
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
    @Inject(method = "renderEffects", at = @At("HEAD"), cancellable = true)
    private void tmm$hideStatusEffectWhenCameraEvent(GuiGraphics context, DeltaTracker tickCounter, CallbackInfo ci) {
        if (AdvancedCameraDirector.shouldHideHudForCamera()) {
            ci.cancel();
            return;
        }
    }
    @Redirect(method = "renderEffects", at = @At(value = "INVOKE", target = "Ljava/util/Collection;isEmpty()Z"))
    private boolean tmm$hideEffect(Collection<MobEffectInstance> collection) {
        LocalPlayer player = this.minecraft.player;
        if (player == null || SREClient.gameComponent == null) { return collection.isEmpty(); }
        if (SREClient.shouldRenderVanillaHud() || !SREClient.gameComponent.isRunning()) { return collection.isEmpty(); }
        return true;
    }
    private void customRenderEffect(GuiGraphics context, DeltaTracker tickCounter) {
        LocalPlayer player = this.minecraft.player;
        if (player == null || SREClient.gameComponent == null) { return; }
        if (SREClient.shouldRenderVanillaHud() || !SREClient.gameComponent.isRunning()) { return; }
        Screen var5 = this.minecraft.screen;
        if (var5 instanceof EffectRenderingInventoryScreen effectRenderingInventoryScreen) {
            if (effectRenderingInventoryScreen.canSeeEffects()) { return; }
        }
        StatusEffectRenderer.render(this.minecraft, context, player);
    }
}
