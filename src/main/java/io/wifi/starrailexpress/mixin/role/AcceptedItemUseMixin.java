package io.wifi.starrailexpress.mixin.role;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.wifi.starrailexpress.api.registry.InteractionAudit;
import io.wifi.starrailexpress.api.registry.RoleWorldRules;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ServerPlayerGameMode.class)
public abstract class AcceptedItemUseMixin {
    @WrapMethod(method = "useItem")
    private InteractionResult sre$use(ServerPlayer player, Level level, ItemStack stack,
                                      InteractionHand hand, Operation<InteractionResult> original) {
        if (RoleWorldRules.get().blockRestrictedWeaponUse(player, stack)) {
            return InteractionResult.FAIL;
        }
        var handler = InteractionAudit.recording(player);
        if (handler == null) return original.call(player, level, stack, hand);
        var snapshot = stack.copy();
        var result = original.call(player, level, stack, hand);
        if (result != null && result.consumesAction()) handler.accepted().record(player, hand, snapshot, null);
        return result;
    }

    @WrapMethod(method = "useItemOn")
    private InteractionResult sre$useOn(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
                                        BlockHitResult hit, Operation<InteractionResult> original) {
        var handler = InteractionAudit.recording(player);
        if (handler == null) return original.call(player, level, stack, hand, hit);
        var snapshot = stack.copy();
        var result = original.call(player, level, stack, hand, hit);
        if (result != null && result.consumesAction()) handler.accepted().record(player, hand, snapshot, hit);
        return result;
    }
}
