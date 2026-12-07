// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.roles.photographer;
import io.github.mortuusars.exposure.world.entity.PhotographFrameEntity;
import net.minecraft.nbt.CompoundTag;
import org.agmas.noellesroles.game.roles.innocence.photographer.PhotographerFrameEvents;
import org.agmas.noellesroles.game.roles.innocence.photographer.SrePhotographerFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(PhotographFrameEntity.class)
public class PhotographFrameEntityMixin implements SrePhotographerFrame {
    @Unique
    private boolean sre$photographerPlaced = false;
    @Unique
    private int sre$teleportCount = 0;
    @Override public boolean sre$isPhotographerPlaced() { return this.sre$photographerPlaced; }
    @Override public void sre$setPhotographerPlaced(boolean placed) { this.sre$photographerPlaced = placed; }
    @Override public int sre$getTeleportCount() { return this.sre$teleportCount; }
    @Override public void sre$setTeleportCount(int count) { this.sre$teleportCount = count; }
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void sre$save(CompoundTag tag, CallbackInfo ci) {
        tag.putBoolean("SrePhotographerPlaced", this.sre$photographerPlaced);
        tag.putInt("SrePhotographerTeleportCount", this.sre$teleportCount);
    }
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void sre$load(CompoundTag tag, CallbackInfo ci) {
        this.sre$photographerPlaced = tag.getBoolean("SrePhotographerPlaced");
        this.sre$teleportCount = tag.getInt("SrePhotographerTeleportCount");
    }
}
