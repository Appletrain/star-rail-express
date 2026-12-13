// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;

import io.wifi.starrailexpress.client.mirror.MirrorReflectionManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Environment(EnvType.CLIENT)
@Mixin(ClientLevel.class)
public abstract class MirrorClientLevelMixin {
    @Inject(method = "setBlocksDirty", at = @At("TAIL"))
    private void sre$notifyMirrorBlockChanged(BlockPos pos, BlockState oldState, BlockState newState, CallbackInfo ci) {
        MirrorReflectionManager.onClientBlockChanged((ClientLevel) (Object) this, pos, oldState, newState);
    }
}
