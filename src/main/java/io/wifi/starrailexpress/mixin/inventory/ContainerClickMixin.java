// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.inventory;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.api.registry.RoleEquipment;
import net.minecraft.server.level.ServerPlayer;
import io.wifi.starrailexpress.api.registry.RoleWorldRules;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerMenu.class)
public class ContainerClickMixin {
    @WrapOperation(method = "moveItemStackTo", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/Slot;mayPlace(Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean sre$allowQuickMove(Slot slot, ItemStack stack, Operation<Boolean> original) {
        if (slot.container instanceof Inventory inventory
                && RoleEquipment.blocked(inventory.player, stack, slot.getContainerSlot())) return false;
        return original.call(slot, stack);
    }

    @Inject(method = "doClick", at = @At("HEAD"), cancellable = true)
    private void sre$filterClick(int i, int j, ClickType clickType, Player player, CallbackInfo ci) {
        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
        if (RoleWorldRules.get().blockContainer(menu, player)) {
            sre$resyncOnReject(menu, player);
            ci.cancel();
        }
    }

    @Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
    private void sre$beforeClick(int slot, int button, ClickType type, Player player, CallbackInfo ci) {
        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
        if (RoleEquipment.blockClick(menu, player, slot, button, type)) {
            sre$resyncOnReject(menu, player);
            ci.cancel();
        }
    }

    @org.spongepowered.asm.mixin.Unique
    private static void sre$resyncOnReject(AbstractContainerMenu menu, Player player) {
        if (player instanceof ServerPlayer server && server.connection != null) {
            menu.sendAllDataToRemote();
            if (server.inventoryMenu != null && server.inventoryMenu != menu) {
                server.inventoryMenu.sendAllDataToRemote();
            }
        }
    }

    @Inject(method = "clicked", at = @At("RETURN"))
    private void sre$afterClick(int slot, int button, ClickType type, Player player, CallbackInfo ci) {
        if (player instanceof ServerPlayer server) {
            for (var rule : RoleEquipment.rules()) rule.afterClick(server);
        }
    }
}
