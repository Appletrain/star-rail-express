// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.compat.sodium_extra;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import me.flashyreese.mods.sodiumextra.client.config.SodiumExtraConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(value = SodiumExtraConfig.class, remap = false)
public abstract class SodiumExtraDisableOptionMixin {
    @ModifyReturnValue(method = {"isFogMixinEnabled", "isAdvancedFogOptionEnabled", "isFogShapeOptionEnabled",
            "isSingleFogOptionEnabled", "isDimensionFogOptionEnabled", "isDimensionFogShapeOptionEnabled",
            "isProtectedGameplayFogOptionEnabled"}, at = @At("RETURN"))
    private static boolean sre$disableFogControls(boolean original) { return false; }

    // Keep Sodium Extra's page and bindings. Restrict only the light update option in that group.
    @ModifyExpressionValue(method = "createRenderPage",
            slice = @Slice(from = @At(value = "CONSTANT", args = "stringValue=mixin.light_updates"),
                    to = @At(value = "CONSTANT", args = "stringValue=item_frame")),
            at = @At(value = "INVOKE", target = "Lnet/caffeinemc/caffeineconfig/Option;isEnabled()Z"))
    private boolean sre$disableLightUpdatesControl(boolean original) { return false; }

    @ModifyExpressionValue(method = "createRenderPage", at = {
            @At(value = "CONSTANT", args = "stringValue=sodium-extra.option.light_updates"),
            @At(value = "CONSTANT", args = "stringValue=sodium-extra.option.light_updates.tooltip") })
    private String sre$lightUpdateLabel(String key) {
        return key.replace("light_updates", "light_updates_starrailexpress");
    }
}
