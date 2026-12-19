package io.wifi.starrailexpress.mixin.role;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.wifi.starrailexpress.contract.combat.WindChargeHooks;
import net.minecraft.world.entity.projectile.windcharge.AbstractWindCharge;
import net.minecraft.world.level.Explosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Explosion.class)
public abstract class WindChargeExplosionMixin {
    @WrapMethod(method = "explode")
    private void sre$windDamageScope(Operation<Void> original) {
        if (!(((Explosion) (Object) this).getDirectSourceEntity() instanceof AbstractWindCharge)) {
            original.call();
            return;
        }
        var listeners = WindChargeHooks.EVENT.invoker();
        listeners.begin();
        try {
            original.call();
        } finally {
            listeners.end();
        }
    }

    @Inject(method = "finalizeExplosion", at = @At("TAIL"))
    private void sre$afterWindCharge(boolean particles, CallbackInfo ci) {
        var explosion = (Explosion) (Object) this;
        if (explosion.getDirectSourceEntity() instanceof AbstractWindCharge charge && !charge.level().isClientSide) {
            WindChargeHooks.EVENT.invoker().afterExplosion(explosion);
        }
    }
}
