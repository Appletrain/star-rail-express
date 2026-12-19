package io.wifi.starrailexpress.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.platform.InputConstants;
import io.wifi.starrailexpress.client.RoleClientAssets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = InputConstants.class, priority = 400)
public abstract class RawKeyboardMixin {
    @ModifyReturnValue(method = "isKeyDown", at = @At("RETURN"))
    private static boolean sre$keyState(boolean original, long window, int key) {
        if (!original) return false;
        var controllers = RoleClientAssets.controllers();
        for (int i = 0; i < controllers.size(); i++) if (controllers.get(i).suppressRaw(key)) return false;
        return true;
    }
}
