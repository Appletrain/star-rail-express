// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.mixin.client.modifier.split_personality;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(LocalPlayer.class)
public abstract class SplitPersonalityPositionSyncMixin {
    @Inject(
            method = "tick()V", at = @At("HEAD")
    )
    void syncSplitPersonalityPosition(CallbackInfo ci) {
    }
}
