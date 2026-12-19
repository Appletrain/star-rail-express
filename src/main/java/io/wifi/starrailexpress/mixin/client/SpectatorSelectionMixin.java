// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;

import io.wifi.starrailexpress.client.roles.RoleViewRules;
import net.minecraft.client.gui.components.spectator.SpectatorGui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SpectatorGui.class)
public abstract class SpectatorSelectionMixin {
    @Inject(method = {"onHotbarSelected", "onMouseMiddleClick"}, at = @At("HEAD"), cancellable = true)
    private void sre$guardSpectatorSelection(CallbackInfo ci) {
        if (RoleViewRules.get().blockSpectator()) ci.cancel();
    }
}
