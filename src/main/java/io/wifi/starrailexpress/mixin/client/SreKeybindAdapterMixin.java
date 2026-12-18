// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;

import io.wifi.starrailexpress.client.BuiltinKeyRestrictions;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.platform.InputConstants;
import io.wifi.starrailexpress.client.SharedReloadKeySupport;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

/**
 * Fans out key press/release events among cooperating reload keybindings bound to the same
 * physical key (default {@code R}) so downstream mods never shadow SWAT sniper reload or each other.
 */
@Mixin(value = KeyMapping.class, priority = 500)
public abstract class SreKeybindAdapterMixin {
    @Shadow
    @Final
    private static Map<String, KeyMapping> ALL;

    @Shadow
    @Final
    private static Map<InputConstants.Key, KeyMapping> MAP;

    @Shadow
    @Final
    private String name;

    @Shadow
    private InputConstants.Key key;

    @Shadow
    private int clickCount;

    @Shadow
    public abstract void setDown(boolean value);

    @Shadow
    public abstract boolean isUnbound();

    @Inject(method = "click", at = @At("TAIL"))
    private static void sre$dispatchSharedReloadClick(InputConstants.Key pressedKey, CallbackInfo ci) {
        if (pressedKey == null || pressedKey == InputConstants.UNKNOWN) {
            return;
        }
        KeyMapping primary = MAP.get(pressedKey);
        for (KeyMapping km : ALL.values()) {
            if (km == null || km == primary || km.isUnbound()) {
                continue;
            }
            SreKeybindAdapterMixin self = (SreKeybindAdapterMixin) (Object) km;
            if (SharedReloadKeySupport.isSharedReloadKey(self.name) && pressedKey.equals(self.key)) {
                self.clickCount++;
            }
        }
    }

    @Inject(method = "set", at = @At("TAIL"))
    private static void sre$dispatchSharedReloadSet(InputConstants.Key pressedKey, boolean down, CallbackInfo ci) {
        if (pressedKey == null || pressedKey == InputConstants.UNKNOWN) {
            return;
        }
        KeyMapping primary = MAP.get(pressedKey);
        for (KeyMapping km : ALL.values()) {
            if (km == null || km == primary || km.isUnbound()) {
                continue;
            }
            SreKeybindAdapterMixin self = (SreKeybindAdapterMixin) (Object) km;
            if (SharedReloadKeySupport.isSharedReloadKey(self.name) && pressedKey.equals(self.key)) {
                km.setDown(down);
            }
        }
    }

    @Inject(method = "same", at = @At("HEAD"), cancellable = true)
    private void sre$suppressCooperatingReloadConflictWarning(KeyMapping other, CallbackInfoReturnable<Boolean> cir) {
        if (other != null && SharedReloadKeySupport.areCooperatingReloadKeys(this.name, other.getName())) {
            cir.setReturnValue(false);
        }
    }

    @ModifyReturnValue(method = {"consumeClick", "isDown", "matches"}, at = @At("RETURN"))
    private boolean sre$applyInputRestrictions(boolean pressed) {
        return pressed && !BuiltinKeyRestrictions.suppress((KeyMapping) (Object) this);
    }
}
