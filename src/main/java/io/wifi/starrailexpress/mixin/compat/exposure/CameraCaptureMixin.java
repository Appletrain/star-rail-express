// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.compat.exposure;

import io.github.mortuusars.exposure.world.entity.CameraHolder;
import io.github.mortuusars.exposure.world.item.camera.CameraItem;
import io.wifi.starrailexpress.api.registry.RoleInteractionHooks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CameraItem.class)
public class CameraCaptureMixin {
    @Inject(
            method = "takePhoto", at = @At("TAIL")
    )
    private void sre$capture(CameraHolder holder, ServerPlayer executingPlayer, ItemStack stack, CallbackInfo ci) {
        if (holder.asHolderEntity() == executingPlayer) RoleInteractionHooks.of(executingPlayer).photoTaken(executingPlayer);
    }
}
