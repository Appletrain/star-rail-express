// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.wifi.starrailexpress.event.OnGettingPlayerSkin;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlayerInfo.class)
public abstract class PlayerInfoSkinMixin {
    @ModifyReturnValue(method = "getSkin", at = @At("RETURN"))
    private PlayerSkin sre$profileSkin(PlayerSkin original) {
        return OnGettingPlayerSkin.profileSkin(((PlayerInfo) (Object) this).getProfile(), original);
    }
}
