// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.roles.builder;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import org.agmas.noellesroles.client.ClientWallManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(ClientPacketListener.class)
public class BuilderBlockUpdateMixin {
    @Inject(method = "handleBlockUpdate", at = @At("HEAD"), cancellable = true)
    private void noellesroles$cancelBlockUpdateForBuilderWall(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        if (ClientWallManager.isWallAt(packet.getPos())) { ci.cancel(); }
    }
}
