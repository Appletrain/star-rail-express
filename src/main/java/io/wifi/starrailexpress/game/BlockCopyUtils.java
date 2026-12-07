// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
public final class BlockCopyUtils {
    private BlockCopyUtils() {}
    public static void copyLayer(ServerLevel level, BoundingBox area, BlockPos offset) {
        ChunkSectionPaletteResetEngine.copyDiffSubBox(level, area, offset, null);
    }
}
