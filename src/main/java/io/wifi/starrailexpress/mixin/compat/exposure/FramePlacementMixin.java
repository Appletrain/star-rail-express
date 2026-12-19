// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.compat.exposure;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.mortuusars.exposure.world.entity.PhotographFrameEntity;
import io.github.mortuusars.exposure.world.item.PhotographFrameItem;
import io.wifi.starrailexpress.api.registry.RoleInteractionHooks;
import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PhotographFrameItem.class)
public class FramePlacementMixin implements AdventureUsable {
    @WrapOperation(method = "useOn", at = @At(value = "INVOKE",
            target = "Lio/github/mortuusars/exposure/world/item/PhotographFrameItem;createEntity(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Lio/github/mortuusars/exposure/world/entity/PhotographFrameEntity;"))
    private PhotographFrameEntity sre$markFrame(PhotographFrameItem self, Level level, BlockPos pos, Direction direction, Operation<PhotographFrameEntity> original,
            @Local(argsOnly = true) UseOnContext context) {
        var frame = original.call(self, level, pos, direction);
        if (frame != null) RoleInteractionHooks.of(context.getPlayer()).frameCreated(frame);
        return frame;
    }
}
