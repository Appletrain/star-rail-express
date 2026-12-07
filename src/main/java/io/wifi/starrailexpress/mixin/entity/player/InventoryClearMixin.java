// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.entity.player;
import io.wifi.starrailexpress.cca.ExtraSlotComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.Map.Entry;
import java.util.function.Predicate;
@Mixin(Inventory.class)
public class InventoryClearMixin {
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
}
