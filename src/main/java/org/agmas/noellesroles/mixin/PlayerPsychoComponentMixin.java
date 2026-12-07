// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(SREPlayerPsychoComponent.class)
public class PlayerPsychoComponentMixin {
    @Inject(method = "stopPsycho", at = @At("TAIL"))
    private void noellesroles$clearFakeBatWhenPsychoEnds(CallbackInfoReturnable<Integer> cir) {
        SREPlayerPsychoComponent psychoComponent = (SREPlayerPsychoComponent) (Object) this;
        var player = psychoComponent.getPlayer();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        var magicianRole = TMMRoles.ROLES.get(ModRoles.MAGICIAN_ID);
        if (magicianRole != null && gameWorld.isRole(player, magicianRole)) {
            player.getInventory().clearOrCountMatchingItems(itemStack -> itemStack.is(ModItems.FAKE_BAT), Integer.MAX_VALUE,
                    player.inventoryMenu.getCraftSlots());
        }
    }
}
