// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.client.RoleClientAssets;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheRadiusPacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import io.wifi.starrailexpress.client.roles.RoleViewRules;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public class WorldUpdateMixin {
    @Inject(method = "handleBlockUpdate", at = @At("HEAD"), cancellable = true)
    private void sre$filterBlockUpdate(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        if (RoleViewRules.get().hideUpdate(packet.getPos())) ci.cancel();
    }

    @WrapOperation(
            method = "handleSoundEvent",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/multiplayer/ClientLevel;playSeededSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V"
            )
    )
    private void sre$playSound(ClientLevel level,
                                                            Player player,
                                                            double x,
                                                            double y,
                                                            double z,
                                                            Holder<SoundEvent> sound,
                                                            SoundSource source,
                                                            float volume,
                                                            float pitch,
                                                            long seed,
                                                            Operation<Void> original) {
        if (sound != null) {
            for (var controller : RoleClientAssets.controllers()) {
                if (controller.sound(sound.value().getLocation(), source, volume, pitch, seed)) return;
            }
        }
        original.call(level, player, x, y, z, sound, source, volume, pitch, seed);
    }

    @Inject(method = "handleSetChunkCacheRadius", at = @At("RETURN"))
    private void sre$viewDistance(ClientboundSetChunkCacheRadiusPacket packet, CallbackInfo ci) {
        for (var controller : RoleClientAssets.controllers()) controller.viewDistance(packet.getRadius());
    }
}
