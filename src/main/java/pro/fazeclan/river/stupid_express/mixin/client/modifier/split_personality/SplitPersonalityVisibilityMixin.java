// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.mixin.client.modifier.split_personality;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
@Mixin(LivingEntityRenderer.class)
public abstract class SplitPersonalityVisibilityMixin {
    @Inject(
            method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;)Z", at = @At("HEAD"), cancellable = true
    )
    void hideSplitPersonalityObserverName(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof AbstractClientPlayer player) {
            var component = SplitPersonalityComponent.KEY.getNullable(player);
            if (component != null && component.getMainPersonality() != null && !component.isCurrentlyActive()) {
                cir.setReturnValue(false);
            }
        }
    }
}
