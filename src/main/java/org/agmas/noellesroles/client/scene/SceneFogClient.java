// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.scene;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import org.agmas.noellesroles.content.block.scene.FogZoneBlock;
public final class SceneFogClient {
    private SceneFogClient() {
    }
    private static boolean computing = false;
    public static boolean isLocalPlayerInFog() {
        if (computing) { return false; }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) { return false; }
        computing = true;
        try {
            BlockPos feet = mc.player.blockPosition();
            if (mc.level.getBlockState(feet).getBlock() instanceof FogZoneBlock) { return true; }
            BlockPos eye = BlockPos.containing(mc.player.getX(), mc.player.getEyeY(), mc.player.getZ());
            return mc.level.getBlockState(eye).getBlock() instanceof FogZoneBlock;
        } finally { computing = false; }
    }
}
