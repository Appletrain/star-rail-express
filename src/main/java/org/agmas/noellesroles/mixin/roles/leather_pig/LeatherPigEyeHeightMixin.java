// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.roles.leather_pig;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.innocence.leather_pig.LeatherPigPlayerComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(Player.class)
public abstract class LeatherPigEyeHeightMixin {
    @ModifyReturnValue(method = "getDefaultDimensions", at = @At("RETURN"))
    private EntityDimensions noellesroles$lowerEyeToPig(EntityDimensions dimensions, Pose pose) {
        Player self = (Player) (Object) this;
        if (!LeatherPigPlayerComponent.isDisguised(self)) { return dimensions; }
        float eyeHeight = Math.min(dimensions.eyeHeight(), LeatherPigPlayerComponent.PIG_EYE_HEIGHT);
        return dimensions.withEyeHeight(eyeHeight);
    }
}
