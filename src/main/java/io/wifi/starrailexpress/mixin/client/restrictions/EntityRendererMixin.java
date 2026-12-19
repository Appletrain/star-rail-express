// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client.restrictions;
import com.llamalad7.mixinextras.sugar.Local;
import io.wifi.starrailexpress.client.roles.RoleViewRules;
import io.wifi.starrailexpress.event.client.OnRenderRoleName;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
public class EntityRendererMixin<T extends Entity> {
    @ModifyArg(method = "renderNameTag", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;drawInBatch(Lnet/minecraft/network/chat/Component;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)I"), index = 3)
    protected int renderLabelIfPresent(int color, @Local(argsOnly = true) T entity) {
        return RoleViewRules.get().labelColor(entity, color);
    }

    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void sre$hideEntity(T entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (OnRenderRoleName.hideEntity(entity)) cir.setReturnValue(false);
    }
}
