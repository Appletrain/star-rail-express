// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.roles.jester;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntity.class)
public abstract class RoleItemEntityMixin {
    @Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true)
    private void jesterJest(Player player, CallbackInfo ci) {
        try {
            SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY.get(player.level());
            if (!player.isCreative() && gameWorldComponent.isRole(player, ModRoles.JESTER)) { ci.cancel(); }
        }catch (Exception exception){
        }
    }

    @Inject(method = "playerTouch", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;onItemPickup(Lnet/minecraft/world/entity/item/ItemEntity;)V"))
    private void onPainterItemPickup(Player player, CallbackInfo ci) {
        if (!(player instanceof ServerPlayer)) { return; }
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorldComponent.isRunning() || !gameWorldComponent.isRole(player, ModRoles.PAINTER)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return;
        }
        ItemEntity itemEntity = (ItemEntity) (Object) this;
        ItemStack itemStack = itemEntity.getItem();
        if (itemStack.isEmpty()) { return; }
        String itemId = BuiltInRegistries.ITEM.getKey(itemStack.getItem()).toString();
        var painterComponent = ModComponents.PAINTER.getNullable(player);
        if (painterComponent != null) { painterComponent.onItemPickup(itemId); }
    }
}
