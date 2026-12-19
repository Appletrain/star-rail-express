// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.item;
import io.wifi.starrailexpress.api.registry.RoleEquipment;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Slice;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.wifi.starrailexpress.SRE;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(BundleItem.class)
public class BundleItemMixin {
    private static final float CUSTOM_BUNDLE_MAX_WEIGHT_FLOAT = 16.0F;
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void cancelUseIfFull(Level level, Player player, InteractionHand interactionHand,
            CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        if (!SRE.isLobby) {
            cir.setReturnValue(InteractionResultHolder.pass(player.getItemInHand(interactionHand)));
            cir.cancel();
        }
    }
    @ModifyConstant(method = "appendHoverText", slice = @Slice(from = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/Mth;mulAndTruncate(Lorg/apache/commons/lang3/math/Fraction;I)I")),
            constant = @Constant(intValue = 64))
    private int modifyTooltipMaxWeight(int original) { return 64 * 4; }
    @ModifyReturnValue(method = "getFullnessDisplay", at = @At("RETURN"))
    private static float modifyFullnessDisplay(float original, ItemStack stack) {
        BundleContents contents = stack.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY);
        float value = contents.weight().floatValue() / CUSTOM_BUNDLE_MAX_WEIGHT_FLOAT;
        for (var rule : RoleEquipment.rules()) value = rule.fullness(stack, value);
        return value;
    }
    @ModifyExpressionValue(method = "getBarWidth", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;mulAndTruncate(Lorg/apache/commons/lang3/math/Fraction;I)I"))
    private int modifyBarWidthValue(int original, ItemStack stack) {
        BundleContents contents = stack.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY);
        float fullness = contents.weight().floatValue() / CUSTOM_BUNDLE_MAX_WEIGHT_FLOAT;
        return Math.min(1 + (int) (fullness * 12.0F), 13);
    }

    @ModifyReturnValue(method = "getBarWidth", at = @At("RETURN"))
    private int sre$barWidth(int original, ItemStack stack) {
        for (var rule : RoleEquipment.rules()) original = rule.barWidth(stack, original);
        return original;
    }

    @Inject(method = "appendHoverText", at = @At("HEAD"), cancellable = true)
    private void sre$tooltip(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag, CallbackInfo ci) {
        for (var rule : RoleEquipment.rules()) if (rule.tooltip(stack, lines)) { ci.cancel(); return; }
    }

    @Inject(method = "overrideStackedOnOther", at = @At("HEAD"), cancellable = true)
    private void sre$slot(ItemStack stack, Slot slot, ClickAction action, Player player, CallbackInfoReturnable<Boolean> cir) {
        if (action != ClickAction.SECONDARY) return;
        for (var rule : RoleEquipment.rules()) {
            if (rule.handleBundle(stack, slot.getItem(), slot, player, null)) { cir.setReturnValue(true); return; }
        }
    }

    @Inject(method = "overrideOtherStackedOnMe", at = @At("HEAD"), cancellable = true)
    private void sre$cursor(ItemStack stack, ItemStack other, Slot slot, ClickAction action, Player player,
            SlotAccess cursor, CallbackInfoReturnable<Boolean> cir) {
        if (action != ClickAction.SECONDARY) return;
        for (var rule : RoleEquipment.rules()) {
            if (rule.handleBundle(stack, other, slot, player, cursor)) { cir.setReturnValue(true); return; }
        }
    }
}
