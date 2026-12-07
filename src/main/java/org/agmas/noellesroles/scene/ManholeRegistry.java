// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.scene;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
public final class ManholeRegistry {
    private ManholeRegistry() {
    }
    private static final Map<ResourceKey<Level>, Set<BlockPos>> MANHOLES = new HashMap<>();
    public static void add(ServerLevel level, BlockPos pos) {
        MANHOLES.computeIfAbsent(level.dimension(), k -> new HashSet<>()).add(pos.immutable());
    }
    public static void remove(ServerLevel level, BlockPos pos) {
        Set<BlockPos> set = MANHOLES.get(level.dimension());
        if (set != null) { set.remove(pos); }
    }
    public static Set<BlockPos> all(ServerLevel level) { return MANHOLES.getOrDefault(level.dimension(), Set.of()); }
    public static BlockPos findInLookDirection(ServerLevel level, Player player, BlockPos self, double maxRange) {
        Vec3 look = player.getLookAngle();
        Vec3 lookFlat = new Vec3(look.x, 0, look.z);
        if (lookFlat.lengthSqr() < 1.0e-4) { return null; }
        lookFlat = lookFlat.normalize();
        Vec3 from = player.position();
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (BlockPos pos : all(level)) {
            if (pos.equals(self)) { continue; }
            Vec3 to = new Vec3(pos.getX() + 0.5 - from.x, 0, pos.getZ() + 0.5 - from.z);
            double dist = to.length();
            if (dist > maxRange || dist < 1.0e-3) { continue; }
            double dot = to.normalize().dot(lookFlat);
            if (dot > 0.5 && dist < bestDist) {
                bestDist = dist;
                best = pos;
            }
        }
        return best;
    }
}
