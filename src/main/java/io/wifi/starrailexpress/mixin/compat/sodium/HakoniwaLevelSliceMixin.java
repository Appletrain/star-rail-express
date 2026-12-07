// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.compat.sodium;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.client.HakoniwaVisionClientHandle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(LevelSlice.class)
public abstract class HakoniwaLevelSliceMixin {
    @ModifyReturnValue(method = "getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;",
            at = @At("RETURN"), remap = false)
    private BlockState sre$hakoniwaCutBlock(BlockState original, int x, int y, int z) {
        if (!original.isAir() && HakoniwaVisionClientHandle.shouldHideBlock(original, x, y, z)) {
            return Blocks.AIR.defaultBlockState();
        }
        return original;
    }
}
