// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.roles.photographer;
import io.github.mortuusars.exposure.world.item.PhotographFrameItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.innocence.photographer.PhotographerFrameEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(Player.class)
public abstract class PhotographerFramePlaceMixin {
    @Inject(method = "mayUseItemAt", at = @At("HEAD"), cancellable = true)
    private void noe$allowPhotographerFramePlacement(BlockPos pos, Direction direction, ItemStack stack,
            CallbackInfoReturnable<Boolean> cir) {
        if (stack.getItem() instanceof PhotographFrameItem && PhotographerFrameEvents.isPhotographer((Player) (Object) this)) {
            cir.setReturnValue(true);
        }
    }
}
