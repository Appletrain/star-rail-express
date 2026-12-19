// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.wifi.starrailexpress.client.roles.RoleViewRules;
import net.minecraft.client.resources.PlayerSkin;
import com.mojang.authlib.GameProfile;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.util.PoisonComponentUtils;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerEntityMixin extends Player {
    public AbstractClientPlayerEntityMixin(Level world, BlockPos pos, float yaw, GameProfile gameProfile) {
        super(world, pos, yaw, gameProfile);
    }
    @Inject(method = "getFieldOfViewModifier", at = @At("RETURN"), cancellable = true)
    private void tmm$fovPulse(CallbackInfoReturnable<Float> cir) {
        if (SREClient.isInLobby) { return; }
        float original = cir.getReturnValueF();
        cir.setReturnValue(original * PoisonComponentUtils.getFovMultiplier(1f, SREPlayerPoisonComponent.KEY.get(this)));
    }

    @ModifyReturnValue(method = "getSkin", at = @At("RETURN"))
    private PlayerSkin sre$skin(PlayerSkin original) {
        return RoleViewRules.get().skin((AbstractClientPlayer) (Object) this, original);
    }
}
