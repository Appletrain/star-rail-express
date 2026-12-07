// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.roles.manipulator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.agmas.noellesroles.game.roles.killer.manipulator.ManipulatorPlayerComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(Minecraft.class)
public abstract class ManipulatorUseSuppressMixin {
    private static boolean noe$manipulatorControlling() {
        Minecraft client = Minecraft.getInstance();
        if (client == null)
            return false;
        LocalPlayer player = client.player;
        if (player == null)
            return false;
        ManipulatorPlayerComponent comp = ManipulatorPlayerComponent.KEY.getNullable(player);
        return comp != null && comp.isControlling && comp.target != null;
    }
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void noe$cancelControllerUse(CallbackInfo ci) {
        if (noe$manipulatorControlling())
            ci.cancel();
    }
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void noe$cancelControllerAttack(CallbackInfoReturnable<Boolean> cir) {
        if (noe$manipulatorControlling())
            cir.setReturnValue(false);
    }
    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void noe$cancelControllerContinueAttack(boolean leftClick, CallbackInfo ci) {
        if (noe$manipulatorControlling())
            ci.cancel();
    }
}
