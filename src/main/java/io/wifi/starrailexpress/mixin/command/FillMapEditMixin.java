// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.command;

import com.llamalad7.mixinextras.sugar.Local;
import io.wifi.starrailexpress.game.MapContentVersion;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.server.commands.FillCommand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FillCommand.class)
abstract class FillMapEditMixin {
    @Inject(method = "fillBlocks", at = @At("RETURN"))
    private static void sre$trackEdit(CallbackInfoReturnable<Integer> result,
                                      @Local(argsOnly = true) CommandSourceStack source,
                                      @Local(argsOnly = true) BoundingBox box) {
        if (result.getReturnValueI() > 0) MapContentVersion.markAreaEdited(source.getLevel(), box);
    }
}
