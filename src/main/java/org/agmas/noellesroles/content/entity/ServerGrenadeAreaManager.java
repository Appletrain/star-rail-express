// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
public class ServerGrenadeAreaManager {
    public enum Type { FIRE, SLIME }
    private static final int FIRE_KILL_TICKS = 40;
    private static final List<Area> activeAreas = new ArrayList<>();
    public static void createArea(ServerLevel world, Vec3 position, double radius, int durationTicks, Type type, UUID owner) {
        activeAreas.add(new Area(world, position, radius, durationTicks, type, owner));
    }
    public static void tick() {
        Iterator<Area> iterator = activeAreas.iterator();
        while (iterator.hasNext()) {
            if (iterator.next().tick()) { iterator.remove(); }
        }
    }
    public static void clearAll() { activeAreas.clear(); }
    private static class Area {
        private final ServerLevel world;
        private final Vec3 center;
        private final double radius;
        private final Type type;
        private final UUID owner;
        private int remainingTicks;
        private int tickCounter = 0;
        private final Map<UUID, Integer> standTicks = new HashMap<>();
        Area(ServerLevel world, Vec3 center, double radius, int durationTicks, Type type, UUID owner) {
            this.world = world;
            this.center = center;
            this.radius = radius;
            this.remainingTicks = durationTicks;
            this.type = type;
            this.owner = owner;
        }
        boolean tick() {
            remainingTicks--;
            tickCounter++;
            if (remainingTicks <= 0) { return true; }
            if (tickCounter % 2 == 0) { spawnParticles(); }
            List<ServerPlayer> inside = playersInside();
            if (type == Type.SLIME) {
                applySlime(inside);
            } else { applyFire(inside); }
            return false;
        }
        private List<ServerPlayer> playersInside() {
            AABB box = new AABB(center.x - radius, center.y - 1, center.z - radius,
                    center.x + radius, center.y + 3, center.z + radius);
            List<ServerPlayer> result = new ArrayList<>();
            for (ServerPlayer player : world.getEntitiesOfClass(ServerPlayer.class, box, GameUtils::isPlayerAliveAndSurvival)) {
                double dx = player.getX() - center.x;
                double dz = player.getZ() - center.z;
                if (dx * dx + dz * dz <= radius * radius) { result.add(player); }
            }
            return result;
        }
        private void applySlime(List<ServerPlayer> inside) {
            if (tickCounter % 5 != 0) { return; }
            for (ServerPlayer player : inside) {
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 2, false, false, true));
                player.addEffect(new MobEffectInstance(MobEffects.JUMP, 20, 128, false, false, false));
            }
        }
        private void applyFire(List<ServerPlayer> inside) {
            Set<UUID> insideIds = new HashSet<>();
            for (ServerPlayer player : inside) {
                insideIds.add(player.getUUID());
                player.setRemainingFireTicks(Math.max(player.getRemainingFireTicks(), 20));
                int ticks = standTicks.merge(player.getUUID(), 1, Integer::sum);
                if (ticks >= FIRE_KILL_TICKS) {
                    standTicks.remove(player.getUUID());
                    ServerPlayer killer = owner == null ? null
                            : world.getServer().getPlayerList().getPlayer(owner);
                    GameUtils.killPlayer(player, true, killer, GameConstants.DeathReasons.FLAMETHROWER_BURNED);
                }
            }
            standTicks.keySet().retainAll(insideIds);
        }
        private void spawnParticles() {
            if (type == Type.FIRE) {
                for (int i = 0; i < 6; i++) {
                    double ox = (world.random.nextDouble() - 0.5) * radius * 2;
                    double oz = (world.random.nextDouble() - 0.5) * radius * 2;
                    double oy = world.random.nextDouble() * 0.5;
                    world.sendParticles(ParticleTypes.FLAME, center.x + ox, center.y + oy, center.z + oz,
                            1, 0.05, 0.1, 0.05, 0.02);
                    if (i % 2 == 0) {
                        world.sendParticles(ParticleTypes.LAVA, center.x + ox, center.y + oy, center.z + oz,
                                1, 0.05, 0.05, 0.05, 0.0);
                    }
                }
            } else {
                for (int i = 0; i < 6; i++) {
                    double ox = (world.random.nextDouble() - 0.5) * radius * 2;
                    double oz = (world.random.nextDouble() - 0.5) * radius * 2;
                    world.sendParticles(ParticleTypes.ITEM_SLIME, center.x + ox, center.y + 0.1, center.z + oz,
                            1, 0.05, 0.02, 0.05, 0.01);
                }
            }
        }
    }
}
