// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;
import com.mojang.authlib.GameProfile;
import io.sre.client.utils.VTModePlayerSkin;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.UUID;
@Mixin(value = DefaultPlayerSkin.class, priority = 2000)
public class DefaultPlayerSkinMixin {
    @Inject(method = "getDefaultTexture", at = @At("HEAD"), cancellable = true)
    private static void onGetDefaultTexture(CallbackInfoReturnable<ResourceLocation> cir) {
        var c = VTModePlayerSkin.getAPlayerSkin();
        if (c == null)
            return;
        var res = ResourceLocation.tryParse(c.path);
        if (res != null)
            cir.setReturnValue(res);
    }
    @Inject(method = "get(Ljava/util/UUID;)Lnet/minecraft/client/resources/PlayerSkin;", at = @At("HEAD"), cancellable = true)
    private static void onGetByUuid(UUID uuid, CallbackInfoReturnable<PlayerSkin> cir) {
        var customSkin = VTModePlayerSkin.getPlayerSkin(uuid);
        if (customSkin != null) { cir.setReturnValue(customSkin.toPlayerSkin(true)); }
    }
    @Inject(method = "get(Lcom/mojang/authlib/GameProfile;)Lnet/minecraft/client/resources/PlayerSkin;", at = @At("RETURN"), cancellable = true)
    private static void onGetByProfile(GameProfile profile, CallbackInfoReturnable<PlayerSkin> cir) {
        var customSkin = VTModePlayerSkin.getPlayerSkin(profile.getId());
        if (customSkin != null) { cir.setReturnValue(customSkin.toPlayerSkin(true)); }
    }
}
