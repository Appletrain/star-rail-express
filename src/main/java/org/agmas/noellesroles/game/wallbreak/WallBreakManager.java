// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.wallbreak;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.List;
public final class WallBreakManager {
    private static final int RESTORE_DELAY_TICKS = 100;
    private WallBreakManager() {
    }
    public static void breakWalls(ServerLevel world, BlockPos center, int radius, @Nullable ServerPlayer thrower) {
        WallBreakSavedData data = WallBreakSavedData.get(world.getServer());
        long restoreAt = world.getGameTime() + RESTORE_DELAY_TICKS;
        ResourceLocation dim = world.dimension().location();
        int r2 = radius * radius;
        int broken = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx * dx + dy * dy + dz * dz > r2) { continue; }
                    BlockPos pos = center.offset(dx, dy, dz);
                    BlockState state = world.getBlockState(pos);
                    if (!isBreakable(world, pos, state)) { continue; }
                    data.add(new WallBreakSavedData.Entry(dim, pos.immutable(), state, restoreAt));
                    world.removeBlock(pos, false);
                    world.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                            3, 0.2, 0.2, 0.2, 0.01);
                    broken++;
                }
            }
        }
        if (broken > 0) { world.playSound(null, center, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 1.2F, 1.1F); }
    }
    private static boolean isBreakable(ServerLevel world, BlockPos pos, BlockState state) {
        if (state.isAir()) { return false; }
        if (state.getBlock() instanceof LiquidBlock) { return false; }
        if (state.getDestroySpeed(world, pos) < 0) { return false; }
        return !state.hasBlockEntity();
    }
    public static void tick(MinecraftServer server) {
        WallBreakSavedData data = WallBreakSavedData.get(server);
        if (data.entries().isEmpty()) { return; }
        List<WallBreakSavedData.Entry> due = new ArrayList<>();
        for (WallBreakSavedData.Entry entry : data.entries()) {
            ServerLevel world = server.getLevel(dimensionKey(entry.dimension));
            if (world != null && world.getGameTime() >= entry.restoreAtGameTime) { due.add(entry); }
        }
        for (WallBreakSavedData.Entry entry : due) {
            ServerLevel world = server.getLevel(dimensionKey(entry.dimension));
            if (world != null) { restore(world, entry); }
            data.remove(entry);
        }
    }
    private static void restore(ServerLevel world, WallBreakSavedData.Entry entry) {
        BlockState current = world.getBlockState(entry.pos);
        if (current.isAir() || current.canBeReplaced()) {
            world.setBlock(entry.pos, entry.state, Block.UPDATE_ALL);
            pushPlayersOut(world, entry.pos);
        }
    }
    private static void pushPlayersOut(ServerLevel world, BlockPos pos) {
        AABB blockBox = new AABB(pos).inflate(0.5);
        for (ServerPlayer player : world.getEntitiesOfClass(ServerPlayer.class, blockBox)) {
            int attempts = 0;
            while (!world.noBlockCollision(player, player.getBoundingBox()) && attempts++ < 12) {
                player.teleportTo(player.getX(), player.getY() + 1.0, player.getZ());
            }
        }
    }
    private static ResourceKey<Level> dimensionKey(ResourceLocation dimension) {
        return ResourceKey.create(Registries.DIMENSION, dimension);
    }
}
