// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.roles.photographer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.mortuusars.exposure.world.entity.PhotographFrameEntity;
import io.github.mortuusars.exposure.world.item.PhotographFrameItem;
import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.game.roles.innocence.photographer.PhotographerFrameEvents;
import org.agmas.noellesroles.game.roles.innocence.photographer.SrePhotographerFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(PhotographFrameItem.class)
public class PhotographFrameItemMixin implements AdventureUsable {
    @Unique
    private static final ThreadLocal<Boolean> sre$placingPhotographer = ThreadLocal.withInitial(() -> Boolean.FALSE);
    @WrapOperation(method = "useOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;mayUseItemAt(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean sre$bypassAdventurePlacement(Player player, BlockPos pos, Direction direction, ItemStack stack, Operation<Boolean> original) {
        sre$placingPhotographer.set(PhotographerFrameEvents.isPhotographer(player));
        return original.call(player, pos, direction, stack);
    }
    @WrapOperation(method = "useOn", at = @At(value = "INVOKE",
            target = "Lio/github/mortuusars/exposure/world/item/PhotographFrameItem;createEntity(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Lio/github/mortuusars/exposure/world/entity/PhotographFrameEntity;"))
    private PhotographFrameEntity sre$markFrame(PhotographFrameItem self, Level level, BlockPos pos, Direction direction, Operation<PhotographFrameEntity> original) {
        try {
            PhotographFrameEntity entity = original.call(self, level, pos, direction);
            if (Boolean.TRUE.equals(sre$placingPhotographer.get()) && entity instanceof SrePhotographerFrame marker) {
                marker.sre$setPhotographerPlaced(true);
            }
            return entity;
        } finally {
            sre$placingPhotographer.remove();
        }
    }
    @Inject(method = "useOn", at = @At("RETURN"))
    private void sre$clearPlacingFlag(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        sre$placingPhotographer.remove();
    }
}
