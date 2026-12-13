// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.command;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import io.wifi.starrailexpress.game.MapContentVersion;
import net.minecraft.core.BlockPos;
import net.minecraft.server.commands.CloneCommands;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.HashSet;
import java.util.Set;

@Mixin(CloneCommands.class)
abstract class CloneMapEditMixin {
    // A cross-dimension move can change both worlds. Invalidate each at most once,
    // including when the command fails after partially modifying the source.
    @WrapOperation(method = "clone", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private static boolean sre$trackWrite(ServerLevel world, BlockPos pos, BlockState state, int flags,
                                          Operation<Boolean> original, @Share("edited") LocalRef<Set<ServerLevel>> edited) {
        boolean changed = original.call(world, pos, state, flags);
        if (changed && (edited.get() == null || !edited.get().contains(world))
                && MapContentVersion.markAreaBlockEdited(world, pos)) {
            if (edited.get() == null) edited.set(new HashSet<>());
            edited.get().add(world);
        }
        return changed;
    }
}
