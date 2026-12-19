// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.api.registry.RoleEquipment;
import io.wifi.starrailexpress.client.RoleClientAssets;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import io.wifi.starrailexpress.client.roles.RoleViewRules;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(net.minecraft.client.multiplayer.MultiPlayerGameMode.class)
public class EntityInteractionMixin {
    @Inject(method = "interact", at = @At("HEAD"))
    private void sre$interactEntity(Player player, Entity target, InteractionHand interactionHand, CallbackInfoReturnable<InteractionResult> cir) {
        RoleViewRules.get().interact(player, target, interactionHand);
    }

    @WrapOperation(method = "startDestroyBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;blockActionRestricted(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/GameType;)Z"))
    private boolean sre$blockAttack(LocalPlayer player, Level level, BlockPos pos, GameType mode, Operation<Boolean> original) {
        if (mode == GameType.ADVENTURE && RoleEquipment.canBreakDoors(player)) {
            for (var controller : RoleClientAssets.controllers()) if (controller.breakBlock(player, pos)) return false;
        }
        return original.call(player, level, pos, mode);
    }

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void sre$attack(Player player, Entity target, CallbackInfo ci) {
        var mode = (MultiPlayerGameMode) (Object) this;
        for (var controller : RoleClientAssets.controllers()) {
            if (controller.blocksItem(null) || controller.defer(() -> mode.attack(player, target))) { ci.cancel(); return; }
        }
    }

    @Inject(method = "releaseUsingItem", at = @At("HEAD"), cancellable = true)
    private void sre$release(Player player, CallbackInfo ci) {
        var mode = (MultiPlayerGameMode) (Object) this;
        for (var controller : RoleClientAssets.controllers()) {
            if (controller.defer(() -> mode.releaseUsingItem(player))) { ci.cancel(); return; }
        }
    }

    @Inject(method = "useItem", at = @At("HEAD"), cancellable = true)
    private void sre$useItem(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        var mode = (MultiPlayerGameMode) (Object) this;
        for (var controller : RoleClientAssets.controllers()) {
            if (controller.blocksItem(hand) || controller.defer(() -> mode.useItem(player, hand))) {
                cir.setReturnValue(InteractionResult.PASS);
                return;
            }
        }
    }

    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void sre$useOn(LocalPlayer player, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        var mode = (MultiPlayerGameMode) (Object) this;
        for (var controller : RoleClientAssets.controllers()) {
            if (controller.defer(() -> mode.useItemOn(player, hand, hit))) { cir.setReturnValue(InteractionResult.PASS); return; }
        }
    }
}
