// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.entity.player;

import io.wifi.starrailexpress.api.registry.RoleEquipment;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.ExtraSlotComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.index.TMMItems;
import java.util.Map.Entry;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Inventory.class)
public abstract class PlayerInventoryRulesMixin {
    @Shadow
    @Final
    public Player player;
    @Inject(method = "clearOrCountMatchingItems", at = @At("RETURN"), cancellable = true)
    private void onClearOrCountMatchingItems(Predicate<ItemStack> predicate, int i, Container container,
            CallbackInfoReturnable<Integer> cir) {
        var esc = ExtraSlotComponent.KEY.get(player);
        int customCount = 0;
        int originalCount = cir.getReturnValueI();
        int remaining = i;
        if (i > 0) { remaining -= originalCount; }
        if (esc.SLOTS == null)
            return;
        for (Entry<ResourceLocation, ItemStack> entry : esc.SLOTS.entrySet()) {
            var slot = entry.getKey();
            var stack = entry.getValue();
            if (stack.isEmpty())
                continue;
            if (!predicate.test(stack))
                continue;
            if (i == 0) {
                customCount += stack.getCount();
            } else {
                int toRemove;
                if (i < 0) {
                    toRemove = stack.getCount();
                } else {
                    if (remaining <= 0)
                        break;
                    toRemove = Math.min(stack.getCount(), remaining);
                }
                customCount += toRemove;
                remaining -= toRemove;
                stack.shrink(toRemove);
                if (stack.isEmpty()) { esc.SLOTS.remove(slot); }
                if (i > 0 && remaining <= 0)
                    break;
            }
        }
        if (i != 0 && customCount != 0) { esc.fullSync(); }
        if (customCount != 0) { cir.setReturnValue(originalCount + customCount); }
    }

    @WrapMethod(method = "swapPaint")
    private void tmm$invalid(double scrollAmount, @NotNull Operation<Void> original) {
        if (SRE.isLobby) {
            original.call(scrollAmount);
            return;
        }
        var gameWorldComponent = SREGameWorldComponent.KEY.get(this.player.level());
        int oldSlot = this.player.getInventory().selected;
        original.call(scrollAmount);
        SREPlayerPsychoComponent component = SREPlayerPsychoComponent.KEY.get(this.player);
        if (component.getPsychoTicks() > 0) {
            Item psychoItem = TMMItems.BAT;
            SRERole role = gameWorldComponent.getRole(player);
            if (role != null) { psychoItem = role.getPsychoItem(); }
            if (((this.player.getInventory().getItem(oldSlot).is(psychoItem)) &&
                    (!this.player.getInventory().getItem(this.player.getInventory().selected).is(psychoItem))))
                this.player.getInventory().selected = oldSlot;
        }
    }

    @WrapMethod(method = "add(ILnet/minecraft/world/item/ItemStack;)Z")
    private boolean sre$capInsertion(int slot, ItemStack stack, Operation<Boolean> original) {
        if (stack.isEmpty()) return original.call(slot, stack);
        int room = RoleEquipment.insertionLimit(player, stack, slot);
        if (room <= 0) return false;
        if (slot == -1) {
            slot = RoleEquipment.autoSlot((Inventory) (Object) this, stack);
            if (slot == RoleEquipment.NO_SPACE) return false;
        }
        if (room >= stack.getCount()) return original.call(slot, stack);
        ItemStack portion = stack.copyWithCount(room);
        boolean added = original.call(slot, portion);
        stack.shrink(room - portion.getCount());
        return added;
    }
}
