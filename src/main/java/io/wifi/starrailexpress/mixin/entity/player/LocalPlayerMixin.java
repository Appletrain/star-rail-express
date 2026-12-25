// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.entity.player;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.wifi.starrailexpress.client.roles.RoleViewRules;
import io.wifi.starrailexpress.client.roles.RoleClientInput;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.authlib.GameProfile;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.content.block.SecurityMonitorBlock;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin extends AbstractClientPlayer {
    protected LocalPlayerMixin(ClientLevel clientLevel, GameProfile gameProfile) { super(clientLevel, gameProfile); }
    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/Input;tick(ZF)V"))
    public void suppl$preventMovementWhileOperatingCannon(Input instance, boolean isSneaking,
            float sneakingSpeedMultiplier, Operation<Void> original) {
        original.call(instance, isSneaking, sneakingSpeedMultiplier);
        RoleClientInput.update((LocalPlayer) (Object) this, instance, isSneaking, sneakingSpeedMultiplier);
        if (SREClient.isInLobby) { return; }
        SecurityMonitorBlock.modifyInputUpdate(instance, (LocalPlayer) (Object) this);
    }

    @ModifyReturnValue(method = "hasEnoughImpulseToStartSprinting", at = @At("RETURN"))
    private boolean sre$startSprint(boolean original) {
        var player = (LocalPlayer) (Object) this;
        return io.wifi.starrailexpress.api.registry.RoleEquipment.allowSprint(player)
                && !io.wifi.starrailexpress.util.StaminaExhaustionRules.isSprintBlockedByExhaustion(player)
                && RoleViewRules.get().sprint(player, true, original);
    }

    @ModifyExpressionValue(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/Input;hasForwardImpulse()Z"))
    private boolean sre$keepSprint(boolean original) {
        var player = (LocalPlayer) (Object) this;
        if (io.wifi.starrailexpress.util.StaminaExhaustionRules.isSprintBlockedByExhaustion(player)) {
            return false;
        }
        return RoleViewRules.get().sprint(player, false, original);
    }

    @Inject(method = "drop", at = @At("HEAD"), cancellable = true)
    private void sre$throwItem(CallbackInfoReturnable<Boolean> cir) {
        if (RoleViewRules.get().throwItem((LocalPlayer) (Object) this)) cir.setReturnValue(false);
    }
}
