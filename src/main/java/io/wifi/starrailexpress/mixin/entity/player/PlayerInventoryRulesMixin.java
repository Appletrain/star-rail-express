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
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Unique;
import org.agmas.noellesroles.init.RoleInitialItems.Grant;
import org.agmas.noellesroles.init.RoleInitialItems.GrantedStack;

@Mixin(Inventory.class)
public abstract class PlayerInventoryRulesMixin {
    @Shadow
    @Final
    public Player player;

    // Keep provenance in the server's inventory save, outside the item components sent to clients.
    @Inject(method = "save", at = @At("RETURN"))
    private void sre$saveRoleGrants(ListTag entries, CallbackInfoReturnable<ListTag> cir) {
        if (player.level().isClientSide) return;
        for (var entry : cir.getReturnValue()) {
            if (!(entry instanceof CompoundTag slot)) continue;
            var stack = sre$grantedStack(slot);
            if (stack != null && stack.sre$getGrant() != null) {
                var grant = stack.sre$getGrant();
                slot.putUUID("sre_grant_owner", grant.owner());
                slot.putString("sre_grant_role", grant.role().toString());
            }
        }
    }

    @Inject(method = "load", at = @At("RETURN"))
    private void sre$loadRoleGrants(ListTag entries, CallbackInfo ci) {
        if (player.level().isClientSide) return;
        for (var entry : entries) {
            if (!(entry instanceof CompoundTag slot) || !slot.hasUUID("sre_grant_owner")) continue;
            var role = ResourceLocation.tryParse(slot.getString("sre_grant_role"));
            var stack = sre$grantedStack(slot);
            if (role != null && stack != null) {
                stack.sre$setGrant(new Grant(slot.getUUID("sre_grant_owner"), role));
            }
        }
    }

    @Unique
    private GrantedStack sre$grantedStack(CompoundTag tag) {
        if (!tag.contains("Slot", net.minecraft.nbt.Tag.TAG_BYTE)) return null;
        int slot = Byte.toUnsignedInt(tag.getByte("Slot"));
        var inventory = (Inventory) (Object) this;
        ItemStack stack;
        if (slot < inventory.items.size()) stack = inventory.items.get(slot);
        else if (slot >= 100 && slot < 100 + inventory.armor.size()) stack = inventory.armor.get(slot - 100);
        else if (slot >= 150 && slot < 150 + inventory.offhand.size()) stack = inventory.offhand.get(slot - 150);
        else return null;
        return stack.isEmpty() ? null : (GrantedStack) (Object) stack;
    }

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
