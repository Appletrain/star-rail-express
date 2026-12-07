// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.mixin.modifier.split_personality;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Player.class)
public abstract class SplitPersonalityServerInputBlockMixin {
    @Inject(method = "aiStep()V", at = @At("HEAD"), cancellable = true)
    void blockServerSideSplitPersonalityInput(CallbackInfo ci) {
    }
}
