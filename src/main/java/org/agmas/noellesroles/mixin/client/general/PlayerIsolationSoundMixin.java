// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.general;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(SoundEngine.class)
public class PlayerIsolationSoundMixin {
    private static final double NL$OTHER_PLAYER_RADIUS_SQR = 4.0D;
    private static final double NL$SELF_RADIUS_SQR = 2.25D;
    @Inject(method = "play", at = @At("HEAD"), cancellable = true)
    private void blockPlayerSound(SoundInstance sound, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer self = mc.player;
        if (self == null || mc.level == null) return;
        if (!self.hasEffect(ModEffects.PLAYER_ISOLATION)) return;
        double sx = sound.getX();
        double sy = sound.getY();
        double sz = sound.getZ();
        double dxSelf = sx - self.getX();
        double dySelf = sy - self.getY();
        double dzSelf = sz - self.getZ();
        double selfDistSqr = dxSelf * dxSelf + dySelf * dySelf + dzSelf * dzSelf;
        boolean nearSelf = selfDistSqr <= NL$SELF_RADIUS_SQR;
        if (sound.getSource() == SoundSource.PLAYERS && !nearSelf) {
            ci.cancel();
            return;
        }
        if (nearSelf) return;
        for (AbstractClientPlayer other : mc.level.players()) {
            if (other == self) continue;
            double dx = sx - other.getX();
            double dy = sy - other.getY();
            double dz = sz - other.getZ();
            if (dx * dx + dy * dy + dz * dz <= NL$OTHER_PLAYER_RADIUS_SQR) {
                ci.cancel();
                return;
            }
        }
    }
}
