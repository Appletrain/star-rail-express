// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.mixin.client;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.compat.IrisHelper;
import net.exmo.sre.EXSREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(LivingEntity.class)
public class IsNightVisionMixin {
    @Unique
    private static boolean starRailExpress$isCheckingInstinct;
    @Inject(at = @At("RETURN"), method = "getEffect", cancellable = true)
    public void getEffect$sre$inject(Holder<MobEffect> holder, CallbackInfoReturnable<MobEffectInstance> cir) {
        if (cir.getReturnValue() != null || holder != MobEffects.NIGHT_VISION || !IrisHelper.isIrisShaderPackInUse())
            return;
        if (starRailExpress$shouldGrantInstinctNightVision((LivingEntity) (Object) this)) {
            cir.setReturnValue(EXSREClient.night_vision_cache_);
        }
    }
    @Unique
    private static boolean starRailExpress$shouldGrantInstinctNightVision(LivingEntity entity) {
        if (starRailExpress$isCheckingInstinct) { return false; }
        if (entity == null || entity.level() == null || !entity.level().isClientSide())
            return false;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null)
            return false;
        LocalPlayer currentPlayer = minecraft.player;
        if (currentPlayer == null)
            return false;
        starRailExpress$isCheckingInstinct = true;
        try {
            boolean matchesTarget = entity == currentPlayer
                    || ((currentPlayer.isSpectator() || SREClient.isPlayerSpectatingOrCreative())
                            && entity == minecraft.getCameraEntity());
            return matchesTarget && SREClient.hasActiveInstinctLight();
        } finally { starRailExpress$isCheckingInstinct = false; }
    }
}
