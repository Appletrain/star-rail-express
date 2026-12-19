// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client.ui;
import io.wifi.starrailexpress.client.roles.RoleViewRules;

import io.wifi.starrailexpress.contract.client.HudVisibilityGate;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.doctor4t.ratatouille.client.lib.render.helpers.Easing;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.SansRenderer;
import io.wifi.starrailexpress.client.StaminaRenderer;
import io.wifi.starrailexpress.client.StatusBarHUD;
import io.wifi.starrailexpress.client.gui.CrosshairRenderer;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.game.GameConstants;
import net.exmo.sre.camera.client.AdvancedCameraDirector;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.hud.MapStatusBarHudRenderer;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.awt.*;

@Mixin(Gui.class)
public class InGameHudMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Unique
    private static final ResourceLocation TMM_HOTBAR_TEXTURE = ResourceLocation.fromNamespaceAndPath("wathe", "hud/hotbar");
    @Unique
    private static final ResourceLocation TMM_HOTBAR_SELECTION_TEXTURE = ResourceLocation.fromNamespaceAndPath("wathe", "hud/hotbar_selection");

    @Unique
    private boolean tmm$shouldYieldBottomHudToInventory() {
        return !SREClient.shouldRenderVanillaChrome()
                && this.minecraft.screen instanceof LimitedInventoryScreen;
    }

    @Inject(method = "renderHotbarAndDecorations", at = @At("TAIL"))
    private void tmm$renderHud(GuiGraphics trueContext, DeltaTracker tickCounter, CallbackInfo ci) {
        if (SREClient.isInLobby)
            return;
        if (SREClient.gameComponent == null)
            return;
        if (!SREClient.shouldUseTrainHud()) {
            return;
        }
        LocalPlayer player = this.minecraft.player;
        if (player == null)
            return;
        if (!tmm$shouldYieldBottomHudToInventory()) {
            StatusBarHUD.getInstance().render(trueContext, tickCounter.getRealtimeDeltaTicks());
            MapStatusBarHudRenderer.render(trueContext);
            StaminaRenderer.renderHud(player, trueContext, tickCounter.getGameTimeDeltaPartialTick(true));
        }
        SansRenderer.instance.tick(player, trueContext, tickCounter.getGameTimeDeltaPartialTick(true));
    }

    @WrapMethod(method = "renderHotbarAndDecorations")
    private void tmm$hideHotbarDuringCinematic(GuiGraphics context, DeltaTracker tickCounter, Operation<Void> original) {
        if (HudVisibilityGate.suppressed(HudVisibilityGate.Layer.HOTBAR)) return;
        if (AdvancedCameraDirector.shouldHideHudForCamera()) {
            return;
        }
        if (tmm$shouldYieldBottomHudToInventory()) {
            LocalPlayer player = this.minecraft.player;
            if (player != null && !SREClient.isInLobby && SREClient.gameComponent != null && SREClient.shouldUseTrainHud()) {
                SansRenderer.instance.tick(player, context, tickCounter.getGameTimeDeltaPartialTick(true));
            }
            return;
        }
        original.call(context, tickCounter);
    }

    @WrapMethod(method = "renderCrosshair")
    private void tmm$renderHud(GuiGraphics context, DeltaTracker tickCounter, Operation<Void> original) {
        if (HudVisibilityGate.suppressed(HudVisibilityGate.Layer.CROSSHAIR)) return;
        if (AdvancedCameraDirector.shouldHideHudForCamera()) {
            return;
        }
        if (SREClient.shouldRenderVanillaChrome()) {
            original.call(context, tickCounter);
            return;
        }
        LocalPlayer player = this.minecraft.player;
        if (player == null)
            return;
        CrosshairRenderer.renderCrosshair(this.minecraft, player, context, tickCounter);
    }

    @Inject(method = "renderEffects", at = @At("HEAD"), cancellable = true)
    private void tmm$gateEffects(GuiGraphics graphics, DeltaTracker delta, CallbackInfo ci) {
        if (HudVisibilityGate.suppressed(HudVisibilityGate.Layer.EFFECTS)) ci.cancel();
    }

    @WrapMethod(method = "renderPlayerHealth")
    private void tmm$removeStatusBars(GuiGraphics context, Operation<Void> original) {
        if (SREClient.shouldRenderVanillaChrome()) {
            original.call(context);
        }
    }

    @WrapMethod(method = "renderExperienceBar")
    private void tmm$removeExperienceBar(GuiGraphics context, int x, Operation<Void> original) {
        if (SREClient.shouldRenderVanillaChrome()) {
            original.call(context, x);
        }
    }

    @WrapMethod(method = "renderTabList")
    private void tmm$removePlayerList(GuiGraphics context, DeltaTracker tickCounter, Operation<Void> original) {
        if (SREClient.shouldRenderVanillaHud())
            original.call(context, tickCounter);
    }

    @WrapMethod(method = "renderExperienceLevel")
    private void tmm$removeExperienceLevel(GuiGraphics context, DeltaTracker tickCounter, Operation<Void> original) {
        if (SREClient.shouldRenderVanillaChrome()) {
            original.call(context, tickCounter);
        }
    }

    @WrapOperation(method = "renderItemHotbar", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V"))
    private void tmm$overrideHotbarTexture(GuiGraphics instance, ResourceLocation texture, int x, int y, int width,
            int height, @NotNull Operation<Void> original) {
        if (!SREClient.shouldRenderVanillaChrome() && texture.equals(ResourceLocation.withDefaultNamespace("hud/hotbar"))) {
            TrainHudChrome.renderTrainHotbar(instance, this.minecraft.font, x, y, width, height, this.minecraft.player);
        } else if (!SREClient.shouldRenderVanillaChrome() && texture.equals(ResourceLocation.withDefaultNamespace("hud/hotbar_selection"))) {
            TrainHudChrome.renderTrainHotbarSelection(instance, x, y, width, height);
        } else {
            original.call(instance, texture, x, y, width, height);
        }
    }

    @WrapMethod(method = "renderCameraOverlays")
    private void tmm$moveSleepOverlayToUnderUI(GuiGraphics context, DeltaTracker tickCounter, Operation<Void> original) {
        if (SREClient.shouldRenderVanillaChrome()) {
            original.call(context, tickCounter);
            return;
        }
        if (this.minecraft.player != null && this.minecraft.player.getSleepTimer() > 0) {
            this.minecraft.getProfiler().push("sleep");
            float f = (float) this.minecraft.player.getSleepTimer();
            float g = Math.min(1, f / 30f);
            if (f > 100f) {
                g = 1 - (f - 100f) / 10f;
            }
            float fadeAlpha = Mth.lerp(Mth.clamp(Easing.SINE_IN.ease(g, 0, 1, 1), 0, 1), 0f, 1f);
            Color color = new Color(0.04f, 0f, 0.08f, fadeAlpha);
            context.fill(RenderType.guiOverlay(), 0, 0, context.guiWidth(), context.guiHeight(), color.getRGB());
            this.minecraft.getProfiler().pop();
        }
    }

    @WrapMethod(method = "renderSleepOverlay")
    private void tmm$removeSleepOverlayAndDoGameFade(GuiGraphics context, DeltaTracker tickCounter, Operation<Void> original) {
        if (SRE.isLobby) {
            original.call(context, tickCounter);
            return;
        }
        if (SREClient.gameComponent != null) {
            float fadeIn = SREClient.gameComponent.getFade();
            if (fadeIn >= 0) {
                this.minecraft.getProfiler().push("tmmFade");
                float fadeAlpha = Mth.lerp(Math.min(fadeIn / GameConstants.FADE_TIME, 1), 0f, 1f);
                Color color = new Color(0f, 0f, 0f, fadeAlpha);
                context.fill(RenderType.guiOverlay(), 0, 0, context.guiWidth(), context.guiHeight(), color.getRGB());
                this.minecraft.getProfiler().pop();
            }
        }
    }

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;disableDepthTest()V", shift = At.Shift.BEFORE))
    private void sre$overlay(GuiGraphics graphics, DeltaTracker tracker, CallbackInfo ci) {
        RoleViewRules.get().overlay(graphics);
    }
}
