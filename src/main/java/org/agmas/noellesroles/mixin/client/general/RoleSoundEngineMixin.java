// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.general;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.AgentListenStepHandler;
import org.agmas.noellesroles.client.TwoDimensionalCameraClientHandle;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import static org.agmas.noellesroles.client.AgentListenStepHandler.*;

@Mixin(SoundEngine.class)
public abstract class RoleSoundEngineMixin {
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

    @ModifyExpressionValue(method = "updateSource", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getPosition()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 noellesroles$listenFromPlayer(Vec3 original) {
        Vec3 listener = TwoDimensionalCameraClientHandle.listenerPosition();
        return listener != null ? listener : original;
    }

    @Inject(method = "play", slice = @Slice(to = @At(value = "INVOKE:FIRST",
            target = "Ljava/util/concurrent/CompletableFuture;thenAccept(Ljava/util/function/Consumer;)Ljava/util/concurrent/CompletableFuture;", shift = At.Shift.AFTER)),
            at = @At(value = "INVOKE", target = "Ljava/util/concurrent/CompletableFuture;thenAccept(Ljava/util/function/Consumer;)Ljava/util/concurrent/CompletableFuture;", shift = At.Shift.AFTER))
    public void onPlaySound(SoundInstance sound, CallbackInfo ci) {
        if (!inListen){ return; }
        if (soundInfos.size() >= 30){ return; }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null){ return; }
        Vec3 playerPos = mc.player.getPosition(mc.getTimer().getGameTimeDeltaPartialTick(true));
        double x = sound.getX();
        double y = sound.getY();
        double z = sound.getZ();
        double dis = 25d;
        if (playerPos.distanceToSqr(sound.getX(), sound.getY(), sound.getZ()) >= dis * dis) { return; }
        SoundSource source = sound.getSource();
        if (!(source == SoundSource.HOSTILE || source == SoundSource.NEUTRAL || source == SoundSource.PLAYERS)) { return; }
        long currentTime = mc.level.getGameTime();
        for (AgentListenStepHandler.SoundInfo existing : soundInfos) {
            if (existing.pos.distanceToSqr(x, y ,z) < 1.0d && currentTime - existing.time < 10) { return; }
        }
        AgentListenStepHandler.SoundInfo soundInfo;
        if (!soundInfoPool.empty()) { soundInfo = soundInfoPool.pop(); }
        else { soundInfo = new SoundInfo(); }
        soundInfo.pos = new Vec3(x, y, z);
        soundInfo.time = mc.level.getGameTime();
        soundInfos.add(soundInfo);
    }
}
