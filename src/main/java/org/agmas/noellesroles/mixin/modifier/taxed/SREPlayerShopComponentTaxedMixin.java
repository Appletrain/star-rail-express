// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.modifier.taxed;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.modifier.taxed.TaxedModifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
@Mixin(SREPlayerShopComponent.class)
public class SREPlayerShopComponentTaxedMixin {
    @ModifyVariable(method = "addToBalance(I)V", at = @At("HEAD"), argsOnly = true)
    private int noellesroles$applyTax(int amount) {
        try {
            if (amount <= 0) { return amount; }
            SREPlayerShopComponent self = (SREPlayerShopComponent) (Object) this;
            var player = self.getPlayer();
            if (!(player instanceof ServerPlayer sp)) { return amount; }
            if (!TaxedModifier.shouldApplyTax(sp)) { return amount; }
            return TaxedModifier.applyTax(amount);
        } catch (Throwable t) { return amount; }
    }
}
