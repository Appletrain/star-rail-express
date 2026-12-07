// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.util.CantRightClickBlocks;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
public class PlayerInteractionHandler {
    public static void register() {
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (!world.isClientSide) {
                SREGameWorldComponent game = SREGameWorldComponent.KEY.get(world);
                if (game.isRunning() && !player.isCreative() && !player.isSpectator()) {
                    BlockState state = world.getBlockState(hitResult.getBlockPos());
                    if (state.is(Blocks.NOTE_BLOCK)) {
                        var moodC = SREPlayerMoodComponent.KEY.get(player);
                        if (moodC != null) { moodC.playNoteBlock(); }
                    }
                }
            }
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(world);
            if (game.isRunning() && !player.isCreative() && !player.isSpectator()) {
                BlockState state = world.getBlockState(hitResult.getBlockPos());
                Block block = state.getBlock();
                if (isVanillaWorkstation(block)) { return InteractionResult.FAIL; }
                if (CantRightClickBlocks.shouldPreventInteraction(player, block, world)) { return InteractionResult.FAIL; }
            }
            return InteractionResult.PASS;
        });
    }
    private static boolean isVanillaWorkstation(Block block) {
        return block instanceof CraftingTableBlock || block instanceof FurnaceBlock || block instanceof AnvilBlock ||
                block instanceof EnchantingTableBlock || block instanceof LoomBlock || block instanceof CartographyTableBlock ||
                block instanceof SmithingTableBlock || block instanceof GrindstoneBlock || block instanceof StonecutterBlock ||
                block instanceof BrewingStandBlock;
    }
}
