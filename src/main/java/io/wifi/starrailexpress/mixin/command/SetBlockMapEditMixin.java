// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.command;

import com.llamalad7.mixinextras.sugar.Local;
import io.wifi.starrailexpress.game.MapContentVersion;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.server.commands.SetBlockCommand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SetBlockCommand.class)
abstract class SetBlockMapEditMixin {
    @Inject(method = "setBlock", at = @At("RETURN"))
    private static void sre$trackEdit(CallbackInfoReturnable<Integer> result,
                                      @Local(argsOnly = true) CommandSourceStack source,
                                      @Local(argsOnly = true) BlockPos pos) {
        if (result.getReturnValueI() > 0) MapContentVersion.markAreaBlockEdited(source.getLevel(), pos);
    }
}
