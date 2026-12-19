// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.compat.exposure;

import io.github.mortuusars.exposure.world.entity.PhotographFrameEntity;
import io.wifi.starrailexpress.api.registry.RoleWorldRules;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PhotographFrameEntity.class)
public class FramePersistenceMixin {
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void sre$saveFrame(CompoundTag tag, CallbackInfo ci) {
        RoleWorldRules.get().saveFrame((Entity) (Object) this, tag);
    }
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void sre$loadFrame(CompoundTag tag, CallbackInfo ci) {
        RoleWorldRules.get().loadFrame((Entity) (Object) this, tag);
    }
}
