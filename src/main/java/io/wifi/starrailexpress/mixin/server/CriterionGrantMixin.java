// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.server;

import io.wifi.starrailexpress.util.AdvancementCandidates;
import net.minecraft.advancements.CriterionProgress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CriterionProgress.class)
abstract class CriterionGrantMixin {
    @Inject(method = "grant", at = @At("HEAD"))
    private void sre$beforeGrant(CallbackInfo ci) { AdvancementCandidates.granted(); }
}
