// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;
import com.mojang.authlib.GameProfile;
import io.sre.client.utils.VTModePlayerSkin;
import io.wifi.starrailexpress.SREClientConfig;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.SkinManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.concurrent.CompletableFuture;
@Mixin(value = SkinManager.class, priority = 1)
public class PlayerSkinManagerMixin {
    @Inject(method = "getOrLoad", at = @At("HEAD"), cancellable = true)
    private void getOrLoad$sre(GameProfile gameProfile, CallbackInfoReturnable<CompletableFuture<PlayerSkin>> cir) {
        if (SREClientConfig.instance().enableRandomSkinForStreaming) {
            VTModePlayerSkin.LocalPlayerSkin localSkin = VTModePlayerSkin.getPlayerSkin(gameProfile.getId());
            if (localSkin == null) { return; }
            PlayerSkin playerSkin = localSkin.toPlayerSkin();
            if (playerSkin != null) {
                cir.setReturnValue(CompletableFuture.completedFuture(playerSkin));
                cir.cancel();
            }
        }
    }
}
