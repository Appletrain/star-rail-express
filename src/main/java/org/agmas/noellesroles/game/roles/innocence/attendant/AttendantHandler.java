// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.attendant;
import io.wifi.starrailexpress.content.block.api.LightBlockInterface;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
public class AttendantHandler {
    public static final int ATTENDANT_LIGHT_DISTANCE = 5;
    public static void openLight(ServerPlayer player) { openLight(player, player.position(), ATTENDANT_LIGHT_DISTANCE); }
    public static void openLight(ServerPlayer player, Vec3 startPos, int distance) {
        tryOpenLight(player, startPos, distance);
    }
    public static boolean tryOpenLight(ServerPlayer player) {
        return player != null && tryOpenLight(player, player.position(), ATTENDANT_LIGHT_DISTANCE);
    }
    private static boolean tryOpenLight(ServerPlayer player, Vec3 startPos, int distance) {
        if (player == null || startPos == null || !(player.level() instanceof ServerLevel level))
            return false;
        int lightCount = 0;
        level.playSound(null, startPos.x(), startPos.y(), startPos.z(), TMMSounds.BLOCK_LIGHT_TOGGLE,
                SoundSource.BLOCKS, 1F, 1F);
        int pX = (int) Math.round(startPos.x());
        int pY = (int) Math.round(startPos.y());
        int pZ = (int) Math.round(startPos.z());
        int minX = pX - distance;
        int minY = pY - distance;
        int minZ = pZ - distance;
        int maxX = pX + distance;
        int maxY = pY + distance;
        int maxZ = pZ + distance;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    pos.set(x, y, z);
                    BlockState blockState = level.getBlockState(pos);
                    if (blockState.getBlock() instanceof LightBlockInterface) {
                        BlockState updatedState = blockState;
                        boolean isDirty = false;
                        if (updatedState.hasProperty(LightBlockInterface.ACTIVE)
                                && !updatedState.getValue(LightBlockInterface.ACTIVE)) {
                            updatedState = updatedState.setValue(LightBlockInterface.ACTIVE, true);
                            isDirty = true;
                        }
                        if (updatedState.hasProperty(LightBlockInterface.LIT)
                                && !updatedState.getValue(LightBlockInterface.LIT)) {
                            updatedState = updatedState.setValue(LightBlockInterface.LIT, true);
                            isDirty = true;
                        }
                        if (isDirty) {
                            level.setBlockAndUpdate(pos, updatedState);
                            lightCount++;
                        }
                    }
                }
            }
        }
        player.displayClientMessage(Component.translatable(
                "message.noellesroles.attendant.active", lightCount).withStyle(ChatFormatting.GOLD), true);
        return true;
    }
}
