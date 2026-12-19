// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.input;

import io.wifi.starrailexpress.client.RoleClientAssets;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.util.ClientKeyEdgeGuard;
import io.wifi.starrailexpress.content.block.SecurityMonitorBlock;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
    @WrapMethod(method = "handleDebugKeys")
    private boolean tmm$disableF3Keybinds(int key, Operation<Boolean> original) {
        if (SREClient.isInLobby) { return original.call(key); }
        if (!SREClient.isPlayerCreative()) {
            return key == 293 ? original.call(key) : false;
        } else { return original.call(key); }
    }

    @WrapMethod(method = "keyPress")
    private void sre$trackKeyEventAction(long windowPointer, int key, int scanCode, int action, int modifiers, Operation<Void> original) {
        for (var controller : RoleClientAssets.controllers()) {
            if (controller.key(windowPointer, key, scanCode, action)) return;
        }
        int previousAction = ClientKeyEdgeGuard.pushKeyEventAction(action);
        try {
            original.call(windowPointer, key, scanCode, action, modifiers);
        } finally {
            ClientKeyEdgeGuard.popKeyEventAction(previousAction);
        }
    }

    @Inject(method = "keyPress",
            at = @At(target = "Lcom/mojang/blaze3d/platform/InputConstants;getKey(II)Lcom/mojang/blaze3d/platform/InputConstants$Key;", value = "INVOKE",
                    shift = At.Shift.BEFORE), cancellable = true)
    protected void supp$onKeyPressCancellable(long windowPointer, int key, int scanCode, int action, int modifiers, CallbackInfo ci) {
        if (SecurityMonitorBlock.onEarlyKeyPress(key, scanCode, action, modifiers)) { ci.cancel(); }
    }
}
