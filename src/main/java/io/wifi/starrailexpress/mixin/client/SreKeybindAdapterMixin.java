// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;

import io.wifi.starrailexpress.api.registry.ClientRoleController.KeyAction;
import io.wifi.starrailexpress.client.RoleClientAssets;
import org.spongepowered.asm.mixin.Unique;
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
        if (other == null) return;
        for (var controller : RoleClientAssets.controllers()) {
            if (controller.disjoint((KeyMapping) (Object) this, other)) {
                cir.setReturnValue(false);
                return;
            }
        }
        if (SharedReloadKeySupport.areCooperatingReloadKeys(this.name, other.getName())) {
            cir.setReturnValue(false);
        }
    }


    @Inject(method = "<init>(Ljava/lang/String;Lcom/mojang/blaze3d/platform/InputConstants$Type;ILjava/lang/String;)V",
            at = @At("TAIL"))
    private void sre$afterBind(CallbackInfo ci) { sre$reconcile(); }

    @Inject(method = "resetMapping", at = @At("TAIL"))
    private static void sre$resetMapping(CallbackInfo ci) { sre$reconcile(); }

    @Unique
    private static boolean sre$exclusive(KeyMapping key) {
        var controllers = RoleClientAssets.controllers();
        for (int i = 0; i < controllers.size(); i++) if (controllers.get(i).exclusive(key)) return true;
        return false;
    }

    @Unique
    private static void sre$reconcile() {
        if (!RoleClientAssets.controllers().isEmpty()) {
            for (var entry : ALL.values()) {
                if (entry == null || entry.isUnbound() || sre$exclusive(entry)) continue;
                var key = ((SreKeybindAdapterMixin) (Object) entry).key;
                var current = MAP.get(key);
                if (current == null || sre$exclusive(current)) MAP.put(key, entry);
            }
        }
        // 切换技能键默认绑定 P，避免因 HashMap 遍历顺序被原版社交互动键(P)覆盖
        var nextAbility = ALL.get("key.noellesroles.next_ability");
        if (nextAbility != null && !nextAbility.isUnbound()) {
            var nextKey = ((SreKeybindAdapterMixin) (Object) nextAbility).key;
            var current = MAP.get(nextKey);
            if (current != null && "key.socialInteractions".equals(current.getName())) {
                MAP.put(nextKey, nextAbility);
            }
        }
    }

    @Unique
    private boolean sre$blocked(KeyAction action) {
        var key = (KeyMapping) (Object) this;
        var controllers = RoleClientAssets.controllers();
        for (int i = 0; i < controllers.size(); i++) if (controllers.get(i).suppress(key, action)) return true;
        return false;
    }

    @ModifyReturnValue(method = "isDown", at = @At("RETURN"))
    private boolean sre$down(boolean pressed) {
        return pressed && !sre$blocked(KeyAction.DOWN) && !BuiltinKeyRestrictions.suppress((KeyMapping) (Object) this);
    }

    @ModifyReturnValue(method = "consumeClick", at = @At("RETURN"))
    private boolean sre$click(boolean pressed) {
        if (sre$blocked(KeyAction.MOUSE)) {
            clickCount = 0;
            setDown(false);
            return false;
        }
        if (!pressed) return false;
        if (sre$blocked(KeyAction.CLICK)) {
            clickCount = 0;
            return false;
        }
        return !BuiltinKeyRestrictions.suppress((KeyMapping) (Object) this);
    }

    @ModifyReturnValue(method = "matches", at = @At("RETURN"))
    private boolean sre$matches(boolean pressed) {
        return pressed && !sre$blocked(KeyAction.MATCH) && !BuiltinKeyRestrictions.suppress((KeyMapping) (Object) this);
    }

    @ModifyReturnValue(method = "matchesMouse", at = @At("RETURN"))
    private boolean sre$matchesMouse(boolean pressed) {
        return pressed && !sre$blocked(KeyAction.MOUSE);
    }
}
