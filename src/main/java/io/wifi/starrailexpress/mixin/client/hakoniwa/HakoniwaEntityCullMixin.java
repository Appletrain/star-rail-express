// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client.hakoniwa;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.agmas.noellesroles.client.HakoniwaVisionClientHandle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(EntityRenderDispatcher.class)
public abstract class HakoniwaEntityCullMixin {
    @ModifyReturnValue(method = "shouldRender", at = @At("RETURN"))
    private boolean sre$hakoniwaCullEntity(boolean original, Entity entity) {
        if (original && HakoniwaVisionClientHandle.shouldCullEntity(entity)) { return false; }
        return original;
    }
}
