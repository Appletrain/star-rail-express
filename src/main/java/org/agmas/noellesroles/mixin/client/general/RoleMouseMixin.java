// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.general;

import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.agmas.noellesroles.client.PointerClientHandle;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class RoleMouseMixin {
    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void mobeffect$restrainMouse(double d, CallbackInfo ci) {
        if (Minecraft.getInstance() == null)
            return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null)
            return;
        if (player.hasEffect(ModEffects.TURN_BANED) || player.hasEffect(ModEffects.POINTER)) { ci.cancel(); }
    }
    @Inject(method = "onMove", at = @At("HEAD"), cancellable = true)
    private void noe$pointerMouseMove(long window, double x, double y, CallbackInfo ci) {
        if (PointerClientHandle.onMouseMove(x, y)) { ci.cancel(); }
    }
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void mobeffect$restrainScroll(long l, double d, double e, CallbackInfo ci) {
        if (Minecraft.getInstance() == null)
            return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null)
            return;
        if (player.hasEffect(ModEffects.TURN_BANED)){ ci.cancel(); }
    }

    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void timestop$restrainMouse(double d, CallbackInfo ci) {
        if (Minecraft.getInstance() == null)
            return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null)
            return;
        if (SREClient.gameComponent != null && SREClient.gameComponent.isRunning() && SREClient.isPlayerAliveAndInSurvival()
                && player.hasEffect((ModEffects.TIME_STOP))
        ){
            if (TimeStopEffect.canMovePlayers.contains(player.getUUID())){ return; }
            ci.cancel();
        }
    }
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void timestop$restrainScroll(long l, double d, double e, CallbackInfo ci) {
        if (Minecraft.getInstance() == null)
            return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null)
            return;
        if (SREClient.gameComponent != null && SREClient.gameComponent.isRunning() && SREClient.isPlayerAliveAndInSurvival()
                && player.hasEffect((ModEffects.TIME_STOP))
        ){
            if (TimeStopEffect.canMovePlayers.contains(player.getUUID())){ return; }
            ci.cancel();
        }
    }
}
